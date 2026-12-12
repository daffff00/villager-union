package com.vvvlg.fairtrade.core;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * What of a villager's type or profession texture goes under the holiday's hat: what sits on top of the head and would
 * stick out from under it, and nothing else. A texture is 64 pixels wide (times {@code scale}); the head is the box at
 * 0, 0 and the villager's own hat the box at 32, 0, both 8 by 10 by 8: the top at 8..16, 0..8 of the box, the four sides
 * in a row at 0..32, 8..18. The hat's brim is at 30..64, 47..64.
 * <p>
 * Every piece painted on a box (pixels touching each other, over the top and the sides) is weighed on its own: one that
 * covers more than half of the box's top is a hat or a hood and goes whole, with what hangs from it (ear flaps, a
 * fringe). So does a piece on the other box that lies on a place gone with it, as the raised band of a head wrap. The
 * brim goes. All else stays: a mask pushed up on the forehead, glasses, a monocle, an eye patch, a band, a collar.
 */
public final class HatTrim {
	private HatTrim() {
	}

	/** The pixels to clear, by {@code y * width + x}; {@code painted} the same way, for a texture {@code 64 * scale} wide. */
	public static boolean[] gone(boolean[] painted, int scale) {
		int width = 64 * scale;
		boolean[] gone = new boolean[painted.length];
		for (int y = 47 * scale; y < 64 * scale; y++) {
			for (int x = 30 * scale; x < width; x++) {
				gone[y * width + x] = painted[y * width + x];
			}
		}

		int[] head = pieces(painted, scale, 0);
		int[] hat = pieces(painted, scale, 32);
		boolean[] headGone = capped(painted, head, scale, 0);
		boolean[] hatGone = capped(painted, hat, scale, 32);
		// A piece on one box lying on a place gone on the other goes too, till nothing more does.
		boolean more = true;
		while (more) {
			more = lying(head, hat, headGone, hatGone, scale) | lying(hat, head, hatGone, headGone, scale);
		}

		for (int y = 0; y < 18 * scale; y++) {
			for (int x = 0; x < 32 * scale; x++) {
				int box = y * 32 * scale + x;
				if (head[box] >= 0 && headGone[head[box]]) {
					gone[y * width + x] = true;
				}

				if (hat[box] >= 0 && hatGone[hat[box]]) {
					gone[y * width + x + 32 * scale] = true;
				}
			}
		}

		return gone;
	}

	/** Whether a pixel of a box (x, y within it) is on its top or its sides: the bottom and the corners are left alone. */
	private static boolean onFace(int x, int y, int scale) {
		return y >= 8 * scale ? y < 18 * scale && x < 32 * scale : x >= 8 * scale && x < 16 * scale;
	}

	/** The pieces of a box: for each of its pixels (y * 32 * scale + x) the piece it is in, or -1. */
	private static int[] pieces(boolean[] painted, int scale, int left) {
		int width = 64 * scale;
		int boxWidth = 32 * scale;
		int height = 18 * scale;
		int[] piece = new int[boxWidth * height];
		Arrays.fill(piece, -1);
		int count = 0;
		ArrayDeque<int[]> open = new ArrayDeque<>();
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < boxWidth; x++) {
				if (piece[y * boxWidth + x] >= 0 || !onFace(x, y, scale) || !painted[y * width + left + x]) {
					continue;
				}

				piece[y * boxWidth + x] = count;
				open.add(new int[] {x, y});
				while (!open.isEmpty()) {
					int[] at = open.poll();
					for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
						int nx = at[0] + step[0];
						int ny = at[1] + step[1];
						if (nx >= 0 && ny >= 0 && nx < boxWidth && ny < height && piece[ny * boxWidth + nx] < 0 && onFace(nx, ny, scale)
							&& painted[ny * width + left + nx]) {
							piece[ny * boxWidth + nx] = count;
							open.add(new int[] {nx, ny});
						}
					}
				}

				count++;
			}
		}

		return piece;
	}

	/** Per piece: whether it covers more than half of the box's top. */
	private static boolean[] capped(boolean[] painted, int[] piece, int scale, int left) {
		int count = 0;
		for (int p : piece) {
			count = Math.max(count, p + 1);
		}

		int[] onTop = new int[count];
		int boxWidth = 32 * scale;
		for (int y = 0; y < 8 * scale; y++) {
			for (int x = 8 * scale; x < 16 * scale; x++) {
				if (piece[y * boxWidth + x] >= 0) {
					onTop[piece[y * boxWidth + x]]++;
				}
			}
		}

		boolean[] gone = new boolean[count];
		for (int i = 0; i < count; i++) {
			gone[i] = onTop[i] * 2 > 64 * scale * scale;
		}

		return gone;
	}

	/** Marks gone each piece of {@code these} that lies on a place gone in {@code those}; whether any was. */
	private static boolean lying(int[] these, int[] those, boolean[] theseGone, boolean[] thoseGone, int scale) {
		boolean any = false;
		for (int i = 0; i < these.length; i++) {
			int mine = these[i];
			int theirs = those[i];
			if (mine >= 0 && !theseGone[mine] && theirs >= 0 && thoseGone[theirs]) {
				theseGone[mine] = true;
				any = true;
			}
		}

		return any;
	}
}
