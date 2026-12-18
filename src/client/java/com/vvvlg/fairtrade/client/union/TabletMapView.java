package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.network.TabletMapPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

/**
 * The village from above for the union tablet's map page ({@link TabletMapPayload}), as last sent: a part of it drawn
 * into the page's pixels as near as the page shows it ({@link View}), a shop's house outlined when the mouse is on it.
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
	 * The map as the page shows it: {@code columns} by {@code rows} pixels at x, y on the page, the block
	 * {@code middleX}, {@code middleZ} from the bell's in their middle, {@code scale} pixels to a block. Each pixel is the
	 * nearest block's color, 0 where nothing is known or off the map; {@link #outline} puts a shop's house in gold over
	 * them, its inside a little lighter.
	 */
	static final class View {
		final int x;
		final int y;
		final int columns;
		final int rows;
		final double middleX;
		final double middleZ;
		final double scale;
		private final TabletMapPayload map;
		/** The map's cell under each pixel, -1 off the map. */
		private final int[] cells;
		private final int[] plain;
		private int[] shown;
		private int outlined;

		View(TabletMapPayload map, int x, int y, int columns, int rows, double middleX, double middleZ, double scale) {
			this.map = map;
			this.x = x;
			this.y = y;
			this.columns = columns;
			this.rows = rows;
			this.middleX = middleX;
			this.middleZ = middleZ;
			this.scale = scale;
			int[] across = new int[columns];
			for (int column = 0; column < columns; column++) {
				across[column] = cell(this.blockX(x + column + 0.5));
			}

			this.cells = new int[columns * rows];
			this.plain = new int[columns * rows];
			int size = map.size();
			for (int row = 0; row < rows; row++) {
				int down = cell(this.blockZ(y + row + 0.5));
				for (int column = 0; column < columns; column++) {
					int cell = down < 0 || across[column] < 0 ? -1 : down * size + across[column];
					this.cells[row * columns + column] = cell;
					this.plain[row * columns + column] = cell < 0 ? 0 : color(map.colors()[cell]);
				}
			}

			this.shown = this.plain;
		}

		/** The map's row or column of a block this far from the bell's, -1 off the map. */
		private int cell(double block) {
			int index = (int) Math.floor(block + 0.5) + this.map.radius();
			return index >= 0 && index < this.map.size() ? index : -1;
		}

		/** The pixels as they are drawn now. */
		int[] shown() {
			return this.shown;
		}

		/** How far from the bell's block, east and south, the block under this point of the page is. */
		double blockX(double pageX) {
			return this.middleX + (pageX - this.x - this.columns / 2.0) / this.scale;
		}

		double blockZ(double pageY) {
			return this.middleZ + (pageY - this.y - this.rows / 2.0) / this.scale;
		}

		boolean contains(double pageX, double pageY) {
			return pageX >= this.x && pageY >= this.y && pageX < this.x + this.columns && pageY < this.y + this.rows;
		}

		/** The shop whose house is under this point of the page: one more than its place's index, 0 none. */
		int shopAt(double pageX, double pageY) {
			return this.shop((int) Math.floor(pageX - this.x), (int) Math.floor(pageY - this.y));
		}

		private int shop(int column, int row) {
			if (column < 0 || row < 0 || column >= this.columns || row >= this.rows) {
				return 0;
			}

			int cell = this.cells[row * this.columns + column];
			return cell < 0 ? 0 : this.map.shops()[cell] & 0xFF;
		}

		/** Outlines this shop's house (one more than its place's index; 0: none). */
		void outline(int shop) {
			if (shop == this.outlined) {
				return;
			}

			this.outlined = shop;
			if (shop == 0) {
				this.shown = this.plain;
				return;
			}

			int[] pixels = this.plain.clone();
			for (int row = 0; row < this.rows; row++) {
				for (int column = 0; column < this.columns; column++) {
					if (this.shop(column, row) != shop) {
						continue;
					}

					boolean edge = this.shop(column, row - 1) != shop || this.shop(column, row + 1) != shop || this.shop(column - 1, row) != shop
						|| this.shop(column + 1, row) != shop;
					int color = pixels[row * this.columns + column];
					pixels[row * this.columns + column] = edge ? OUTLINE : color == 0 ? WASH : over(WASH, color);
				}
			}

			this.shown = pixels;
		}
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
