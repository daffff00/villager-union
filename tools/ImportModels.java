import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

/**
 * Brings martyr_1's Blockbench models (the ledger, the tablet with its papers, the calendars, the board on a wall) into
 * the mod's assets: Latin names, the frames of the hand animations (the ledger opens and turns a page, the tablet's
 * paper flips up), and copies for 1.21.1, where a part turns by 22.5 or 45 degrees round one axis only. Draws the
 * holiday garland too, with a .bbmodel of it in art/ to go on with in Blockbench.
 *
 * <p>Run from the project folder: java -cp gson.jar tools/ImportModels.java "folder with the models"
 */
public final class ImportModels {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final Path OLD_ASSETS = Path.of("versions/1.21.1/src/main/resources/assets/fairtrade");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String[] FACES = {"north", "south", "west", "east", "up", "down"};

	public static void main(String[] args) throws IOException {
		Path from = Path.of(args[0]);
		ledger(from.resolve("Гроссбух"));
		tablet(from);
		calendars(from.resolve("недоделки/КАЛЕНДАРЬ"));
		wallBoard(from.resolve("market board/market board on wall/1x1"));
		garland();
	}

	// ---- The ledger --------------------------------------------------------------------------------------------------

	private static void ledger(Path from) throws IOException {
		texture(from.resolve("Гроссбух закрытый/Гроссбух.png"), "item/ledger_closed");
		texture(from.resolve("Гроссбух открытый/Гроссбух открытый.png"), "item/ledger_open");
		JsonObject closed = read(from.resolve("Гроссбух закрытый/Гроссбух.json"));
		JsonObject open = read(from.resolve("Гроссбух открытый/Гроссбух открытый.json"));
		every(closed, "item/ledger_closed");
		every(open, "item/ledger_open");
		write(ASSETS, "item/ledger/closed", closed);
		write(OLD_ASSETS, "item/ledger", old(closed));
		write(ASSETS, "item/ledger/open", open);
		double[] times = {0.22, 0.48, 0.76};
		for (int i = 0; i < times.length; i++) {
			write(ASSETS, "item/ledger/opening_" + (i + 1), opening(open, closed, times[i]));
		}

		double[] angles = {-42, -88, -134};
		for (int i = 0; i < angles.length; i++) {
			JsonObject turning = open.deepCopy();
			JsonObject sheet = part(open, "тонкебумажка2", "sheet");
			box(sheet, new double[] {0.75, 1.4, 7.5}, new double[] {15.25, 1.4, 16.25});
			turn(sheet, "x", angles[i], new double[] {0.75, 1.4, 7.5});
			turning.getAsJsonArray("elements").add(sheet);
			turning.remove("groups");
			write(ASSETS, "item/ledger/turning_" + (i + 1), turning);
		}
	}

	/** The ledger t of the way from closed to open: the top cover swings over round the spine, the spine lies down. */
	private static JsonObject opening(JsonObject open, JsonObject closed, double t) {
		JsonObject model = new JsonObject();
		model.add("texture_size", open.get("texture_size"));
		model.add("textures", open.get("textures"));
		JsonArray elements = new JsonArray();
		JsonObject bottom = part(open, "верх", "bottom cover");
		box(bottom, new double[] {0.5, 0, mix(4.5, 8, t)}, new double[] {15.5, 0.5, mix(13.5, 17, t)});
		turn(bottom, "x", mix(0, -15, t), new double[] {0.5, 0, mix(4.5, 8, t)});
		elements.add(bottom);

		double pivotY = mix(1.5, 0.5, t);
		double pivotZ = mix(4.5, 7, t);
		double cover = mix(0, -162.5, t);
		JsonObject top = part(open, "низ", "top cover");
		box(top, new double[] {0.5, pivotY, pivotZ}, new double[] {15.5, pivotY + 0.5, pivotZ + 9});
		turn(top, "x", cover, new double[] {0.5, pivotY, pivotZ});
		elements.add(top);

		double shift = mix(0, 4, t);
		JsonObject spine = part(open, "боребух", "spine");
		box(spine, new double[] {0.25, -0.25, 3.25 + shift}, new double[] {15.75, 2.25, 4.75 + shift});
		turn(spine, "x", -90 * t, new double[] {0.5, 0, 4.5 + shift});
		elements.add(spine);
		for (double x : new double[] {2, 7, 12}) {
			JsonObject clasp = part(open, "золотая хуйня", "clasp");
			box(clasp, new double[] {x, -0.5, 3 + shift}, new double[] {x + 2, 2.5, 4 + shift});
			turn(clasp, "x", -90 * t, new double[] {x, 0, 4.5 + shift});
			elements.add(clasp);
		}

		double y = mix(0.25, 0.75, t);
		double z = mix(4.5, 8, t);
		JsonObject right = part(open, "бумажки", "pages");
		box(right, new double[] {0.75, y, z}, new double[] {15.25, y + mix(0.9, 1.25, t), z + 8.75});
		turn(right, "x", mix(0, -17.5, t), new double[] {0.75, y - 1, z + 2.25});
		elements.add(right);

		// The pages under the cover, held to it as in the open book.
		double swung = cover + 162.5;
		double a = Math.toRadians(swung);
		double originY = 0.75 * Math.cos(a) + 6.5 * Math.sin(a) + pivotY;
		double originZ = 0.75 * Math.sin(a) - 6.5 * Math.cos(a) + pivotZ;
		JsonObject left = part(open, "бумажки2", "pages under the cover");
		box(left, new double[] {0.75, originY + 1, originZ - 2.25}, new double[] {15.25, originY + 1 + mix(0.35, 1.25, t), originZ + 6.5});
		turn(left, "x", 20 + swung, new double[] {0.75, originY, originZ});
		elements.add(left);
		model.add("elements", elements);

		JsonObject display = open.getAsJsonObject("display").deepCopy();
		for (String hand : new String[] {"firstperson_righthand", "firstperson_lefthand"}) {
			double[] before = numbers(closed.getAsJsonObject("display").getAsJsonObject(hand).get("translation"));
			double[] after = numbers(display.getAsJsonObject(hand).get("translation"));
			display.getAsJsonObject(hand).add("translation", array(mix(before[0], after[0], t), mix(before[1], after[1], t), mix(before[2], after[2], t)));
		}

		model.add("display", display);
		return model;
	}

	// ---- The tablet --------------------------------------------------------------------------------------------------

	private static void tablet(Path from) throws IOException {
		texture(from.resolve("Планшет/цвета/планшет.png"), "item/tablet_board");
		Path papers = from.resolve("планшет с листочкам");
		JsonObject model = read(papers.resolve("Планшет с листочками.json"));
		JsonObject textures = new JsonObject();
		textures.addProperty("0", "fairtrade:item/tablet_board");
		textures.addProperty("23", "fairtrade:item/tablet_paper_2");
		textures.addProperty("particle", "fairtrade:item/tablet_board");
		model.add("textures", textures);
		// Paper 2, a chart, is the one that shows while nobody turns them.
		write(ASSETS, "item/tablet/paper_2", model);
		// 1.21.1 has no item model properties: the paper on top of the tablet (TabletSheets) is picked by its custom model data.
		JsonObject still = old(model);
		JsonArray overrides = new JsonArray();
		for (int i = 1; i <= 7; i++) {
			JsonObject override = new JsonObject();
			JsonObject predicate = new JsonObject();
			predicate.addProperty("custom_model_data", i);
			override.add("predicate", predicate);
			override.addProperty("model", "fairtrade:item/tablet/paper_" + i);
			overrides.add(override);
			JsonObject child = new JsonObject();
			child.addProperty("parent", "fairtrade:item/union_tablet");
			JsonObject own = new JsonObject();
			own.addProperty("23", "fairtrade:item/tablet_paper_" + i);
			child.add("textures", own);
			write(OLD_ASSETS, "item/tablet/paper_" + i, child);
		}

		still.add("overrides", overrides);
		write(OLD_ASSETS, "item/union_tablet", still);
		for (int i = 1; i <= 7; i++) {
			texture(papers.resolve("бумажке" + i + ".png"), "item/tablet_paper_" + i);
			if (i != 2) {
				JsonObject child = new JsonObject();
				child.addProperty("parent", "fairtrade:item/tablet/paper_2");
				JsonObject own = new JsonObject();
				own.addProperty("23", "fairtrade:item/tablet_paper_" + i);
				child.add("textures", own);
				write(ASSETS, "item/tablet/paper_" + i, child);
			}
		}

		double[] angles = {-28, -72, -118};
		for (int i = 0; i < angles.length; i++) {
			JsonObject flip = new JsonObject();
			flip.add("texture_size", model.get("texture_size"));
			JsonObject own = new JsonObject();
			own.addProperty("23", "fairtrade:item/tablet_paper_1");
			own.addProperty("particle", "fairtrade:item/tablet_paper_1");
			flip.add("textures", own);
			JsonObject sheet = part(model, "бумажке", "sheet");
			box(sheet, new double[] {2, 0.95, 1}, new double[] {12.5, 0.95, 9});
			turn(sheet, "z", angles[i], new double[] {12.5, 0.95, 5});
			JsonArray elements = new JsonArray();
			elements.add(sheet);
			flip.add("elements", elements);
			flip.add("display", model.get("display"));
			write(ASSETS, "item/tablet/flip_" + (i + 1), flip);
		}
	}

	// ---- Blocks ------------------------------------------------------------------------------------------------------

	private static void calendars(Path from) throws IOException {
		JsonObject wall = read(from.resolve("НА СТЕНЕ/календарь на стене.json"));
		String[] pictures = {"календарь на стене с картинкой 2", "календарь на стене с картинкой 3", "клаендарь на стене с картинкой 4",
			"календарь на стене с картинкой 5"};
		for (int i = 0; i < pictures.length; i++) {
			String name = "block/calendar_wall_" + (i + 1);
			texture(from.resolve("НА СТЕНЕ/" + pictures[i] + ".png"), name);
			JsonObject model = wall.deepCopy();
			every(model, name);
			clips(model);
			write(ASSETS, name, model);
			write(OLD_ASSETS, name, old(model));
		}

		texture(from.resolve("НА ПОВЕРХНОСТИ/Календарь на поверхности.png"), "block/calendar_desk");
		JsonObject desk = read(from.resolve("НА ПОВЕРХНОСТИ/календарь на поверхности.json"));
		every(desk, "block/calendar_desk");
		// Drawn below the ground and off the middle: onto the floor, over the middle of the block.
		double[][] size = bounds(desk);
		move(desk, 0, -size[0][1], 8 - (size[0][2] + size[1][2]) / 2);
		write(ASSETS, "block/calendar_desk", desk);
		write(OLD_ASSETS, "block/calendar_desk", old(desk));
	}

	/** The two clips have no texture yet: the gray of the sheet's own edge. */
	private static void clips(JsonObject model) {
		for (JsonElement each : model.getAsJsonArray("elements")) {
			for (String face : FACES) {
				JsonObject side = each.getAsJsonObject().getAsJsonObject("faces").getAsJsonObject(face);
				if (side.get("texture").getAsString().equals("#missing")) {
					side.addProperty("texture", "#5");
					side.add("uv", array(0, 8.75, 0.25, 9));
				}
			}
		}
	}

	private static void wallBoard(Path from) throws IOException {
		texture(from.resolve("market board 1x1.png"), "block/market_board_wall");
		JsonObject model = read(from.resolve("market_board 1x1.json"));
		every(model, "block/market_board_wall");
		write(ASSETS, "block/market_board_wall", model);
		write(OLD_ASSETS, "block/market_board_wall", old(model));
	}

	// ---- The garland -------------------------------------------------------------------------------------------------

	/** A string of spruce with lights, 2 blocks long, hanging a little lower in the middle. The lights blink by turns. */
	private static void garland() throws IOException {
		BufferedImage green = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		int[] needles = {0x2F5A2B, 0x3B6E34, 0x24481F, 0x4A7F3F};
		Random random = new Random(26);
		for (int x = 0; x < 16; x++) {
			// Rows 0 to 6: the needles, ragged at both edges; rows 8 and 9: the string.
			int up = random.nextInt(3);
			int down = random.nextInt(3);
			for (int y = up; y < 7 - down; y++) {
				green.setRGB(x, y, 0xFF000000 | needles[random.nextInt(4)]);
			}

			green.setRGB(x, 8, 0xFF2A2018);
			green.setRGB(x, 9, 0xFF3A2C20);
		}

		image(green, "item/garland");
		// Four colors across, two groups down; two frames, the groups shine by turns.
		int[] bright = {0xFF5A4A, 0xFFD64A, 0x6BE06A, 0x6FB4FF};
		BufferedImage lights = new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB);
		for (int frame = 0; frame < 2; frame++) {
			for (int cell = 0; cell < 8; cell++) {
				int color = cell % 4;
				int group = cell / 4;
				for (int pixel = 0; pixel < 16; pixel++) {
					int x = pixel % 4;
					int y = pixel / 4;
					double light = (frame == group ? 1.0 : 0.42) * (x == 0 || y == 3 ? 0.82 : 1.0);
					int rgb = frame == group && x == 1 && y == 1 ? 0xFFF6DC : shade(bright[color], light);
					lights.setRGB(color * 4 + x, frame * 16 + group * 4 + y, 0xFF000000 | rgb);
				}
			}

			for (int x = 0; x < 16; x++) {
				// The lights' caps.
				lights.setRGB(x, frame * 16 + 8, 0xFFB8923A);
				lights.setRGB(x, frame * 16 + 9, 0xFF8F6E28);
			}
		}

		image(lights, "item/garland_lights");
		Files.writeString(ASSETS.resolve("textures/item/garland_lights.png.mcmeta"),
			"{\n\t\"animation\": {\n\t\t\"frametime\": 16,\n\t\t\"interpolate\": true\n\t}\n}\n");

		JsonObject model = new JsonObject();
		JsonObject textures = new JsonObject();
		textures.addProperty("green", "fairtrade:item/garland");
		textures.addProperty("lights", "fairtrade:item/garland_lights");
		textures.addProperty("particle", "fairtrade:item/garland");
		model.add("textures", textures);
		JsonArray elements = new JsonArray();
		for (int i = 0; i < 8; i++) {
			double x = -8 + i * 4;
			double rise = sag(x + 4) - sag(x);
			double angle = Math.toDegrees(Math.atan2(rise, 4));
			double middle = (sag(x) + sag(x + 4)) / 2;
			double half = Math.hypot(4, rise) / 2 + 0.15;
			double[] origin = {x + 2, middle, 8};
			double u = (i % 4) * 4;
			JsonObject string = element("string", new double[] {x + 2 - half, middle - 0.4, 7.6}, new double[] {x + 2 + half, middle + 0.4, 8.4});
			for (String face : FACES) {
				face(string, face, "#green", u, 8, u + 4, 10);
			}

			turn(string, "z", angle, origin);
			elements.add(string);
			JsonObject front = element("needles", new double[] {x + 2 - half, middle - 3.2, 8}, new double[] {x + 2 + half, middle + 2.6, 8});
			face(front, "north", "#green", u, 0, u + 4, 7);
			face(front, "south", "#green", u, 0, u + 4, 7);
			turn(front, "z", angle, origin);
			elements.add(front);
			JsonObject flat = element("needles", new double[] {x + 2 - half, middle, 5.2}, new double[] {x + 2 + half, middle, 10.8});
			face(flat, "up", "#green", u, 0, u + 4, 7);
			face(flat, "down", "#green", u, 0, u + 4, 7);
			turn(flat, "z", angle, origin);
			elements.add(flat);
		}

		for (int i = 0; i < 9; i++) {
			double x = -7 + i * 3.75;
			double y = sag(x) - 1.2 - (i % 2) * 0.9;
			double z = 8 + (i % 3 - 1) * 0.9;
			JsonObject cap = element("cap", new double[] {x - 0.6, y - 0.6, z - 0.6}, new double[] {x + 0.6, y + 0.5, z + 0.6});
			JsonObject light = element("light", new double[] {x - 1, y - 3.1, z - 1}, new double[] {x + 1, y - 0.6, z + 1});
			double u = (i % 4) * 4;
			double v = (i % 2) * 4;
			for (String face : FACES) {
				face(cap, face, "#lights", 0, 8, 2, 10);
				face(light, face, "#lights", u, v, u + 4, v + 4);
			}

			light.addProperty("light_emission", 13);
			light.addProperty("shade", false);
			elements.add(cap);
			elements.add(light);
		}

		model.add("elements", elements);
		model.add("display", JsonParser.parseString("{\"gui\": {\"rotation\": [15, 20, 0], \"translation\": [0, 1, 0], \"scale\": [0.48, 0.48, 0.48]},"
			+ "\"ground\": {\"scale\": [0.4, 0.4, 0.4]}}"));
		write(ASSETS, "item/garland", model);
		write(OLD_ASSETS, "item/garland", old(model));
		Files.createDirectories(Path.of("art"));
		Files.writeString(Path.of("art/garland.bbmodel"), GSON.toJson(blockbench("garland", model, List.of("green", "lights"),
			List.of("item/garland", "item/garland_lights"))) + "\n");
	}

	private static double sag(double x) {
		double s = (x - 8) / 16;
		return 7.5 + 4.5 * s * s;
	}

	private static int shade(int rgb, double by) {
		return (int) (((rgb >> 16) & 255) * by) << 16 | (int) (((rgb >> 8) & 255) * by) << 8 | (int) ((rgb & 255) * by);
	}

	/** The model as a Blockbench project with its textures inside. */
	private static JsonObject blockbench(String name, JsonObject model, List<String> keys, List<String> files) throws IOException {
		JsonObject project = new JsonObject();
		project.add("meta", JsonParser.parseString("{\"format_version\": \"4.10\", \"model_format\": \"java_block\", \"box_uv\": false}"));
		project.addProperty("name", name);
		project.add("resolution", JsonParser.parseString("{\"width\": 16, \"height\": 16}"));
		JsonArray elements = new JsonArray();
		JsonArray outliner = new JsonArray();
		for (JsonElement each : model.getAsJsonArray("elements")) {
			JsonObject element = each.getAsJsonObject().deepCopy();
			JsonElement rotation = element.remove("rotation");
			if (rotation != null) {
				element.add("origin", rotation.getAsJsonObject().get("origin"));
				element.add("rotation", array(0, 0, rotation.getAsJsonObject().get("angle").getAsDouble()));
			}

			JsonObject sides = element.getAsJsonObject("faces");
			for (String face : FACES) {
				if (sides.has(face)) {
					JsonObject side = sides.getAsJsonObject(face);
					side.addProperty("texture", keys.indexOf(side.get("texture").getAsString().substring(1)));
				} else {
					JsonObject none = new JsonObject();
					none.add("uv", array(0, 0, 0, 0));
					none.add("texture", null);
					sides.add(face, none);
				}
			}

			String id = UUID.nameUUIDFromBytes((name + elements.size()).getBytes()).toString();
			element.addProperty("type", "cube");
			element.addProperty("uuid", id);
			elements.add(element);
			outliner.add(id);
		}

		project.add("elements", elements);
		project.add("outliner", outliner);
		JsonArray textures = new JsonArray();
		for (int i = 0; i < keys.size(); i++) {
			JsonObject texture = new JsonObject();
			String file = files.get(i);
			texture.addProperty("name", file.substring(file.indexOf('/') + 1) + ".png");
			texture.addProperty("folder", "item");
			texture.addProperty("namespace", "fairtrade");
			texture.addProperty("id", keys.get(i));
			texture.addProperty("uv_width", 16);
			texture.addProperty("uv_height", 16);
			texture.addProperty("uuid", UUID.nameUUIDFromBytes(keys.get(i).getBytes()).toString());
			texture.addProperty("source", "data:image/png;base64,"
				+ Base64.getEncoder().encodeToString(Files.readAllBytes(ASSETS.resolve("textures/" + file + ".png"))));
			textures.add(texture);
		}

		project.add("textures", textures);
		project.add("display", model.get("display"));
		return project;
	}

	// ---- 1.21.1 ------------------------------------------------------------------------------------------------------

	/** The model for 1.21.1: each turn made of quarter turns, put into the box itself, and the nearest angle it allows. */
	private static JsonObject old(JsonObject model) {
		JsonObject copy = model.deepCopy();
		copy.remove("groups");
		copy.remove("format_version");
		for (JsonElement each : copy.getAsJsonArray("elements")) {
			JsonObject element = each.getAsJsonObject();
			element.remove("light_emission");
			if (!element.has("rotation")) {
				continue;
			}

			JsonObject rotation = element.getAsJsonObject("rotation");
			String axis = "y";
			double angle = 0;
			if (rotation.has("axis")) {
				axis = rotation.get("axis").getAsString();
				angle = rotation.get("angle").getAsDouble();
			} else {
				// Round several axes at once: the biggest turn of them.
				for (String one : new String[] {"x", "y", "z"}) {
					if (Math.abs(rotation.get(one).getAsDouble()) > Math.abs(angle)) {
						axis = one;
						angle = rotation.get(one).getAsDouble();
					}
				}
			}

			double[] origin = numbers(rotation.get("origin"));
			int quarters = (int) Math.round(angle / 90);
			for (int i = 0; i < Math.abs(quarters); i++) {
				quarter(element, axis, quarters > 0, origin);
			}

			double rest = Math.round((angle - quarters * 90) / 22.5) * 22.5;
			element.remove("rotation");
			if (axis.equals("x")) {
				keepMiddle(element, angle - quarters * 90, rest, origin);
			}

			if (rest != 0) {
				turn(element, axis, rest, origin);
			}
		}

		return copy;
	}

	/** Moves a part turned round x by another angle than it should, so that its middle stays where it belongs. */
	private static void keepMiddle(JsonObject element, double should, double turned, double[] origin) {
		double[] from = numbers(element.get("from"));
		double[] to = numbers(element.get("to"));
		double y = (from[1] + to[1]) / 2 - origin[1];
		double z = (from[2] + to[2]) / 2 - origin[2];
		double a = Math.toRadians(should - turned);
		double dy = y * Math.cos(a) - z * Math.sin(a) - y;
		double dz = y * Math.sin(a) + z * Math.cos(a) - z;
		box(element, new double[] {from[0], from[1] + dy, from[2] + dz}, new double[] {to[0], to[1] + dy, to[2] + dz});
	}

	private static void quarter(JsonObject element, String axis, boolean positive, double[] origin) {
		double[] a = spin(numbers(element.get("from")), axis, positive, origin);
		double[] b = spin(numbers(element.get("to")), axis, positive, origin);
		JsonObject faces = element.getAsJsonObject("faces");
		JsonObject turned = new JsonObject();
		// Which corner goes where, on a plain cube, so that flat boxes turn too.
		double[] low = {-1, -1, -1};
		double[] high = {1, 1, 1};
		double[] middle = {0, 0, 0};
		for (String face : FACES) {
			if (!faces.has(face)) {
				continue;
			}

			double[][] old = corners(face, low, high);
			double[] first = spin(old[0], axis, positive, middle);
			double[] second = spin(old[1], axis, positive, middle);
			double[] third = spin(old[2], axis, positive, middle);
			for (String other : FACES) {
				double[][] now = corners(other, low, high);
				for (int at = 0; at < 4; at++) {
					if (same(now[at], first) && same(now[(at + 1) % 4], second) && same(now[(at + 2) % 4], third)) {
						// The picture's top left corner is now at corner "at": turned clockwise that many times.
						JsonObject moved = faces.getAsJsonObject(face).deepCopy();
						int rotation = ((moved.has("rotation") ? moved.get("rotation").getAsInt() : 0) + at * 90) % 360;
						moved.remove("rotation");
						if (rotation != 0) {
							moved.addProperty("rotation", rotation);
						}

						turned.add(other, moved);
					}
				}
			}
		}

		box(element, new double[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])},
			new double[] {Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])});
		element.add("faces", turned);
	}

	private static boolean same(double[] a, double[] b) {
		return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) < 1e-6;
	}

	private static double[] spin(double[] p, String axis, boolean positive, double[] o) {
		double x = p[0] - o[0];
		double y = p[1] - o[1];
		double z = p[2] - o[2];
		double s = positive ? 1 : -1;
		double[] q = switch (axis) {
			case "x" -> new double[] {x, -z * s, y * s};
			case "y" -> new double[] {z * s, y, -x * s};
			default -> new double[] {-y * s, x * s, z};
		};
		return new double[] {q[0] + o[0], q[1] + o[1], q[2] + o[2]};
	}

	/** A face's corners as seen from outside: top left, top right, bottom right, bottom left. */
	private static double[][] corners(String face, double[] a, double[] b) {
		return switch (face) {
			case "north" -> new double[][] {{b[0], b[1], a[2]}, {a[0], b[1], a[2]}, {a[0], a[1], a[2]}, {b[0], a[1], a[2]}};
			case "south" -> new double[][] {{a[0], b[1], b[2]}, {b[0], b[1], b[2]}, {b[0], a[1], b[2]}, {a[0], a[1], b[2]}};
			case "west" -> new double[][] {{a[0], b[1], a[2]}, {a[0], b[1], b[2]}, {a[0], a[1], b[2]}, {a[0], a[1], a[2]}};
			case "east" -> new double[][] {{b[0], b[1], b[2]}, {b[0], b[1], a[2]}, {b[0], a[1], a[2]}, {b[0], a[1], b[2]}};
			case "up" -> new double[][] {{a[0], b[1], a[2]}, {b[0], b[1], a[2]}, {b[0], b[1], b[2]}, {a[0], b[1], b[2]}};
			default -> new double[][] {{a[0], a[1], b[2]}, {b[0], a[1], b[2]}, {b[0], a[1], a[2]}, {a[0], a[1], a[2]}};
		};
	}

	// ---- Reading and writing -----------------------------------------------------------------------------------------

	private static double mix(double a, double b, double t) {
		return a + (b - a) * t;
	}

	private static JsonObject read(Path path) throws IOException {
		return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
	}

	/** Tabs, and lists of numbers on one line. */
	private static void write(Path assets, String name, JsonObject model) throws IOException {
		Path path = assets.resolve("models/" + name + ".json");
		Files.createDirectories(path.getParent());
		String json = GSON.toJson(model);
		StringBuilder out = new StringBuilder();
		Matcher matcher = Pattern.compile("\\[[-\\d.,\\s]*]").matcher(json);
		int last = 0;
		while (matcher.find()) {
			out.append(json, last, matcher.start()).append(matcher.group().replaceAll("\\s+", "").replace(",", ", "));
			last = matcher.end();
		}

		Files.writeString(path, out.append(json.substring(last)).toString().replace("  ", "\t") + "\n");
	}

	private static void texture(Path from, String name) throws IOException {
		Files.copy(from, ASSETS.resolve("textures/" + name + ".png"), StandardCopyOption.REPLACE_EXISTING);
	}

	private static void image(BufferedImage image, String name) throws IOException {
		ImageIO.write(image, "png", ASSETS.resolve("textures/" + name + ".png").toFile());
	}

	/** Every texture of the model is this one. */
	private static void every(JsonObject model, String texture) {
		JsonObject textures = model.getAsJsonObject("textures");
		for (String key : List.copyOf(textures.keySet())) {
			textures.addProperty(key, "fairtrade:" + texture);
		}

		textures.addProperty("particle", "fairtrade:" + texture);
	}

	/** A copy of the model's part, under another name. */
	private static JsonObject part(JsonObject model, String name, String as) {
		for (JsonElement each : model.getAsJsonArray("elements")) {
			if (each.getAsJsonObject().get("name").getAsString().equals(name)) {
				JsonObject copy = each.getAsJsonObject().deepCopy();
				copy.addProperty("name", as);
				return copy;
			}
		}

		throw new IllegalArgumentException("No part " + name);
	}

	private static JsonObject element(String name, double[] from, double[] to) {
		JsonObject element = new JsonObject();
		element.addProperty("name", name);
		box(element, from, to);
		element.add("faces", new JsonObject());
		return element;
	}

	private static void face(JsonObject element, String face, String texture, double u0, double v0, double u1, double v1) {
		JsonObject side = new JsonObject();
		side.add("uv", array(u0, v0, u1, v1));
		side.addProperty("texture", texture);
		element.getAsJsonObject("faces").add(face, side);
	}

	private static void box(JsonObject element, double[] from, double[] to) {
		element.add("from", array(from));
		element.add("to", array(to));
	}

	private static void turn(JsonObject element, String axis, double angle, double[] origin) {
		JsonObject rotation = new JsonObject();
		rotation.addProperty("angle", round(angle));
		rotation.addProperty("axis", axis);
		rotation.add("origin", array(origin));
		element.add("rotation", rotation);
	}

	private static void move(JsonObject model, double x, double y, double z) {
		for (JsonElement each : model.getAsJsonArray("elements")) {
			JsonObject element = each.getAsJsonObject();
			double[] from = numbers(element.get("from"));
			double[] to = numbers(element.get("to"));
			box(element, new double[] {from[0] + x, from[1] + y, from[2] + z}, new double[] {to[0] + x, to[1] + y, to[2] + z});
			if (element.has("rotation")) {
				double[] origin = numbers(element.getAsJsonObject("rotation").get("origin"));
				element.getAsJsonObject("rotation").add("origin", array(origin[0] + x, origin[1] + y, origin[2] + z));
			}
		}
	}

	/** The model's lowest and highest corner, its parts turned round x only. */
	private static double[][] bounds(JsonObject model) {
		double[][] bounds = {{1e9, 1e9, 1e9}, {-1e9, -1e9, -1e9}};
		for (JsonElement each : model.getAsJsonArray("elements")) {
			JsonObject element = each.getAsJsonObject();
			double[] from = numbers(element.get("from"));
			double[] to = numbers(element.get("to"));
			JsonObject rotation = element.getAsJsonObject("rotation");
			double[] origin = numbers(rotation.get("origin"));
			double angle = Math.toRadians(rotation.has("x") ? rotation.get("x").getAsDouble() : rotation.get("angle").getAsDouble());
			for (int i = 0; i < 8; i++) {
				double y = ((i & 2) == 0 ? from[1] : to[1]) - origin[1];
				double z = ((i & 4) == 0 ? from[2] : to[2]) - origin[2];
				double[] p = {(i & 1) == 0 ? from[0] : to[0], y * Math.cos(angle) - z * Math.sin(angle) + origin[1],
					y * Math.sin(angle) + z * Math.cos(angle) + origin[2]};
				for (int k = 0; k < 3; k++) {
					bounds[0][k] = Math.min(bounds[0][k], p[k]);
					bounds[1][k] = Math.max(bounds[1][k], p[k]);
				}
			}
		}

		return bounds;
	}

	private static double[] numbers(JsonElement element) {
		JsonArray array = element.getAsJsonArray();
		double[] numbers = new double[array.size()];
		for (int i = 0; i < numbers.length; i++) {
			numbers[i] = array.get(i).getAsDouble();
		}

		return numbers;
	}

	private static JsonArray array(double... numbers) {
		JsonArray array = new JsonArray();
		for (double number : numbers) {
			double rounded = round(number);
			array.add(rounded == Math.rint(rounded) ? new JsonPrimitive((long) rounded) : new JsonPrimitive(rounded));
		}

		return array;
	}

	private static double round(double number) {
		return Math.round(number * 10000) / 10000.0;
	}
}
