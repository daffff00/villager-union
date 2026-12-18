package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.network.TabletMapPayload;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
	/** A house's column has a wall on this many of its four sides; a house of fewer columns than this is a square instead. */
	private static final int HOUSE_WALLS = 3;
	private static final int HOUSE_LEAST = 4;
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

		return new TabletMapPayload(bell.immutable(), radius, colors, houses(level, bell, radius, sites));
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

	/**
	 * Each shop's house, one more than its place's index on its columns: the room round its workstation, under the roof and
	 * within the walls. All the houses grow at once, a step at a time from each workstation, so a room two shops share is
	 * split between them by the distance, and none runs through a wall or a door into the next, nor out of an open front
	 * along the eaves (see {@link #inside}). A workstation under no roof, or in no room, gets a little square round it.
	 */
	private static byte[] houses(ServerLevel level, BlockPos bell, int radius, List<BlockPos> sites) {
		int size = 2 * radius + 1;
		byte[] shops = new byte[size * size];
		int count = Math.min(sites.size(), Byte.MAX_VALUE);
		Deque<int[]> open = new ArrayDeque<>();
		for (int i = 0; i < count; i++) {
			BlockPos site = sites.get(i);
			if (roofed(level, site, site.getX(), site.getZ())) {
				open.add(new int[] {site.getX(), site.getZ(), i});
			}
		}

		Map<Long, Boolean> free = new HashMap<>();
		int[] marked = new int[count];
		while (!open.isEmpty()) {
			int[] at = open.poll();
			int x = at[0];
			int z = at[1];
			int i = at[2];
			BlockPos site = sites.get(i);
			int column = x - bell.getX() + radius;
			int row = z - bell.getZ() + radius;
			if (marked[i] >= HOUSE_MOST || Math.abs(x - site.getX()) > HOUSE_REACH || Math.abs(z - site.getZ()) > HOUSE_REACH
				|| column < 0 || column >= size || row < 0 || row >= size || shops[row * size + column] != 0) {
				continue;
			}

			if ((x != site.getX() || z != site.getZ()) && !inside(level, site, x, z, free)) {
				continue;
			}

			shops[row * size + column] = (byte) (i + 1);
			marked[i]++;
			open.add(new int[] {x + 1, z, i});
			open.add(new int[] {x - 1, z, i});
			open.add(new int[] {x, z + 1, i});
			open.add(new int[] {x, z - 1, i});
		}

		for (int i = 0; i < count; i++) {
			if (marked[i] >= HOUSE_LEAST) {
				continue;
			}

			BlockPos site = sites.get(i);
			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					int column = site.getX() + dx - bell.getX() + radius;
					int row = site.getZ() + dz - bell.getZ() + radius;
					if (column >= 0 && column < size && row >= 0 && row < size && shops[row * size + column] == 0) {
						shops[row * size + column] = (byte) (i + 1);
					}
				}
			}
		}

		return shops;
	}

	/**
	 * A column inside the workstation's house: under its roof, free at head height (not a wall, a door or a window), and
	 * with something solid at that height on at least three of its four sides within reach. So a stall open to the street
	 * is a house, but not the eaves in front of it or the way between two stalls under one long roof.
	 */
	private static boolean inside(ServerLevel level, BlockPos site, int x, int z, Map<Long, Boolean> free) {
		int head = site.getY() + 1;
		if (!roofed(level, site, x, z) || !free(level, x, head, z, free)) {
			return false;
		}

		int walls = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (int step = 1; step <= HOUSE_REACH; step++) {
				int alongX = x + side.getStepX() * step;
				int alongZ = z + side.getStepZ() * step;
				if (!level.isLoaded(new BlockPos(alongX, head, alongZ))) {
					break;
				}

				if (!free(level, alongX, head, alongZ, free)) {
					walls++;
					break;
				}
			}
		}

		return walls >= HOUSE_WALLS;
	}

	/** Whether nothing stands in the way at this block (remembered: the walls are looked for again and again). */
	private static boolean free(ServerLevel level, int x, int y, int z, Map<Long, Boolean> free) {
		return free.computeIfAbsent(BlockPos.asLong(x, y, z), key -> {
			BlockPos pos = BlockPos.of(key);
			return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
		});
	}

	private static boolean roofed(ServerLevel level, BlockPos site, int x, int z) {
		if (!level.isLoaded(new BlockPos(x, site.getY(), z))) {
			return false;
		}

		int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		return roof >= site.getY() + ROOF_LOW && roof <= site.getY() + ROOF_HIGH;
	}
}
