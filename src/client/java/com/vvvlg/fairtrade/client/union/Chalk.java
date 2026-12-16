package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.union.ChalkMath;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Drawing by hand: chalk on the elder's slate, pencil and ink on the union tablet's paper. Strokes pixel by pixel (moved a little like a hand's, see {@link ChalkMath}),
 * dashed lines, words letter by letter, little pictures dot by dot and hatched bars, each as far as its progress (0
 * to 1) has got. A stroke's pixels are worked out once, when the page is laid out; every mark has its own seed, so
 * it looks the same every frame.
 */
final class Chalk {
	/** White chalk and red chalk (0xRRGGBB); the alpha comes from the chalk. */
	static final int WHITE = 0xEEEEE4;
	static final int RED = 0xE2685A;
	/** Green chalk: things got better. */
	static final int GREEN = 0x8CD47E;
	/** How far a stroke may wander off the straight. */
	private static final double HAND = 1.2;
	/** Letters: this alpha, give or take a little. */
	private static final int TEXT_ALPHA = 0xD8;
	private static final int TEXT_UNEVEN = 0x24;
	/** The line of a word drifts over about this many letters. */
	private static final double TEXT_DRIFT = 5.0;
	/** Pictures are small: no gaps in them, only the chalk's unevenness from here up. */
	private static final int PICTURE_ALPHA = 0xA0;
	/** Pencil: at least this much. */
	private static final int PENCIL_ALPHA = 0xA8;

	private final PaperCanvas canvas;
	private final Font font;
	/** Pencil leaves no gaps and presses more evenly than chalk. */
	private final boolean pencil;

	Chalk(GuiGraphicsExtractor graphics, Font font) {
		this(PaperCanvas.of(graphics), font, false);
	}

	private Chalk(PaperCanvas canvas, Font font, boolean pencil) {
		this.canvas = canvas;
		this.font = font;
		this.pencil = pencil;
	}

	/** For paper: pencil and ink instead of chalk. */
	static Chalk pencil(PaperCanvas canvas, Font font) {
		return new Chalk(canvas, font, true);
	}

	private int alpha(long seed, int index) {
		int alpha = ChalkMath.alpha(seed, index);
		return this.pencil ? PENCIL_ALPHA + alpha * (0xFF - PENCIL_ALPHA) / 0xFF : alpha;
	}

	/** A hand drawn stroke's pixels, in drawing order. */
	static List<int[]> stroke(long seed, int x0, int y0, int x1, int y1) {
		return ChalkMath.stroke(seed, x0, y0, x1, y1, HAND);
	}

	/** A straighter stroke, for dashes: a dashed line that wanders looks torn. */
	static List<int[]> steady(long seed, int x0, int y0, int x1, int y1) {
		return ChalkMath.stroke(seed, x0, y0, x1, y1, HAND * 0.5);
	}

	/** A bar hatched with short slanted strokes, filled to a share of its width: the pixels, left to right. */
	static List<int[]> hatch(long seed, int x, int y, int width, int height, double filled) {
		int length = (int) Math.round(Math.clamp(filled, 0.0, 1.0) * width);
		List<int[]> pixels = new ArrayList<>();
		for (int sx = x; sx < x + length; sx += 2) {
			pixels.addAll(ChalkMath.stroke(seed + sx, sx, y + height - 1, sx + Math.min(height - 1, 2), y, HAND * 0.5));
		}

		return pixels;
	}

	/**
	 * A picture of side by side pixels in their own colors (ARGB, 0: none), {@code cell} screen pixels each, row after
	 * row as far as progress: the map. A run of one color is one fill.
	 */
	void image(int[] argb, int side, int x, int y, int cell, double progress) {
		int rows = ChalkMath.shown(side, progress);
		for (int row = 0; row < rows; row++) {
			int column = 0;
			while (column < side) {
				int color = argb[row * side + column];
				int end = column + 1;
				while (end < side && argb[row * side + end] == color) {
					end++;
				}

				if (color >>> 24 != 0) {
					this.canvas.fill(x + column * cell, y + row * cell, x + end * cell, y + (row + 1) * cell, color);
				}

				column = end;
			}
		}
	}

	/** Pixels, as far as progress; dashed: dashes of three pixels with gaps as long. */
	void pixels(List<int[]> pixels, int rgb, long seed, double progress, boolean dashed) {
		int shown = ChalkMath.shown(pixels.size(), progress);
		for (int i = 0; i < shown; i++) {
			if (dashed && !ChalkMath.dash(i, 3)) {
				continue;
			}

			int alpha = this.alpha(seed, i);
			if (alpha > 0) {
				int[] p = pixels.get(i);
				this.canvas.fill(p[0], p[1], p[0] + 1, p[1] + 1, ChalkMath.argb(rgb, alpha));
			}
		}
	}

	/** How many letters a text has: what a word's drawing takes as long as. */
	static int letters(String text) {
		return text.codePointCount(0, text.length());
	}

	/**
	 * A word, letter by letter, like handwriting: the line drifts a pixel up or down now and then, a few letters at a
	 * time, and each letter is a little lighter or darker.
	 */
	void text(String text, int x, int y, int rgb, long seed, double progress) {
		int shown = ChalkMath.shown(letters(text), progress);
		int at = x;
		int index = 0;
		for (int i = 0; i < text.length() && index < shown; index++) {
			int codePoint = text.codePointAt(i);
			i += Character.charCount(codePoint);
			Component letter = Component.literal(Character.toString(codePoint));
			int dy = (int) Math.round(ChalkMath.wobble(seed, index, TEXT_DRIFT) * 0.7);
			int alpha = TEXT_ALPHA + (int) Math.round(ChalkMath.noise(seed ^ 0x2545F491L, index) * TEXT_UNEVEN);
			this.canvas.letter(this.font, letter, at, y + dy, ChalkMath.argb(rgb, alpha));
			at += this.font.width(letter);
		}
	}

	/** How many dots of chalk a picture has. */
	static int dots(String[] rows) {
		int count = 0;
		for (String row : rows) {
			count += (int) row.chars().filter(c -> c == '#').count();
		}

		return count;
	}

	/** A little picture: '#' is chalk, anything else the board; dot by dot, row by row. */
	void picture(String[] rows, int x, int y, int rgb, long seed, double progress) {
		int shown = ChalkMath.shown(dots(rows), progress);
		int index = 0;
		for (int row = 0; row < rows.length && index < shown; row++) {
			for (int column = 0; column < rows[row].length() && index < shown; column++) {
				if (rows[row].charAt(column) == '#') {
					int alpha = Math.max(PICTURE_ALPHA, this.alpha(seed, index));
					this.canvas.fill(x + column, y + row, x + column + 1, y + row + 1, ChalkMath.argb(rgb, alpha));
					index++;
				}
			}
		}
	}
}
