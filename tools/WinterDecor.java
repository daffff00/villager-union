import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

/**
 * Draws the winter decorations: the three firs, the stocking (empty and with a gift) and the ornaments. The blocks are
 * boxes coloured from one palette texture (winter_decor.png, squares of 4 by 4), the ornaments flat item pictures.
 * Run from the project: {@code java tools/WinterDecor.java}. Drafts, until somebody who can draw redraws them.
 */
public class WinterDecor {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final int NEEDLES = 0, NEEDLES_DARK = 1, NEEDLES_LIGHT = 2, TRUNK = 3, POT = 4, POT_DARK = 5, SNOW = 6, GOLD = 7, RED = 8,
		WHITE = 9, GREEN = 10, STAR = 11, WOOL_DARK = 12, BROWN = 13;
	private static final int[] PALETTE = {0x2E6B3A, 0x1F4D2A, 0x3F8A4A, 0x6B4A2B, 0xA8322B, 0x7A221D, 0xF2F6F8, 0xF2C43D, 0xC8302A, 0xF1EFE6,
		0x2FA35B, 0xFFE27A, 0x8E2420, 0x4A3220, 0, 0};

	private record Box(double x0, double y0, double z0, double x1, double y1, double z1, int color, int light) {
		Box shifted(double dy) {
			return new Box(this.x0, this.y0 + dy, this.z0, this.x1, this.y1 + dy, this.z1, this.color, this.light);
		}
	}

	private static Box box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
		return new Box(x0, y0, z0, x1, y1, z1, color, 0);
	}

	/** A tier of branches: a square of needles round the middle, a darker one under it and snow on top. */
	private static void tier(List<Box> boxes, double half, double y0, double y1) {
		double low = 8 - half;
		double high = 8 + half;
		boxes.add(box(low, y0, low, high, y1, high, NEEDLES));
		boxes.add(box(low + 0.5, y0 - 0.5, low + 0.5, high - 0.5, y0, high - 0.5, NEEDLES_DARK));
		boxes.add(box(low + 1, y1, low + 1, high - 1, y1 + 0.5, high - 1, SNOW));
		boxes.add(box(low - 0.5, y0 + 1, 8 - 1, low, y1 - 0.5, 8 + 1, NEEDLES_LIGHT));
		boxes.add(box(high, y0 + 1, 8 - 1, high + 0.5, y1 - 0.5, 8 + 1, NEEDLES_LIGHT));
		boxes.add(box(8 - 1, y0 + 1, low - 0.5, 8 + 1, y1 - 0.5, low, NEEDLES_LIGHT));
		boxes.add(box(8 - 1, y0 + 1, high, 8 + 1, y1 - 0.5, high + 0.5, NEEDLES_LIGHT));
	}

	/** A fir this many blocks tall: a red pot or wooden cross stand, a trunk, tiers getting narrower, no star (that is an ornament). */
	private static List<Box> fir(int height) {
		List<Box> boxes = new ArrayList<>();
		double top = height * 16.0 - 1;
		if (height == 1) {
			boxes.add(box(5, 0, 5, 11, 3, 11, POT));
			boxes.add(box(4.5, 3, 4.5, 11.5, 4, 11.5, POT_DARK));
		} else {
			boxes.add(box(2, 0, 7, 14, 1.5, 9, BROWN));
			boxes.add(box(7, 0, 2, 9, 1.5, 14, BROWN));
		}

		boxes.add(box(7, height == 1 ? 4 : 1.5, 7, 9, height == 1 ? 6 : 5, 9, TRUNK));
		int tiers = height == 1 ? 3 : height == 2 ? 5 : 7;
		double bottom = height == 1 ? 6 : 5;
		double widest = height == 1 ? 5.0 : height == 2 ? 6.5 : 7.5;
		double step = (top - bottom) / tiers;
		for (int i = 0; i < tiers; i++) {
			double half = widest - (widest - 1.5) * i / Math.max(1, tiers - 1);
			double y0 = bottom + i * step;
			// Each a little over the one above it, as fir branches hang.
			tier(boxes, half, y0, Math.min(top, y0 + step + 0.6));
		}

		boxes.add(box(7.5, top, 7.5, 8.5, top + 1, 8.5, NEEDLES_DARK));
		return boxes;
	}

	public static void main(String[] args) throws IOException {
		palette();
		String[] names = {"small_fir", "fir", "big_fir"};
		for (int height = 1; height <= 3; height++) {
			List<Box> all = fir(height);
			String name = names[height - 1];
			// The first block holds what is up to 32 high (a model reaches up to 32); the second the rest, moved down a block.
			List<Box> lower = new ArrayList<>();
			List<Box> upper = new ArrayList<>();
			for (Box b : all) {
				if (b.y1 <= 32) {
					lower.add(b);
				} else {
					upper.add(b.shifted(-16));
				}
			}

			write(ASSETS.resolve("models/block/" + name + ".json"), model(lower, ""));
			if (!upper.isEmpty()) {
				write(ASSETS.resolve("models/block/" + name + "_upper.json"), model(upper, ""));
			}
			write(ASSETS.resolve("models/item/" + name + ".json"), model(lower, DISPLAY));
			write(ASSETS.resolve("items/" + name + ".json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "\" }\n}\n");
			StringBuilder states = new StringBuilder("{\n\t\"variants\": {\n");
			for (int part = 0; part < 3; part++) {
				String model = part == 0 ? name : part == 1 && !upper.isEmpty() ? name + "_upper" : "fairtrade:block/empty";
				states.append("\t\t\"part=").append(part).append("\": { \"model\": \"").append(model.contains(":") ? model : "fairtrade:block/" + model).append("\" }")
					.append(part < 2 ? ",\n" : "\n");
			}

			write(ASSETS.resolve("blockstates/" + name + ".json"), states.append("\t}\n}\n").toString());
		}

		write(ASSETS.resolve("models/block/empty.json"), "{\n\t\"textures\": { \"particle\": \"fairtrade:block/winter_decor\" },\n\t\"elements\": []\n}\n");
		stocking();
		ornaments();
	}

	/** The stocking hangs on the wall behind it (north in the model): red with a white cuff, a gift sticking out when full. */
	private static void stocking() throws IOException {
		List<Box> empty = List.of(box(6, 4, 14, 10, 12, 16, RED), box(3, 2, 14, 10, 6, 16, RED), box(2.5, 2.5, 14.2, 4, 5.5, 15.8, WOOL_DARK),
			box(5.5, 11, 13.6, 10.5, 14.5, 16, WHITE), box(7.5, 14.5, 15.2, 8.5, 16, 15.8, GOLD), box(6, 6, 13.8, 10, 7, 14, WHITE),
			box(6, 8.5, 13.8, 10, 9.5, 14, GREEN));
		List<Box> full = new ArrayList<>(empty);
		full.add(box(6.3, 12.5, 14.2, 9.7, 16.2, 15.8, GREEN));
		full.add(box(7.6, 12.5, 14.1, 8.4, 16.3, 15.9, GOLD));
		full.add(box(6.2, 15.6, 14.1, 9.8, 16.3, 15.9, GOLD));
		write(ASSETS.resolve("models/block/stocking.json"), model(empty, ""));
		write(ASSETS.resolve("models/block/stocking_full.json"), model(full, ""));
		write(ASSETS.resolve("models/item/stocking.json"), model(full, DISPLAY));
		write(ASSETS.resolve("items/stocking.json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/stocking\" }\n}\n");
		StringBuilder states = new StringBuilder("{\n\t\"variants\": {\n");
		String[] facings = {"north", "east", "south", "west"};
		for (int f = 0; f < 4; f++) {
			for (boolean isFull : new boolean[] {false, true}) {
				states.append("\t\t\"facing=").append(facings[f]).append(",full=").append(isFull).append("\": { \"model\": \"fairtrade:block/stocking")
					.append(isFull ? "_full" : "").append("\"").append(f > 0 ? ", \"y\": " + f * 90 : "").append(" }").append(f == 3 && isFull ? "\n" : ",\n");
			}
		}

		write(ASSETS.resolve("blockstates/stocking.json"), states.append("\t}\n}\n").toString());
	}

	/** The ornaments: balls of four colours, a candy cane and a star, flat pictures as items. */
	private static void ornaments() throws IOException {
		ball("ornament_red", 0xC8302A);
		ball("ornament_gold", 0xE8B23A);
		ball("ornament_blue", 0x3A6FD0);
		ball("ornament_silver", 0xC9CED6);
		BufferedImage cane = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		int[][] path = {{9, 14}, {9, 13}, {9, 12}, {9, 11}, {9, 10}, {9, 9}, {9, 8}, {9, 7}, {9, 6}, {9, 5}, {8, 4}, {7, 3}, {6, 3}, {5, 4}, {4, 5}, {4, 6}};
		for (int i = 0; i < path.length; i++) {
			int color = i / 2 % 2 == 0 ? 0xFFF1EFE6 : 0xFFC8302A;
			cane.setRGB(path[i][0], path[i][1], color);
			cane.setRGB(path[i][0] + 1, path[i][1], i / 2 % 2 == 0 ? 0xFFD8D4CA : 0xFF9A2420);
		}
		ImageIO.write(cane, "png", ASSETS.resolve("textures/item/ornament_cane.png").toFile());
		item("ornament_cane");
		BufferedImage star = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double dx = x - 7.5;
				double dy = y - 8.0;
				double angle = Math.atan2(dy, dx) + Math.PI / 2;
				double reach = 3.2 + 4.4 * Math.pow(Math.abs(Math.cos(angle * 5 / 2)), 3);
				if (Math.hypot(dx, dy) <= reach) {
					star.setRGB(x, y, Math.hypot(dx + 1, dy + 1) < 3 ? 0xFFFFF6C8 : Math.hypot(dx, dy) > reach - 1 ? 0xFFC99A1E : 0xFFFFD84A);
				}
			}
		}
		ImageIO.write(star, "png", ASSETS.resolve("textures/item/tree_star.png").toFile());
		item("tree_star");
	}

	private static void ball(String name, int color) throws IOException {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double d = Math.hypot(x - 7.5, y - 9.0);
				if (d <= 5.6) {
					double light = 1.25 - 0.08 * Math.hypot(x - 5.5, y - 7.0);
					int argb = 0xFF000000 | shade(color >> 16, light) << 16 | shade(color >> 8, light) << 8 | shade(color, light);
					image.setRGB(x, y, Math.hypot(x - 5.5, y - 7.0) < 1.2 ? 0xFFFFFFFF : argb);
				}
			}
		}
		for (int x = 6; x <= 9; x++) {
			image.setRGB(x, 3, 0xFFC99A1E);
			image.setRGB(x, 2, 0xFFF2C43D);
		}
		image.setRGB(7, 1, 0xFF8A8A8A);
		image.setRGB(8, 1, 0xFF8A8A8A);
		ImageIO.write(image, "png", ASSETS.resolve("textures/item/" + name + ".png").toFile());
		item(name);
	}

	private static void item(String name) throws IOException {
		write(ASSETS.resolve("models/item/" + name + ".json"), "{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": { \"layer0\": \"fairtrade:item/"
			+ name + "\" }\n}\n");
		write(ASSETS.resolve("items/" + name + ".json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "\" }\n}\n");
	}

	private static final String DISPLAY = """
		,
			"display": {
				"gui": { "rotation": [30, 225, 0], "translation": [0, -1, 0], "scale": [0.55, 0.55, 0.55] },
				"ground": { "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25] },
				"fixed": { "scale": [0.5, 0.5, 0.5] },
				"thirdperson_righthand": { "rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375] },
				"firstperson_righthand": { "rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4] }
			}""";

	private static String model(List<Box> boxes, String display) {
		StringBuilder out = new StringBuilder("{\n\t\"ambientocclusion\": false,\n\t\"textures\": { \"m\": \"fairtrade:block/winter_decor\", \"particle\": \"fairtrade:block/winter_decor\" },\n");
		out.append("\t\"elements\": [\n");
		for (int i = 0; i < boxes.size(); i++) {
			Box b = boxes.get(i);
			out.append("\t\t{ \"from\": ").append(point(b.x0, b.y0, b.z0)).append(", \"to\": ").append(point(b.x1, b.y1, b.z1)).append(",");
			if (b.light > 0) {
				out.append(" \"light_emission\": ").append(b.light).append(",");
			}

			int u = b.color % 4 * 4;
			int v = b.color / 4 * 4;
			String face = "{ \"uv\": [" + u + ", " + v + ", " + (u + 4) + ", " + (v + 4) + "], \"texture\": \"#m\" }";
			out.append(" \"faces\": { \"north\": ").append(face).append(", \"east\": ").append(face).append(", \"south\": ").append(face)
				.append(", \"west\": ").append(face).append(", \"up\": ").append(face).append(", \"down\": ").append(face).append(" } }")
				.append(i + 1 < boxes.size() ? ",\n" : "\n");
		}

		return out.append("\t]").append(display.stripTrailing()).append("\n}\n").toString();
	}

	private static String point(double x, double y, double z) {
		return String.format(Locale.ROOT, "[%.2f, %.2f, %.2f]", x, y, z);
	}

	/** Each colour a square of 4 by 4: lighter at the top left, darker at the bottom right. */
	private static void palette() throws IOException {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int color = PALETTE[y / 4 * 4 + x / 4];
				double shade = x % 4 + y % 4 <= 1 ? 1.12 : x % 4 == 3 || y % 4 == 3 ? 0.86 : 1.0;
				image.setRGB(x, y, 0xFF000000 | shade(color >> 16, shade) << 16 | shade(color >> 8, shade) << 8 | shade(color, shade));
			}
		}

		Files.createDirectories(ASSETS.resolve("textures/block"));
		ImageIO.write(image, "png", ASSETS.resolve("textures/block/winter_decor.png").toFile());
	}

	private static int shade(int channel, double by) {
		return (int) Math.min(255, Math.max(0, (channel & 0xFF) * by));
	}

	private static void write(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}
}
