import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Draws the union tablet's modules: their texture (a palette of 16 little squares), each one's model on the tablet
 * (models/item/tablet/module_*.json, in the tablet model's pixels) and the same one larger as an item. Run from the
 * project: {@code java tools/TabletModules.java}. Drafts, until somebody who can model draws them anew.
 */
public class TabletModules {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final int BRASS = 0, IRON = 1, GLOW = 2, LIT = 3, UNLIT = 4, WOOD = 5, PAPER = 6, LEATHER = 7, RED = 8, GOLD = 9, STEEL = 10,
		GREEN = 11, INK = 12, WHITE = 13, BLACK = 14, COPPER = 15, PEARL = 16, PEARL_DARK = 17, AMETHYST = 18, MAP_GREEN = 19,
		MAP_BLUE = 20, OBSIDIAN = 21, AMETHYST_LIGHT = 22, CREAM = 23;
	private static final int[] COLORS = {0xB08D3C, 0x9AA0A6, 0xFFD877, 0xFFF3C4, 0x6B4A2B, 0x7A5230, 0xE9DFC3, 0x5B3420, 0xB3261E, 0xF2C43D, 0x5C636B,
		0x2FA36B, 0x2C3E66, 0xF1EFE6, 0x26262B, 0xC0704A, 0x2A9A86, 0x0E4F45, 0x8A55C2, 0x7FA650, 0x4A78C2, 0x22142E, 0xC9A2EE, 0xD9CBA0,
		0, 0, 0, 0, 0, 0, 0, 0};

	/** A box of the tablet model's pixels: the clip is towards +x, the reader looks down on +y. */
	private record Box(double x0, double y0, double z0, double x1, double y1, double z1, int color, int light) {
	}

	private static Box box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
		return new Box(x0, y0, z0, x1, y1, z1, color, 0);
	}

	private static Map<String, List<Box>> modules() {
		Map<String, List<Box>> modules = new LinkedHashMap<>();
		modules.put("glow_lamp", List.of(box(13.1, 0.5, 8.3, 15.7, 0.9, 9.7, BRASS), new Box(13.9, 0.9, 8.5, 15.3, 2.1, 9.5, GLOW, 12),
			box(13.7, 0.9, 8.4, 13.9, 2.3, 9.6, BRASS), box(15.3, 0.9, 8.4, 15.5, 2.3, 9.6, BRASS), box(13.9, 2.1, 8.9, 15.3, 2.3, 9.1, BRASS)));
		modules.put("lamp", lamp(LIT, 15));
		modules.put("lamp_out", lamp(UNLIT, 0));
		modules.put("bell", List.of(box(14.2, 0.3, 4.0, 14.6, 1.9, 6.0, GOLD), box(14.6, 0.5, 4.3, 15.7, 1.7, 5.7, GOLD),
			box(15.7, 0.8, 4.8, 16.1, 1.4, 5.2, STEEL), box(13.95, 0.8, 4.8, 14.2, 1.3, 5.2, BLACK)));
		modules.put("compass", List.of(box(13.6, 0.2, 0.2, 16.2, 0.9, 2.8, BRASS), box(13.9, 0.9, 0.5, 15.9, 0.95, 2.5, WHITE),
			box(15.6, 0.95, 1.4, 15.85, 1.0, 1.6, BLACK)));
		// A map rolled up along the bottom edge: cream paper, a green and a blue patch of land and sea on it, a red
		// ribbon round the middle and copper caps at the ends, so that it reads as a map at a glance.
		modules.put("map", List.of(box(-2.4, 0.1, 3.6, -0.2, 2.1, 12.4, CREAM), box(-2.45, 0.6, 4.4, -1.4, 1.6, 6.6, MAP_GREEN),
			box(-2.45, 0.5, 9.0, -1.2, 1.7, 11.4, MAP_BLUE), box(-2.5, 0.0, 7.6, -0.1, 2.2, 8.4, RED),
			box(-2.3, 0.2, 3.1, -0.3, 2.0, 3.6, COPPER), box(-2.3, 0.2, 12.4, -0.3, 2.0, 12.9, COPPER),
			box(-0.2, 0.7, 7.5, 0.5, 1.5, 8.5, COPPER)));
		modules.put("clip", List.of(box(0.2, 0.5, 3.0, 1.9, 0.9, 7.0, IRON), box(-0.5, 0.9, 4.0, 0.9, 1.3, 6.0, STEEL)));
		// The ender seal: an obsidian block at the corner with an ender pearl set in it, its dark eye looking out.
		modules.put("stamp", List.of(box(-1.2, 0.1, 0.1, 0.6, 1.7, 2.7, OBSIDIAN), box(-2.4, 0.2, 0.4, -1.2, 1.6, 2.4, PEARL),
			box(-2.5, 0.6, 1.0, -2.4, 1.2, 1.8, PEARL_DARK), box(-1.3, 1.7, 0.6, 0.1, 1.9, 2.2, AMETHYST)));
		// The bell antenna, that hears the village's bell: a copper rod out of the compass's corner, half way between the
		// frame's two edges there (as the tablet is drawn in the hand), an amethyst at its tip.
		List<Box> link = new ArrayList<>(List.of(box(15.4, 0.25, -0.7, 16.6, 1.2, 0.5, COPPER)));
		for (int step = 0; step < 9; step++) {
			link.add(box(16.1 + 0.5 * step, 0.5, -0.6 - 0.5 * step, 16.7 + 0.5 * step, 1.0, -0.5 * step, step == 4 ? BRASS : COPPER));
		}
		link.add(new Box(20.4, 0.3, -5.4, 21.6, 1.3, -4.2, AMETHYST, 5));
		link.add(new Box(21.0, 1.3, -5.1, 21.4, 1.4, -4.7, AMETHYST_LIGHT, 5));
		modules.put("link", link);
		return modules;
	}

	/** The bell antenna as an item: a copper rod on its foot, an amethyst at its tip. */
	private static List<Box> linkItem() {
		return List.of(box(13.6, 0.3, 13.2, 15.4, 1.1, 15.4, COPPER), box(15.4, 0.5, 14.1, 19.4, 0.9, 14.5, COPPER),
			box(19.4, 0.3, 13.9, 20.6, 1.1, 14.7, AMETHYST), box(19.6, 0.4, 13.95, 20.4, 1.0, 14.15, AMETHYST_LIGHT));
	}

	private static List<Box> lamp(int color, int light) {
		return List.of(box(13.1, 0.5, 8.2, 15.9, 0.9, 9.8, STEEL), box(13.1, 0.9, 8.2, 13.6, 2.1, 9.8, COPPER),
			new Box(13.6, 1.0, 8.4, 15.2, 2.0, 9.6, color, light), box(15.2, 0.9, 8.2, 15.9, 2.1, 9.8, RED));
	}

	public static void main(String[] args) throws IOException {
		texture();
		for (Map.Entry<String, List<Box>> module : modules().entrySet()) {
			// The display of the tablet, so that it stays on it however the tablet is held.
			write(ASSETS.resolve("models/item/tablet/module_" + module.getKey() + ".json"), model("fairtrade:item/tablet/paper_2", module.getValue(), ""));
			if (!module.getKey().equals("lamp_out")) {
				write(ASSETS.resolve("models/item/tablet_" + module.getKey() + ".json"), model(null, larger(module.getKey().equals("link") ? linkItem() : module.getValue()), DISPLAY));
				write(ASSETS.resolve("items/tablet_" + module.getKey() + ".json"),
					"{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/tablet_" + module.getKey() + "\" }\n}\n");
			}
		}
	}

	/** The module as an item: in the middle of the block, as large as fits. */
	private static List<Box> larger(List<Box> boxes) {
		double[] low = {99, 99, 99};
		double[] high = {-99, -99, -99};
		for (Box b : boxes) {
			double[] from = {b.x0, b.y0, b.z0};
			double[] to = {b.x1, b.y1, b.z1};
			for (int i = 0; i < 3; i++) {
				low[i] = Math.min(low[i], from[i]);
				high[i] = Math.max(high[i], to[i]);
			}
		}

		double scale = 12.0 / Math.max(high[0] - low[0], Math.max(high[1] - low[1], high[2] - low[2]));
		double[] move = new double[3];
		for (int i = 0; i < 3; i++) {
			move[i] = 8.0 - (low[i] + high[i]) / 2.0 * scale;
		}

		List<Box> larger = new ArrayList<>();
		for (Box b : boxes) {
			larger.add(new Box(b.x0 * scale + move[0], b.y0 * scale + move[1], b.z0 * scale + move[2], b.x1 * scale + move[0], b.y1 * scale + move[1],
				b.z1 * scale + move[2], b.color, b.light));
		}

		return larger;
	}

	private static final String DISPLAY = """
		,
			"display": {
				"gui": { "rotation": [50, 62, 8], "scale": [0.95, 0.95, 0.95] },
				"ground": { "translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4] },
				"fixed": { "rotation": [-90, -90, 0], "scale": [0.8, 0.8, 0.8] },
				"thirdperson_righthand": { "rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.35, 0.35, 0.35] },
				"firstperson_righthand": { "rotation": [30, 70, 40], "translation": [1, 3, 0], "scale": [0.4, 0.4, 0.4] }
			}""";

	private static String model(String parent, List<Box> boxes, String display) {
		StringBuilder out = new StringBuilder("{\n");
		if (parent != null) {
			out.append("\t\"parent\": \"").append(parent).append("\",\n");
		}

		out.append("\t\"textures\": { \"m\": \"fairtrade:item/tablet_modules\", \"particle\": \"fairtrade:item/tablet_modules\" },\n\t\"elements\": [\n");
		for (int i = 0; i < boxes.size(); i++) {
			Box b = boxes.get(i);
			out.append("\t\t{\n\t\t\t\"from\": ").append(point(b.x0, b.y0, b.z0)).append(",\n\t\t\t\"to\": ").append(point(b.x1, b.y1, b.z1)).append(",\n");
			if (b.light > 0) {
				out.append("\t\t\t\"light_emission\": ").append(b.light).append(",\n");
			}

			out.append("\t\t\t\"faces\": {\n");
			// 8 colors a row in a texture 32 wide: a square is 2 by 4 of the model's 16ths.
			int u = b.color % 8 * 2;
			int v = b.color / 8 * 4;
			String[] sides = {"north", "east", "south", "west", "up", "down"};
			for (int side = 0; side < sides.length; side++) {
				out.append("\t\t\t\t\"").append(sides[side]).append("\": { \"uv\": [").append(u).append(", ").append(v).append(", ").append(u + 2).append(", ")
					.append(v + 4).append("], \"texture\": \"#m\" }").append(side < 5 ? ",\n" : "\n");
			}

			out.append("\t\t\t}\n\t\t}").append(i + 1 < boxes.size() ? ",\n" : "\n");
		}

		return out.append("\t]").append(display.stripTrailing()).append("\n}\n").toString();
	}

	private static String point(double x, double y, double z) {
		return String.format(Locale.ROOT, "[%.3f, %.3f, %.3f]", x, y, z);
	}

	/** Each color a square of 4 by 4: lighter at the top left, darker at the bottom right, as a worn edge. */
	private static void texture() throws IOException {
		BufferedImage image = new BufferedImage(32, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 32; x++) {
				int color = COLORS[y / 4 * 8 + x / 4];
				double shade = x % 4 + y % 4 <= 1 ? 1.14 : x % 4 == 3 || y % 4 == 3 ? 0.84 : 1.0;
				image.setRGB(x, y, 0xFF000000 | shade(color >> 16, shade) << 16 | shade(color >> 8, shade) << 8 | shade(color, shade));
			}
		}

		ImageIO.write(image, "png", ASSETS.resolve("textures/item/tablet_modules.png").toFile());
	}

	private static int shade(int channel, double by) {
		return (int) Math.min(255, (channel & 0xFF) * by);
	}

	private static void write(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}
}
