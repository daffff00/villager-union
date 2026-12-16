package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.network.TabletMapPayload;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * The map page of the union tablet: the village from above as a vanilla map draws it (the top block's map color, a
 * little lighter where the ground rises northwards, darker where it falls, water darker the deeper it is), and the
 * houses of its shops, found from the workstation: the columns under a roof around it.
 */
public final class TabletMap {
	/** Blocks of the village round its farthest shop. */
	private static final int MARGIN = 10;
	private static final int LEAST_RADIUS = 32;
	/** A shop's house: columns under a roof at most this far from its workstation, and at most this many. */
	private static final int HOUSE_REACH = 12;
	private static final int HOUSE_MOST = 360;
	/** A roof: something solid two to twelve blocks over the workstation's floor. */
	private static final int ROOF_LOW = 2;
	private static final int ROOF_HIGH = 12;

	private TabletMap() {
	}

	/** The map round this bell with the houses of these workstations, in the order of the tablet's places. */
	public static TabletMapPayload of(ServerLevel level, BlockPos bell, List<BlockPos> sites) {
		int far = 0;
		for (BlockPos site : sites) {
			far = Math.max(far, Math.max(Math.abs(site.getX() - bell.getX()), Math.abs(site.getZ() - bell.getZ())));
		}

		int radius = Math.clamp(far + MARGIN, LEAST_RADIUS, TabletMapPayload.MOST_RADIUS);
		int size = 2 * radius + 1;
		byte[] colors = new byte[size * size];
		// The heights of the row before, for the shading: a row more to the north first.
		int[] north = new int[size];
		for (int column = 0; column < size; column++) {
			north[column] = top(level, bell.getX() - radius + column, bell.getZ() - radius - 1);
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int row = 0; row < size; row++) {
			int z = bell.getZ() - radius + row;
			for (int column = 0; column < size; column++) {
				int x = bell.getX() - radius + column;
				int y = top(level, x, z);
				if (y == Integer.MIN_VALUE) {
					north[column] = y;
					continue;
				}

				pos.set(x, y, z);
				BlockState state = level.getBlockState(pos);
				MapColor color = state.getMapColor(level, pos);
				MapColor.Brightness brightness;
				if (!state.getFluidState().isEmpty()) {
					int depth = 0;
					while (depth < 10 && !level.getBlockState(pos.move(0, -1, 0)).getFluidState().isEmpty()) {
						depth++;
					}

					brightness = depth < 2 ? MapColor.Brightness.HIGH : depth < 5 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW;
				} else {
					int before = north[column] == Integer.MIN_VALUE ? y : north[column];
					brightness = y > before ? MapColor.Brightness.HIGH : y < before ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
				}

				colors[row * size + column] = color == MapColor.NONE ? 0 : color.getPackedId(brightness);
				north[column] = y;
			}
		}

		byte[] shops = new byte[size * size];
		for (int i = 0; i < sites.size() && i < Byte.MAX_VALUE; i++) {
			house(level, bell, radius, sites.get(i), (byte) (i + 1), shops);
		}

		return new TabletMapPayload(bell.immutable(), radius, colors, shops);
	}

	/** The y of the column's top block with a map color, not glass or air; MIN_VALUE where its chunk isn't loaded. */
	private static int top(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		if (!level.isLoaded(pos)) {
			return Integer.MIN_VALUE;
		}

		int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		// Through glass and the like, not down to the bottom of the world.
		int bottom = y - 64;
		pos.setY(y);
		while (y > bottom && level.getBlockState(pos).getMapColor(level, pos) == MapColor.NONE) {
			pos.setY(--y);
		}

		return y;
	}

	/** Marks the columns of the house round a workstation: those under a roof joined to it; a little square where it has none. */
	private static void house(ServerLevel level, BlockPos bell, int radius, BlockPos site, byte mark, byte[] shops) {
		int size = 2 * radius + 1;
		if (!roofed(level, site, site.getX(), site.getZ())) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					put(shops, size, site.getX() + dx - bell.getX() + radius, site.getZ() + dz - bell.getZ() + radius, mark);
				}
			}

			return;
		}

		Deque<long[]> open = new ArrayDeque<>();
		boolean[] seen = new boolean[(2 * HOUSE_REACH + 1) * (2 * HOUSE_REACH + 1)];
		open.add(new long[] {site.getX(), site.getZ()});
		int marked = 0;
		while (!open.isEmpty() && marked < HOUSE_MOST) {
			long[] at = open.poll();
			int x = (int) at[0];
			int z = (int) at[1];
			int dx = x - site.getX();
			int dz = z - site.getZ();
			if (Math.abs(dx) > HOUSE_REACH || Math.abs(dz) > HOUSE_REACH) {
				continue;
			}

			int index = (dz + HOUSE_REACH) * (2 * HOUSE_REACH + 1) + dx + HOUSE_REACH;
			if (seen[index] || !roofed(level, site, x, z)) {
				continue;
			}

			seen[index] = true;
			marked++;
			put(shops, size, x - bell.getX() + radius, z - bell.getZ() + radius, mark);
			open.add(new long[] {x + 1, z});
			open.add(new long[] {x - 1, z});
			open.add(new long[] {x, z + 1});
			open.add(new long[] {x, z - 1});
		}
	}

	private static boolean roofed(ServerLevel level, BlockPos site, int x, int z) {
		if (!level.isLoaded(new BlockPos(x, site.getY(), z))) {
			return false;
		}

		int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		return roof >= site.getY() + ROOF_LOW && roof <= site.getY() + ROOF_HIGH;
	}

	private static void put(byte[] shops, int size, int column, int row, byte mark) {
		if (column >= 0 && column < size && row >= 0 && row < size && shops[row * size + column] == 0) {
			shops[row * size + column] = mark;
		}
	}
}
