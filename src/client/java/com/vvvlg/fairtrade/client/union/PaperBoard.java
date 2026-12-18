package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.union.ChalkMath;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet from near: the board of martyr_1's model with its iron clip and the sheets under it, in that model's
 * colours. The top sheet is the page; a page turned folds up from its bottom edge and goes over the clip ({@link #fold}).
 */
final class PaperBoard {
	/** The board round the sheet. */
	static final int FRAME = 6;
	/** What is drawn on the paper with: pencil, and red and green ink (0xRRGGBB); the alpha comes from the hand. */
	static final int PENCIL = 0x34343A;
	static final int RED = 0xB90A0A;
	static final int GREEN = 0x147407;

	static final int PAPER = 0xFFFFF1D4;
	static final int PAPER_DARK = 0xFFF2E1BE;
	private static final int PAPER_EDGE = 0xFFD3BF98;
	static final int PAPER_BACK = 0xFFEAD7B0;
	private static final int WOOD = 0xFF4B351C;
	private static final int WOOD_LIGHT = 0xFF795831;
	private static final int WOOD_DARK = 0xFF3B2A15;
	private static final int WOOD_GRAIN = 0xFF443019;
	private static final int IRON = 0xFF929292;
	private static final int IRON_LIGHT = 0xFFA1A1A1;
	private static final int IRON_DARK = 0xFF7C7B7B;
	private static final int IRON_EDGE = 0xFF5A5959;
	private static final int SHADOW = 0x66000000;
	private static final int CLIP_W = 64;
	private static final long SEED = 0x51A7E0F9A9E2L;

	private int @Nullable [] size;
	private List<int[]> grain = List.of();
	private List<int[]> fibres = List.of();

	/** Draws the board with its top sheet at x, y, w by h. */
	void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		graphics.fill(x - FRAME + 3, y - FRAME + 3, x + w + FRAME + 3, y + h + FRAME + 3, SHADOW);
		graphics.fill(x - FRAME, y - FRAME, x + w + FRAME, y + h + FRAME, WOOD_DARK);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + w + FRAME - 1, y + h + FRAME - 1, WOOD);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + w + FRAME - 1, y - FRAME + 2, WOOD_LIGHT);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x - FRAME + 2, y + h + FRAME - 1, WOOD_LIGHT);
		this.texture(w, h);
		for (int[] streak : this.grain) {
			graphics.fill(x + streak[0], y + streak[1], x + streak[0] + streak[2], y + streak[1] + streak[3], WOOD_GRAIN);
		}

		// The sheets under the top one show a little at the right and the bottom.
		graphics.fill(x + 2, y + 2, x + w + 3, y + h + 3, WOOD_DARK);
		graphics.fill(x + 2, y + 2, x + w + 2, y + h + 2, PAPER_EDGE);
		graphics.fill(x + 1, y + 1, x + w + 1, y + h + 1, PAPER_DARK);
		graphics.fill(x, y, x + w, y + h, PAPER_EDGE);
		this.sheet(graphics, x, y, w, h - 1);
		this.clip(graphics, x, y, w);
	}

	/** The top sheet's paper, as far down as height. */
	private void sheet(GuiGraphicsExtractor graphics, int x, int y, int w, int height) {
		graphics.fill(x, y, x + w - 1, y + height, PAPER);
		for (int[] fibre : this.fibres) {
			if (fibre[1] < height) {
				graphics.fill(x + fibre[0], y + fibre[1], x + fibre[0] + fibre[2], y + fibre[1] + 1, PAPER_DARK);
			}
		}
	}

	/** The iron clip, in the middle of the top edge, over the sheets. */
	private void clip(GuiGraphicsExtractor graphics, int x, int y, int w) {
		int left = x + (w - CLIP_W) / 2;
		int right = left + CLIP_W;
		graphics.fill(left + 2, y + 5, right + 1, y + 6, 0x30000000);
		// The plate that holds the sheets, and the lever over the board's edge.
		graphics.fill(left, y - 4, right, y + 5, IRON_EDGE);
		graphics.fill(left + 1, y - 3, right - 1, y + 4, IRON);
		graphics.fill(left + 1, y - 3, right - 1, y - 2, IRON_LIGHT);
		graphics.fill(left + 1, y + 3, right - 1, y + 4, IRON_DARK);
		graphics.fill(left + 10, y - FRAME - 1, right - 10, y + 1, IRON_EDGE);
		graphics.fill(left + 11, y - FRAME, right - 11, y, IRON_LIGHT);
		graphics.fill(left + 15, y - FRAME + 2, right - 15, y - 2, IRON_DARK);
	}

	/** How much of the page is still flat when it has folded up this far (0 to 1), in pixels from the top. */
	static int foldAt(int h, double progress) {
		return (int) Math.round(h * (1.0 - Math.clamp(progress, 0.0, 1.0)));
	}

	/** How far up from the fold the page's back reaches: the part folded over, never past the clip. */
	static int foldedBack(int h, int fold) {
		return Math.min(h - fold, fold);
	}

	/**
	 * The page before, turned over: flat above the fold (drawn by marks, cut off there), its back folded up over it, the
	 * next page's shadow under it.
	 */
	void fold(GuiGraphicsExtractor graphics, int x, int y, int w, int h, double progress, Runnable marks) {
		int fold = foldAt(h, progress);
		int back = foldedBack(h, fold);
		int flat = fold - back;
		for (int i = 0; i < 6 && fold + i < h; i++) {
			graphics.fill(x, y + fold + i, x + w - 1, y + fold + i + 1, 0x38 - i * 9 << 24);
		}

		if (flat > 0) {
			this.sheet(graphics, x, y, w, flat);
			graphics.enableScissor(x, y, x + w, y + flat);
			marks.run();
			graphics.disableScissor();
		}

		if (back > 0) {
			graphics.fill(x, y + flat, x + w - 1, y + fold, PAPER_BACK);
			graphics.fill(x, y + flat, x + w - 1, y + flat + 1, PAPER_EDGE);
			// Darker to the fold, as a page bends.
			int bend = Math.min(5, back);
			for (int i = 0; i < bend; i++) {
				graphics.fill(x, y + fold - 1 - i, x + w - 1, y + fold - i, 0x28 - i * 7 << 24);
			}
		}

		this.clip(graphics, x, y, w);
	}

	/** The board's grain and the paper's fibres for this size: the same every time. */
	private void texture(int width, int height) {
		if (this.size != null && this.size[0] == width && this.size[1] == height) {
			return;
		}

		this.size = new int[] {width, height};
		List<int[]> streaks = new ArrayList<>();
		for (int i = 0; i < 28; i++) {
			double along = share(i * 3L);
			int length = 8 + (int) Math.round(share(i * 3L + 1) * 28.0);
			int across = (int) Math.round(share(i * 3L + 2) * 2.0);
			int right = -FRAME + 2 + (int) (along * (width + 2 * FRAME - 4 - length));
			int down = (int) (along * (height - length));
			streaks.add(switch (i % 4) {
				case 0 -> new int[] {right, -FRAME + 2 + across, length, 1};
				case 1 -> new int[] {right, height + 3 + across / 2, length, 1};
				case 2 -> new int[] {-FRAME + 2 + across, down, 1, length};
				default -> new int[] {width + 3 + across / 2, down, 1, length};
			});
		}

		this.grain = List.copyOf(streaks);
		this.fibres = fibres(width, height);
	}

	/** The fibres in a sheet of this size: {x, y, length} each, the same every time. */
	static List<int[]> fibres(int width, int height) {
		List<int[]> threads = new ArrayList<>();
		for (int i = 0; i < width * height / 500; i++) {
			int length = 1 + (int) (share(1000L + i * 3L) * 4.0);
			threads.add(new int[] {(int) (share(1001L + i * 3L) * (width - length - 2)), (int) (share(1002L + i * 3L) * (height - 2)), length});
		}

		return List.copyOf(threads);
	}

	private static double share(long index) {
		return Math.clamp((ChalkMath.noise(SEED, index) + 1.0) / 2.0, 0.0, 0.999);
	}
}
