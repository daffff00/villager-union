import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Draws the firs and the garlands for them. A fir is tiers of drooping branches round a trunk: each branch a flat
 * plank of needles (cut out of fir.png, snow on its top), eight to a tier and eight shorter ones between them, over a
 * dense dark core that keeps the sky from showing through; a trunk, and a pot or a wooden cross stand under it. The
 * garlands are strands that sag between two points, drawn as items so that item displays can hang them round a tier.
 * Run from the project: {@code java tools/FirModels.java}.
 *
 * <p>The crown's outline here ({@link #reach}) is the one Ornaments uses to hang ornaments and garlands on the tips:
 * change one, change the other.
 */
public class FirModels {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	/** The droop of the branches, in degrees. */
	private static final double DROOP = 30;
	/** Regions of fir.png (64 by 64): its uv squares of 4 by 4 units, each 16 pixels. */
	private static final double[] BRANCH_SNOW = {0, 0}, BRANCH = {4, 0}, UNDER = {8, 0}, CORE = {12, 0}, BARK = {0, 4}, WOOD = {4, 4},
		POT = {8, 4}, SOIL = {12, 4}, LEADER = {0, 8};

	/**
	 * An element: a box, its faces' uv squares (null leaves a face out), and its turn round an origin (degrees). A standing
	 * one is a plank along y, flat across z, its north face showing up's square and its south face down's: a long
	 * branch drawn upright and laid down by its turn, since a model's boxes reach 48 pixels up but only 24 out.
	 */
	private record Part(double x0, double y0, double z0, double x1, double y1, double z1, double[] up, double[] down, double[] sides,
		double rx, double ry, double rz, double ox, double oy, double oz, String texture, boolean standing) {
		Part(double x0, double y0, double z0, double x1, double y1, double z1, double[] up, double[] down, double[] sides, double rx, double ry,
			double rz, double ox, double oy, double oz, String texture) {
			this(x0, y0, z0, x1, y1, z1, up, down, sides, rx, ry, rz, ox, oy, oz, texture, false);
		}

		Part scaled(double f, double cy) {
			return new Part(8 + (this.x0 - 8) * f, cy + (this.y0 - cy) * f, 8 + (this.z0 - 8) * f, 8 + (this.x1 - 8) * f, cy + (this.y1 - cy) * f,
				8 + (this.z1 - 8) * f, this.up, this.down, this.sides, this.rx, this.ry, this.rz, 8 + (this.ox - 8) * f, cy + (this.oy - cy) * f,
				8 + (this.oz - 8) * f, this.texture, this.standing);
		}

		Part shifted(double dy) {
			return new Part(this.x0, this.y0 + dy, this.z0, this.x1, this.y1 + dy, this.z1, this.up, this.down, this.sides, this.rx, this.ry, this.rz,
				this.ox, this.oy + dy, this.oz, this.texture, this.standing);
		}

		/** How high it reaches: its branches only hang down from where they are fastened. */
		double top() {
			return this.y1;
		}

		/** Turned round its own length (x) too: a ribbon of tinsel twisted. */
		Part twisted(double degrees) {
			return new Part(this.x0, this.y0, this.z0, this.x1, this.y1, this.z1, this.up, this.down, this.sides, degrees, this.ry, this.rz,
				this.ox, this.oy, this.oz, this.texture);
		}
	}

	private static Part box(double x0, double y0, double z0, double x1, double y1, double z1, double[] all) {
		return new Part(x0, y0, z0, x1, y1, z1, all, all, all, 0, 0, 0, 8, 8, 8, "f");
	}

	/** Where the crown starts and ends (pixels over the foot) and how wide it is at the bottom, by the fir's height. */
	static double bottom(int height) {
		return height == 1 ? 4.5 : 3.0;
	}

	static double top(int height) {
		return height * 16.0 - 1.0;
	}

	static double widest(int height) {
		return height == 1 ? 7.0 : height == 2 ? 10.5 : height == 4 ? 17.0 : 26.0;
	}

	/** The firs: their names and heights in blocks. */
	private static final String[] NAMES = {"small_fir", "fir", "big_fir", "huge_fir"};
	private static final int[] HEIGHTS = {1, 2, 4, 8};
	/** As many parts as the tallest fir has blocks (FirBlock.PART). */
	private static final int PARTS = 8;

	/** How far the tips reach from the trunk at this share of the crown's height, 0 at the bottom, 1 at the top. */
	static double reach(int height, double share) {
		return 0.8 + (widest(height) - 0.8) * (1.0 - share);
	}

	private static List<Part> fir(int height) {
		List<Part> parts = new ArrayList<>();
		double bottom = bottom(height);
		double top = top(height);
		if (height == 1) {
			parts.add(box(5, 0, 5, 11, 3.5, 11, POT));
			parts.add(box(4.5, 3.5, 4.5, 11.5, 4.5, 11.5, POT));
			parts.add(new Part(5.5, 4.5, 5.5, 10.5, 4.6, 10.5, SOIL, SOIL, SOIL, 0, 0, 0, 8, 8, 8, "f"));
		} else if (height <= 2) {
			parts.add(box(1.5, 0, 7, 14.5, 1.5, 9, WOOD));
			parts.add(box(7, 0, 1.5, 9, 1.5, 14.5, WOOD));
			parts.add(box(6.5, 1.5, 6.5, 9.5, 2.5, 9.5, WOOD));
		} else {
			// A broader, heavier cross under a tall fir.
			double arm = height == 4 ? 7.5 : 11.0;
			parts.add(box(8 - arm, 0, 6.5, 8 + arm, 2, 9.5, WOOD));
			parts.add(box(6.5, 0, 8 - arm, 9.5, 2, 8 + arm, WOOD));
			parts.add(box(5.5, 2, 5.5, 10.5, 3, 10.5, WOOD));
		}

		double trunk = height == 1 || height == 2 ? 1.0 : height == 4 ? 1.5 : 2.5;
		parts.addAll(column(8 - trunk, height == 1 ? 4.5 : 1.5, 8 - trunk, 8 + trunk, top - 9, 8 + trunk, BARK));
		int tiers = height == 1 ? 5 : height == 2 ? 8 : height == 4 ? 14 : 22;
		double spike = height == 1 ? 1.5 : 2.0;
		double droop = Math.toRadians(DROOP);
		for (int i = 0; i < tiers; i++) {
			// The tips of each tier evenly up the crown; each tier fastened higher, as far as its branches hang.
			double tip = bottom + (top - spike - bottom) * i / tiers;
			double share = (tip - bottom) / (top - bottom);
			double reach = reach(height, share);
			double length = reach / Math.cos(droop);
			double attach = tip + length * Math.sin(droop);
			// The core: dense needles round the trunk, up to where the next tier's tips come.
			double core = Math.max(0.9, reach * 0.42);
			double nextTip = bottom + (top - spike - bottom) * (i + 1) / tiers;
			parts.add(box(8 - core, tip + 0.5, 8 - core, 8 + core, Math.min(top - spike, nextTip + 1.2), 8 + core, CORE));
			double turn = i % 2 == 0 ? 0 : 22.5;
			// A little off here and there, as branches grow: the same every time (the random is seeded by the tier).
			Random random = new Random(height * 100L + i);
			for (int k = 0; k < 8; k++) {
				parts.add(branch(attach, length * (0.94 + random.nextDouble() * 0.1), DROOP + random.nextDouble() * 6 - 3, turn + k * 45 + random.nextDouble() * 10 - 5,
					BRANCH_SNOW));
				parts.add(branch(attach + 0.9, length * (0.74 + random.nextDouble() * 0.08), DROOP + 5 + random.nextDouble() * 4, turn + 22.5 + k * 45
					+ random.nextDouble() * 8 - 4, BRANCH));
			}
		}

		// The leader: two crossed planes of needles up to the top, over a last small tier.
		double leaderBottom = top - spike - 5;
		parts.add(new Part(5, leaderBottom, 8, 11, top, 8, null, null, LEADER, 0, 45, 0, 8, leaderBottom, 8, "f"));
		parts.add(new Part(8, leaderBottom, 5, 8, top, 11, null, null, LEADER, 0, 45, 0, 8, leaderBottom, 8, "f"));
		return parts;
	}

	/**
	 * One branch fastened to the trunk at this height, pointing out at this angle round it and drooping. One too long to
	 * lie out from the trunk in a model's 24 pixels (a huge fir's lowest) stands up from where it is fastened and is laid
	 * down by its turn instead.
	 */
	private static Part branch(double attach, double length, double droop, double yaw, double[] top) {
		double base = 0.6;
		double width = Math.max(2.6, length * 1.05);
		if (8 + base + length > 32) {
			return new Part(8 - width / 2, attach + base, 8, 8 + width / 2, attach + base + length, 8, top, UNDER, null, 90 + droop, yaw, 0, 8, attach, 8,
				"f", true);
		}

		return new Part(8 - width / 2, attach, 8 + base, 8 + width / 2, attach, 8 + base + length, top, UNDER, null, droop, yaw, 0, 8, attach, 8, "f");
	}

	/** An upright box, in pieces a block tall when it is too tall for one model. */
	private static List<Part> column(double x0, double y0, double z0, double x1, double y1, double z1, double[] all) {
		if (block(y0, y1) >= 0) {
			return List.of(box(x0, y0, z0, x1, y1, z1, all));
		}

		List<Part> pieces = new ArrayList<>();
		for (double from = y0; from < y1; from = Math.floor(from / 16) * 16 + 16) {
			pieces.add(box(x0, from, z0, x1, Math.min(y1, Math.floor(from / 16) * 16 + 16), z1, all));
		}

		return pieces;
	}

	/**
	 * The fir's block whose model holds a box from y0 to y1 (pixels over the foot): a model reaches from a block under
	 * its own to two over, so the lowest that reaches its top; -1 if none holds it all.
	 */
	private static int block(double y0, double y1) {
		int block = Math.max(0, (int) Math.ceil((y1 - 32.0) / 16.0 - 1.0E-6));
		return y0 - 16.0 * block >= -16.0 - 1.0E-6 ? block : -1;
	}

	public static void main(String[] args) throws IOException {
		textures();
		for (int fir = 0; fir < NAMES.length; fir++) {
			int height = HEIGHTS[fir];
			List<Part> all = fir(height);
			String name = NAMES[fir];
			// A model reaches from a block under its own to two over: each box goes to the lowest block of the fir that
			// holds it, moved down by that block's height.
			List<List<Part>> blocks = new ArrayList<>();
			for (int part = 0; part < height; part++) {
				blocks.add(new ArrayList<>());
			}

			for (Part part : all) {
				int block = block(part.y0, part.top());
				if (block < 0 || block >= height) {
					throw new IllegalStateException(name + ": a box from " + part.y0 + " to " + part.top() + " fits no block");
				}

				blocks.get(block).add(part.shifted(-16.0 * block));
			}

			String[] models = new String[PARTS];
			for (int part = 0; part < PARTS; part++) {
				String model = part == 0 ? name : part == 1 ? name + "_upper" : name + "_" + part;
				if (part < height && !blocks.get(part).isEmpty()) {
					write(ASSETS.resolve("models/block/" + model + ".json"), model(blocks.get(part), ""));
					models[part] = model;
				} else {
					models[part] = "empty";
				}
			}

			// The item: the whole fir, made small enough to fit.
			double fit = Math.min(1.0, 31.0 / top(height));
			List<Part> item = new ArrayList<>();
			for (Part part : all) {
				item.add(part.scaled(fit, 0));
			}

			write(ASSETS.resolve("models/item/" + name + ".json"), model(item, DISPLAY));
			write(ASSETS.resolve("items/" + name + ".json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "\" }\n}\n");
			StringBuilder states = new StringBuilder("{\n\t\"variants\": {\n");
			for (int part = 0; part < PARTS; part++) {
				states.append("\t\t\"part=").append(part).append("\": { \"model\": \"fairtrade:block/").append(models[part]).append("\" }")
					.append(part < PARTS - 1 ? ",\n" : "\n");
			}

			write(ASSETS.resolve("blockstates/" + name + ".json"), states.append("\t}\n}\n").toString());
		}

		garlands();
	}

	// ---- The garlands ------------------------------------------------------------------------------------------------------

	/** Colours of garland.png, squares of 4 by 4. */
	private static final int WIRE = 0, BULB_RED = 1, BULB_YELLOW = 2, BULB_BLUE = 3, BULB_GREEN = 4, TINSEL_GOLD = 5, TINSEL_LIGHT = 6,
		TINSEL_SILVER = 7, CAP = 8, BALL_RED = 9, BALL_GOLD = 10, BALL_BLUE = 11, BALL_SILVER = 12, CANE_WHITE = 13, CANE_RED = 14, BALL_CAP = 15;
	private static final int[] GARLAND = {0x1E3A24, 0xFF4A3C, 0xFFD54A, 0x4A8CFF, 0x5CE07A, 0xD9A82E, 0xFFE58A, 0xD8DEE6, 0x9A9AA0, 0xC42E28,
		0xE6B03A, 0x386BCB, 0xC6CBD3, 0xF1EFE6, 0xC8302A, 0xF2C43D};

	/**
	 * A strand from x 0 to 16 (the item display stretches it to the gap between two places), its ends at the middle's
	 * height and sagging between: lights on a wire, or a fluffy tinsel.
	 */
	private static void garlands() throws IOException {
		BufferedImage palette = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int color = GARLAND[y / 4 * 4 + x / 4];
				double shade = x % 4 + y % 4 <= 1 ? 1.15 : x % 4 == 3 || y % 4 == 3 ? 0.85 : 1.0;
				palette.setRGB(x, y, 0xFF000000 | shade(color >> 16, shade) << 16 | shade(color >> 8, shade) << 8 | shade(color, shade));
			}
		}

		ImageIO.write(palette, "png", ASSETS.resolve("textures/block/garland.png").toFile());
		double sag = 2.6;
		List<Part> lights = new ArrayList<>();
		List<Part> tinsel = new ArrayList<>();
		int pieces = 4;
		int[] bulbs = {BULB_RED, BULB_YELLOW, BULB_BLUE, BULB_GREEN};
		for (int i = 0; i < pieces; i++) {
			double x0 = 16.0 * i / pieces;
			double x1 = 16.0 * (i + 1) / pieces;
			double y0 = 8 - sag(x0 / 16, sag);
			double y1 = 8 - sag(x1 / 16, sag);
			double angle = Math.toDegrees(Math.atan2(y1 - y0, x1 - x0));
			double length = Math.hypot(x1 - x0, y1 - y0);
			lights.add(strand(x0, y0, length, 0.45, angle, WIRE));
			tinsel.add(strand(x0, y0, length, 1.3, angle, TINSEL_GOLD));
			tinsel.add(strand(x0, y0 + 0.2, length, 0.7, angle, TINSEL_LIGHT).twisted(35));
			tinsel.add(strand(x0, y0 - 0.2, length, 0.7, angle, TINSEL_SILVER).twisted(-35));
			double bx = (x0 + x1) / 2;
			double by = 8 - sag(bx / 16, sag);
			lights.add(pal(bx - 0.4, by - 0.9, 7.6, bx + 0.4, by - 0.3, 8.4, CAP));
			lights.add(pal(bx - 0.7, by - 2.4, 7.3, bx + 0.7, by - 0.9, 8.7, bulbs[i]));
		}

		write(ASSETS.resolve("models/item/fir_lights_strand.json"), model(lights, STRAND));
		write(ASSETS.resolve("models/item/tinsel_strand.json"), model(tinsel, STRAND));
		for (String name : new String[] {"fir_lights_strand", "tinsel_strand"}) {
			write(ASSETS.resolve("items/" + name + ".json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "\" }\n}\n");
		}

		icon("fir_lights", true);
		icon("tinsel", false);
		ornaments();
	}

	/**
	 * The ornaments as they hang on a fir, solid and still (an item display shows each, ..._hung, its middle at 8, 8, 8):
	 * a round ball of five layers, each an octagon of two crossed boxes, a glint on each side, a gold cap and a loop; a
	 * striped cane.
	 */
	private static void ornaments() throws IOException {
		String[] names = {"red", "gold", "blue", "silver"};
		int[] colors = {BALL_RED, BALL_GOLD, BALL_BLUE, BALL_SILVER};
		// The layers from the bottom up: where each starts and ends, and how far out it reaches.
		double[][] layers = {{4.0, 5.0, 2.0}, {5.0, 6.0, 3.2}, {6.0, 10.0, 4.0}, {10.0, 11.0, 3.2}, {11.0, 12.0, 2.0}};
		double r = 4.0;
		double cut = 0.6;
		for (int i = 0; i < names.length; i++) {
			int color = colors[i];
			List<Part> ball = new ArrayList<>();
			for (double[] layer : layers) {
				double h = layer[2];
				ball.add(pal(8 - h, layer[0], 8 - h * cut, 8 + h, layer[1], 8 + h * cut, color));
				ball.add(pal(8 - h * cut, layer[0], 8 - h, 8 + h * cut, layer[1], 8 + h, color));
			}

			// A glint up and to one side on each face of the middle, a hair out of it.
			ball.add(pal(6.0, 8.6, 8 - r - 0.06, 7.0, 9.6, 8 - r, CANE_WHITE));
			ball.add(pal(9.0, 8.6, 8 + r, 10.0, 9.6, 8 + r + 0.06, CANE_WHITE));
			ball.add(pal(8 - r - 0.06, 8.6, 9.0, 8 - r, 9.6, 10.0, CANE_WHITE));
			ball.add(pal(8 + r, 8.6, 6.0, 8 + r + 0.06, 9.6, 7.0, CANE_WHITE));
			ball.add(pal(6.9, 11.8, 6.9, 9.1, 12.8, 9.1, BALL_CAP));
			ball.add(pal(7.7, 12.8, 7.9, 8.3, 14.0, 8.1, CAP));
			hung("ornament_" + names[i], ball);
		}

		// The cane: a stick of white and red bands, its crook over the top and down the other side.
		List<Part> cane = new ArrayList<>();
		double w = 0.7;
		double x = 6.5;
		for (int k = 0; k < 6; k++) {
			cane.add(pal(x - w, 2 + k * 1.5, 8 - w, x + w, 3.5 + k * 1.5, 8 + w, k % 2 == 0 ? CANE_WHITE : CANE_RED));
		}

		cane.add(pal(x - w, 11, 8 - w, x + w, 12.4, 8 + w, CANE_WHITE));
		cane.add(pal(x + w - 0.1, 11.7, 8 - w, x + w + 1.5, 13.1, 8 + w, CANE_RED));
		cane.add(pal(x + w + 1.4, 11, 8 - w, x + w + 2.8, 12.4, 8 + w, CANE_WHITE));
		cane.add(pal(x + w + 1.4, 9.8, 8 - w, x + w + 2.8, 11, 8 + w, CANE_RED));
		hung("ornament_cane", cane);
	}

	private static void hung(String name, List<Part> parts) throws IOException {
		write(ASSETS.resolve("models/item/" + name + "_hung.json"), model(parts, STRAND));
		write(ASSETS.resolve("items/" + name + "_hung.json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "_hung\" }\n}\n");
	}

	private static double sag(double along, double depth) {
		return 4 * depth * along * (1 - along);
	}

	private static Part strand(double x, double y, double length, double thick, double angle, int color) {
		double[] uv = pal(color);
		return new Part(x, y - thick / 2, 8 - thick / 2, x + length, y + thick / 2, 8 + thick / 2, uv, uv, uv, 0, 0, angle, x, y, 8, "g");
	}

	private static Part pal(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
		double[] uv = pal(color);
		return new Part(x0, y0, z0, x1, y1, z1, uv, uv, uv, 0, 0, 0, 8, 8, 8, "g");
	}

	private static double[] pal(int color) {
		return new double[] {color % 4 * 4 + 1, color / 4 * 4 + 1, 2};
	}

	private static void icon(String name, boolean lights) throws IOException {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		int[] colors = {0xFFFF4A3C, 0xFFFFD54A, 0xFF4A8CFF, 0xFF5CE07A};
		for (int loop = 0; loop < 2; loop++) {
			for (int x = 1; x < 15; x++) {
				int y = (int) Math.round(4 + loop * 6 + 3.2 * Math.sin(Math.PI * (x - 1) / 13.0));
				if (lights) {
					image.setRGB(x, y, 0xFF1E3A24);
					if ((x + loop * 2) % 4 == 1 && y + 2 < 16) {
						int color = colors[(x / 4 + loop) % 4];
						image.setRGB(x, y + 1, color);
						image.setRGB(x, y + 2, color);
					}
				} else {
					image.setRGB(x, y, (x + loop) % 3 == 0 ? 0xFFFFE58A : 0xFFD9A82E);
					image.setRGB(x, y - 1, (x + loop) % 2 == 0 ? 0xFFD8DEE6 : 0xFFB8862A);
					image.setRGB(x, y + 1, (x + loop) % 2 == 1 ? 0xFFD8DEE6 : 0xFFB8862A);
				}
			}
		}

		ImageIO.write(image, "png", ASSETS.resolve("textures/item/" + name + ".png").toFile());
		write(ASSETS.resolve("models/item/" + name + ".json"), "{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": { \"layer0\": \"fairtrade:item/"
			+ name + "\" }\n}\n");
		write(ASSETS.resolve("items/" + name + ".json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/" + name + "\" }\n}\n");
	}

	// ---- The textures ------------------------------------------------------------------------------------------------------

	private static final int[] NEEDLE = {0xFF1D4527, 0xFF265A31, 0xFF2F6B3A, 0xFF3B7E45, 0xFF4A9252};
	private static final int[] DARK = {0xFF112C18, 0xFF17381F, 0xFF1D4527};
	private static final int SNOW = 0xFFEEF5F8, SNOW_SHADE = 0xFFC9DAE4;

	private static void textures() throws IOException {
		BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		Random random = new Random(2026_12_24L);
		branch(image, 0, 0, random, true, false);
		branch(image, 16, 0, random, false, false);
		branch(image, 32, 0, random, false, true);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				// The core: dense needles, opaque.
				image.setRGB(48 + x, y, (x + 2 * y) % 5 == 0 ? NEEDLE[2] : DARK[random.nextInt(DARK.length)]);
				// Bark: dark stripes up the trunk.
				int bark = x % 4 == 0 ? 0xFF3E2A1A : random.nextInt(5) == 0 ? 0xFF6A4A2E : 0xFF553A24;
				image.setRGB(x, 16 + y, bark);
				// The stand's wood: planks.
				int wood = y % 8 == 7 ? 0xFF5A3E22 : random.nextInt(6) == 0 ? 0xFF8E6638 : 0xFF7C5730;
				image.setRGB(16 + x, 16 + y, wood);
				// The pot: red clay with a light band.
				int pot = y >= 2 && y <= 3 ? 0xFFD9584A : random.nextInt(7) == 0 ? 0xFF8A2A22 : 0xFFA8382E;
				image.setRGB(32 + x, 16 + y, pot);
				image.setRGB(48 + x, 16 + y, random.nextInt(4) == 0 ? 0xFF3A2616 : 0xFF2A1C10);
			}
		}

		// The leader: a narrow tuft of needles up to a point.
		for (int y = 0; y < 16; y++) {
			double half = 1.0 + 6.5 * y / 15.0;
			for (int x = 0; x < 16; x++) {
				double off = Math.abs(x - 7.5);
				if (off <= half - (y % 3 == 0 ? 1 : 0)) {
					image.setRGB(x, 32 + y, off < 1 ? 0xFF2A3B22 : NEEDLE[1 + (x + y) % 3]);
				}
			}
		}

		Files.createDirectories(ASSETS.resolve("textures/block"));
		ImageIO.write(image, "png", ASSETS.resolve("textures/block/fir.png").toFile());
	}

	/**
	 * A branch seen from above, its base at the top of the square (v 0, by the trunk) and its tip at the bottom: a twig
	 * down the middle, needles slanting out and forwards, its edge ragged, narrowing to the tip. Snow lies along it.
	 */
	private static void branch(BufferedImage image, int ox, int oy, Random random, boolean snow, boolean under) {
		for (int v = 0; v < 16; v++) {
			double half = 7.6 - 4.6 * Math.pow(v / 15.0, 1.4);
			for (int u = 0; u < 16; u++) {
				double off = Math.abs(u - 7.5);
				// Ragged: every third row the needles' ends stick out less, and now and then one more.
				double edge = half - ((v + (u < 8 ? 0 : 1)) % 3 == 0 ? 1.4 : 0) - (random.nextInt(9) == 0 ? 1 : 0);
				if (off > edge || v == 15 && off > 1.5) {
					continue;
				}

				int color;
				if (under) {
					color = off < 0.8 ? 0xFF2C2A1A : DARK[(u + v) % DARK.length];
				} else if (off < 0.8) {
					color = 0xFF33402A;
				} else {
					// Needles slant forwards: light along lines going out and down.
					int line = (int) Math.round(off + v * 0.8) % 3;
					color = NEEDLE[line == 0 ? 4 : line == 1 ? 2 : 1 + random.nextInt(2)];
					if (off > edge - 1) {
						color = NEEDLE[1];
					}
				}

				if (snow && !under && off < edge - 0.5 && v > 3) {
					double lump = Math.sin(u * 1.7 + v * 0.9) + Math.sin(u * 0.6 - v * 1.3);
					if (lump > 0.9 && off < 4.5) {
						color = lump > 1.4 ? SNOW : SNOW_SHADE;
					}
				}

				image.setRGB(ox + u, oy + v, color);
			}
		}
	}

	// ---- Writing -----------------------------------------------------------------------------------------------------------

	private static final String DISPLAY = """
		,
			"display": {
				"gui": { "rotation": [30, 225, 0], "translation": [0, -2.5, 0], "scale": [0.6, 0.6, 0.6] },
				"ground": { "translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3] },
				"fixed": { "scale": [0.6, 0.6, 0.6] },
				"thirdperson_righthand": { "rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375] },
				"firstperson_righthand": { "rotation": [0, 45, 0], "translation": [0, -2, 0], "scale": [0.45, 0.45, 0.45] }
			}""";

	/** A strand as an item display shows it: as modelled, 0 to 16 across its length. */
	private static final String STRAND = """
		,
			"display": {
				"fixed": { "rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1] },
				"gui": { "rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [1, 1, 1] }
			}""";

	private static String model(List<Part> parts, String display) {
		boolean garland = !parts.isEmpty() && parts.getFirst().texture.equals("g");
		String texture = garland ? "fairtrade:block/garland" : "fairtrade:block/fir";
		StringBuilder out = new StringBuilder("{\n\t\"ambientocclusion\": false,\n");
		out.append("\t\"textures\": { \"f\": \"fairtrade:block/fir\", \"g\": \"fairtrade:block/garland\", \"particle\": \"").append(texture).append("\" },\n");
		out.append("\t\"elements\": [\n");
		for (int i = 0; i < parts.size(); i++) {
			Part p = parts.get(i);
			out.append("\t\t{ \"from\": ").append(point(p.x0, p.y0, p.z0)).append(", \"to\": ").append(point(p.x1, p.y1, p.z1)).append(",");
			if (p.rx != 0 || p.ry != 0 || p.rz != 0) {
				out.append(String.format(Locale.ROOT, " \"rotation\": { \"x\": %.2f, \"y\": %.2f, \"z\": %.2f, \"origin\": %s },", p.rx, p.ry, p.rz,
					point(p.ox, p.oy, p.oz)));
			}

			List<String> faces = new ArrayList<>();
			if (p.standing) {
				// Laid down by its turn, the north face looks up: its picture turned round so that it runs from the trunk
				// out as an up face's does.
				faces.add("\"north\": " + face(p.up, p.texture).replace(", \"texture\"", ", \"rotation\": 180, \"texture\""));
				faces.add("\"south\": " + face(flipped(p.down), p.texture));
			} else if (p.up != null) {
				faces.add("\"up\": " + face(p.up, p.texture));
			}

			if (!p.standing && p.down != null) {
				faces.add("\"down\": " + face(flipped(p.down), p.texture));
			}

			if (p.sides != null) {
				for (String side : new String[] {"north", "east", "south", "west"}) {
					faces.add("\"" + side + "\": " + face(p.sides, p.texture));
				}
			}

			out.append(" \"faces\": { ").append(String.join(", ", faces)).append(" } }").append(i + 1 < parts.size() ? ",\n" : "\n");
		}

		return out.append("\t]").append(display.stripTrailing()).append("\n}\n").toString();
	}

	/** A down face reads its square from the other end (v from the south), so that it lies under the up face's picture. */
	private static double[] flipped(double[] uv) {
		return uv.length > 2 ? uv : new double[] {uv[0], uv[1] + 4, uv[0] + 4, uv[1]};
	}

	/** A square of 4 by 4 units, or for a palette colour (three numbers) a small square inside it; four numbers as they are. */
	private static String face(double[] uv, String texture) {
		if (uv.length == 4) {
			return String.format(Locale.ROOT, "{ \"uv\": [%.2f, %.2f, %.2f, %.2f], \"texture\": \"#%s\" }", uv[0], uv[1], uv[2], uv[3], texture);
		}

		double size = uv.length > 2 ? uv[2] : 4;
		return String.format(Locale.ROOT, "{ \"uv\": [%.2f, %.2f, %.2f, %.2f], \"texture\": \"#%s\" }", uv[0], uv[1], uv[0] + size, uv[1] + size, texture);
	}

	private static String point(double x, double y, double z) {
		return String.format(Locale.ROOT, "[%.3f, %.3f, %.3f]", x, y, z);
	}

	private static int shade(int channel, double by) {
		return (int) Math.min(255, Math.max(0, (channel & 0xFF) * by));
	}

	private static void write(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}
}
