package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;

import java.util.List;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Inlaid hardware on the hand model. The rim is 228 x 168, the paper occupies [28,204) x [18,146). */
final class TabletFittings {
	private static final int WIDTH = 228;
	private static final int HEIGHT = 168;
	private static final float PIXEL = 1.0F / 16;
	private static final float LEFT = 14.75F;
	private static final float TOP = 10.125F;
	static final float LAMP_X = LEFT - 55 * PIXEL;
	static final float LAMP_Z = TOP - 9 * PIXEL;
	static final float COMPASS_X = LEFT - 14 * PIXEL;
	static final float COMPASS_Z = TOP - 14 * PIXEL;
	private static final SheetInk.Surface RIM = (x, y, frame) -> frame.set(
		-PIXEL, 0, 0, 0, 0, 0, -PIXEL, 0, 0, PIXEL, 0, 0, LEFT - x * PIXEL, SheetInk.TOP, TOP - y * PIXEL, 1);
	private static final int SHADE = 0xFF281914;
	private static final int COPPER = 0xFFB26740;
	private static final int EDGE = 0xFFEEAB6A;
	private static final int BRASS = 0xFFBE8036;
	private static final int GOLD = 0xFFFFCE60;
	private static final int BLACK = 0xFF19191D;
	private static final int STEEL = 0xFF5A5653;
	private static final int SILVER = 0xFFB8B4AB;

	/** The pins: a little in from the paper's top edge, a quarter in from each side of it, over the paper's layers. */
	private static final int PIN_X = 35;
	private static final int[] PIN_Y = {46, 118};
	private static final int PIN_LAYER = 5;

	private static final SheetInk FRAME = frame().flattened(WIDTH, HEIGHT);
	private static final SheetInk PINS = pins().flattened(WIDTH, HEIGHT);
	private static final SheetInk CLIP = clip().flattened(WIDTH, HEIGHT);
	private static final SheetInk DIAL = dial().flattened(WIDTH, HEIGHT);
	private static final SheetInk SEAL = seal().flattened(WIDTH, HEIGHT);
	private static final SheetInk MAP = map().flattened(WIDTH, HEIGHT, true);
	private static final SheetInk ANTENNA = antenna().flattened(WIDTH, HEIGHT, true);
	private static final SheetInk AMBER = lamp(0xFFDD9134, 0xFFFFCE60).flattened(WIDTH, HEIGHT);
	private static final SheetInk BRIGHT = lamp(0xFFFFC14D, 0xFFFFF1C0).flattened(WIDTH, HEIGHT);
	private static final SheetInk OFF = lamp(0xFF58352A, 0xFF935138).flattened(WIDTH, HEIGHT);

	private TabletFittings() {
	}

	static void draw(PoseStack pose, SubmitNodeCollector collector, HumanoidArm arm, ItemStack tablet, int light, int lamp, float swing) {
		List<TabletModule> modules = TabletModules.on(tablet);
		SheetInk.Light ambient = (x, z) -> light;
		FRAME.submit(pose, collector, RIM, 1, ambient);
		if (modules.contains(TabletModule.CLIP)) {
			CLIP.submit(pose, collector, RIM, 2, ambient);
		} else {
			// Over the paper and what is written on it.
			PINS.submit(pose, collector, RIM, PIN_LAYER, ambient);
		}
		if (modules.contains(TabletModule.COMPASS)) {
			DIAL.submit(pose, collector, RIM, 2, ambient);
		}
		if (modules.contains(TabletModule.STAMP)) {
			SEAL.submit(pose, collector, RIM, 2, ambient);
		}
		if (modules.contains(TabletModule.MAP)) {
			MAP.submit(pose, collector, RIM, 2, ambient);
		}
		if (modules.contains(TabletModule.LINK)) {
			ANTENNA.submit(pose, collector, RIM, 2, ambient);
		}
		if (modules.contains(TabletModule.LAMP) || modules.contains(TabletModule.GLOW_LAMP)) {
			SheetInk lens = lamp == 0 ? OFF : modules.contains(TabletModule.GLOW_LAMP) ? AMBER : BRIGHT;
			int lit = LightCoordsUtil.withBlock(light, Math.max(lamp, LightCoordsUtil.block(light)));
			lens.submit(pose, collector, RIM, 2, (x, z) -> lit);
		}
		if (modules.contains(TabletModule.BELL)) {
			TabletBell.draw(pose, collector, arm, light, swing);
		}
	}

	private static SheetInk frame() {
		SheetInk ink = new SheetInk(1);
		// Dark inner bevel and a fine glint along the lower lip.
		ink.fill(26, 16, 206, 18, SHADE);
		ink.fill(26, 18, 28, 146, SHADE);
		ink.fill(204, 18, 206, 146, 0xFF825130);
		ink.fill(26, 146, 206, 148, 0xFF825130);
		ink.fill(1, 1, 227, 2, 0xFF865532);
		ink.fill(1, 2, 2, 166, 0xFF795032);
		ink.fill(2, 166, 226, 167, SHADE);
		ink.fill(226, 2, 227, 166, SHADE);
		for (int x : new int[] {0, 215}) {
			for (int y : new int[] {0, 155}) {
				int side = x == 0 ? x : x + 10;
				int edge = y == 0 ? y : y + 10;
				ink.fill(x, edge, x + 13, edge + 3, COPPER);
				ink.fill(side, y, side + 3, y + 13, COPPER);
				ink.fill(side, edge, side + 3, edge + 3, EDGE);
				ink.fill(x + 5, y + 5, x + 9, y + 9, SHADE);
				ink.fill(x + 5, y + 5, x + 8, y + 8, COPPER);
				ink.fill(x + 5, y + 5, x + 7, y + 6, EDGE);
			}
		}
		return ink;
	}

	/** Two shiny pins through the top of the paper: without the big clip they hold the one paper. */
	private static SheetInk pins() {
		SheetInk ink = new SheetInk(1);
		for (int y : PIN_Y) {
			// Small and dark, so they read as tacks in the wood, not as something to press.
			round(ink, PIN_X + 1, y + 1, 4, 0x60281914);
			round(ink, PIN_X, y, 4, 0xFF2E2A27);
			round(ink, PIN_X, y, 3, STEEL);
			round(ink, PIN_X - 1, y - 1, 1, 0xFF8A847C);
		}
		return ink;
	}

	/** A round dot of this radius about the middle of pixel x, y. */
	private static void round(SheetInk ink, int x, int y, int radius, int color) {
		for (int row = -radius; row < radius; row++) {
			int half = (int) Math.round(Math.sqrt(radius * radius - (row + 0.5) * (row + 0.5)));
			ink.fill(x - half, y + row, x + half, y + row + 1, color);
		}
	}

	private static SheetInk clip() {
		SheetInk ink = new SheetInk(1);
		ink.fill(7, 54, 28, 114, SHADE);
		ink.fill(8, 55, 27, 112, STEEL);
		ink.fill(10, 56, 23, 110, SILVER);
		ink.fill(10, 56, 12, 110, 0xFFEAE3D2);
		ink.fill(12, 62, 23, 104, 0xFF928D88);
		ink.fill(13, 63, 20, 104, 0xFFCDC9C1);
		for (int y : new int[] {55, 106}) {
			ink.fill(7, y, 27, y + 6, STEEL);
			ink.fill(8, y, 26, y + 3, SILVER);
			ink.fill(8, y, 25, y + 1, 0xFFF9F2DE);
		}
		return ink;
	}

	private static SheetInk dial() {
		SheetInk ink = new SheetInk(1);
		for (int r = 13; r >= 10; r--) {
			int color = switch (r) {
				case 13 -> SHADE;
				case 12 -> BRASS;
				case 11 -> EDGE;
				default -> BLACK;
			};
			for (int y = -r; y < r; y++) {
				int half = (int) Math.round(Math.sqrt(r * r - (y + 0.5) * (y + 0.5)));
				ink.fill(14 - half, 14 + y, 14 + half, 15 + y, color);
			}
		}
		for (int offset : new int[] {5, 20}) {
			ink.fill(13, offset, 15, offset + 3, GOLD);
			ink.fill(offset, 13, offset + 3, 15, GOLD);
		}
		for (int x : new int[] {8, 19}) {
			for (int y : new int[] {8, 19}) {
				ink.fill(x, y, x + 1, y + 1, SILVER);
			}
		}
		return ink;
	}

	private static SheetInk lamp(int glass, int core) {
		SheetInk ink = new SheetInk(1);
		ink.fill(32, 3, 78, 15, SHADE);
		ink.fill(33, 4, 77, 14, BRASS);
		ink.fill(34, 4, 76, 5, EDGE);
		ink.fill(35, 5, 75, 13, BLACK);
		ink.fill(36, 6, 74, 12, glass);
		ink.fill(37, 7, 73, 11, core);
		for (int x : new int[] {42, 66}) {
			ink.fill(x, 6, x + 2, 12, glass);
		}
		return ink;
	}

	/** The ender seal at the bottom right corner: an obsidian block with an ender pearl set in it, its eye dark. */
	private static SheetInk seal() {
		SheetInk ink = new SheetInk(1);
		ink.fill(203, 143, 226, 166, SHADE);
		ink.fill(204, 144, 225, 165, 0xFF22142E);
		ink.fill(205, 145, 224, 146, 0xFF4A2E63);
		round(ink, 214, 155, 8, 0xFF0E4F45);
		round(ink, 214, 155, 7, 0xFF2A9A86);
		round(ink, 212, 153, 3, 0xFF6FD8C4);
		round(ink, 215, 156, 3, 0xFF0E4F45);
		ink.fill(214, 155, 216, 157, 0xFF041A16);
		return ink;
	}

	/** A map rolled up along the bottom of the frame: cream paper, a patch of land and of sea, a red ribbon, copper caps. */
	private static SheetInk map() {
		SheetInk ink = new SheetInk(1);
		ink.fill(38, 150, 194, 166, SHADE);
		ink.fill(40, 151, 192, 165, 0xFFD9CBA0);
		ink.fill(40, 151, 192, 153, 0xFFEFE3C0);
		ink.fill(40, 162, 192, 165, 0xFFB5A57A);
		ink.fill(52, 154, 70, 161, 0xFF7FA650);
		ink.fill(60, 156, 86, 160, 0xFF6C9443);
		ink.fill(140, 154, 178, 161, 0xFF4A78C2);
		ink.fill(150, 156, 170, 159, 0xFF6C95D6);
		ink.fill(96, 155, 104, 158, 0xFF7A5230);
		ink.fill(124, 156, 130, 159, 0xFF7A5230);
		ink.fill(112, 149, 119, 167, 0xFFB3261E);
		ink.fill(113, 149, 115, 167, 0xFFD9453A);
		ink.fill(34, 150, 40, 166, COPPER);
		ink.fill(192, 150, 198, 166, COPPER);
		return ink;
	}

	/** The bell antenna on the top of the frame: a copper base, an amethyst on it, and the waves it hears. */
	private static SheetInk antenna() {
		SheetInk ink = new SheetInk(1);
		ink.fill(170, 9, 196, 15, SHADE);
		ink.fill(171, 10, 195, 14, COPPER);
		ink.fill(171, 10, 195, 11, EDGE);
		ink.fill(180, 2, 186, 10, 0xFF5B3A86);
		ink.fill(181, 1, 185, 9, 0xFF8A55C2);
		ink.fill(182, 2, 183, 7, 0xFFC9A2EE);
		for (int wave = 0; wave < 3; wave++) {
			int reach = 7 + wave * 5;
			int color = wave == 0 ? 0xFFC9A2EE : wave == 1 ? 0xC08A55C2 : 0x805B3A86;
			ink.fill(183 - reach, 4 - wave, 183 - reach + 2, 9 - wave, color);
			ink.fill(183 + reach - 1, 4 - wave, 183 + reach + 1, 9 - wave, color);
		}
		return ink;
	}

}
