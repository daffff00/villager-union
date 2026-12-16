package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.network.TabletMapPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

/**
 * The village from above for the union tablet's map page ({@link TabletMapPayload}), as last sent: drawn into pixels
 * as large as the page has room for, with the houses of the shops outlined.
 */
public final class TabletMapView {
	/** The outline of a shop's house, and a light wash over it. */
	static final int OUTLINE = 0xFFFFC83D;
	static final int WASH = 0x40FFD866;
	private static @Nullable TabletMapPayload latest;

	private TabletMapView() {
	}

	public static void receive(TabletMapPayload payload) {
		if (payload.whole()) {
			latest = payload;
		}
	}

	/** The map of this bell's village, if one came. */
	static @Nullable TabletMapPayload of(BlockPos bell) {
		return latest != null && latest.bell().equals(bell) ? latest : null;
	}

	/**
	 * The map as pixels, {@code side} by {@code side}, row by row, each the nearest block's color (0 where nothing is
	 * known), the edges of the shops' houses in gold over it and their insides a little lighter.
	 */
	static int[] pixels(TabletMapPayload map, int side) {
		int size = map.size();
		int[] pixels = new int[side * side];
		for (int row = 0; row < side; row++) {
			for (int column = 0; column < side; column++) {
				int index = row * size / side * size + column * size / side;
				int color = color(map.colors()[index]);
				int shop = shop(map, side, row, column);
				if (shop != 0) {
					boolean edge = shop(map, side, row - 1, column) != shop || shop(map, side, row + 1, column) != shop
						|| shop(map, side, row, column - 1) != shop || shop(map, side, row, column + 1) != shop;
					color = edge ? OUTLINE : color == 0 ? WASH : over(WASH, color);
				}

				pixels[row * side + column] = color;
			}
		}

		return pixels;
	}

	private static int shop(TabletMapPayload map, int side, int row, int column) {
		if (row < 0 || column < 0 || row >= side || column >= side) {
			return 0;
		}

		int size = map.size();
		return map.shops()[row * size / side * size + column * size / side];
	}

	private static int color(byte packed) {
		int id = packed & 0xFF;
		return id < 4 ? 0 : MapColor.getColorFromPackedId(id) | 0xFF000000;
	}

	private static int over(int top, int under) {
		int alpha = top >>> 24;
		int r = ((top >> 16 & 0xFF) * alpha + (under >> 16 & 0xFF) * (255 - alpha)) / 255;
		int g = ((top >> 8 & 0xFF) * alpha + (under >> 8 & 0xFF) * (255 - alpha)) / 255;
		int b = ((top & 0xFF) * alpha + (under & 0xFF) * (255 - alpha)) / 255;
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** 1.21.1 gives map colors as ABGR (see port.java.replace): its colors are turned round to ARGB here. */
	static int swap(int abgr) {
		return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF;
	}
}
