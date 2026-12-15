package com.vvvlg.fairtrade.holiday;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.ShopSignBlock;
import com.vvvlg.fairtrade.content.ShopSigns;
import com.vvvlg.fairtrade.network.GarlandsPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import org.jspecify.annotations.Nullable;

/**
 * Holiday garlands (config {@code holidays.garlands}): on a holiday one hangs over the workstation of every villager with
 * a shop (a stall or better), under the roof, or round the workstation where there is none. Nothing is placed in the
 * world: the villagers tell where their garlands are, the players near are told ({@link GarlandsPayload}) and the client
 * draws the holiday's garland there, so nothing is left to take away after the holiday.
 */
public final class HolidayGarlands {
	private static final int UPDATE_INTERVAL = 40;
	/** A garland its villager hasn't told of for this many ticks is gone. */
	private static final long FORGET = 200L;
	/** Players within this many blocks are told of a garland. */
	private static final double RADIUS = 64.0;
	/** A roof is looked for this many blocks over the workstation. */
	private static final int ROOF = 5;
	private static final int MOST = 64;

	private static final Map<ResourceKey<Level>, Map<BlockPos, Hung>> HUNG = new HashMap<>();
	private static final Map<UUID, GarlandsPayload> SENT = new HashMap<>();

	private record Hung(Garland garland, long at) {
	}

	private HolidayGarlands() {
	}

	/**
	 * A garland of a shop. With a sign on a wall: along the wall's face from the sign, so many blocks each way. Else at
	 * the workstation, across x or across z (the way its ends are free; by the block's place when both are, so
	 * neighbouring shops don't all face the same way).
	 *
	 * @param over   the workstation, or the wall's block level with the sign (behind it, or the sign itself in the wall)
	 * @param roof   how many blocks over the workstation the roof is (2 is one block of air between), 0 for none: the
	 *               garland goes round the workstation
	 * @param face   the way the wall's face looks; UP when it isn't along a wall
	 * @param left   blocks of wall it runs along to the left of the sign, looking at the wall
	 * @param right  and to the right
	 */
	public record Garland(BlockPos over, boolean alongX, int roof, Direction face, int left, int right) {
		/** At a workstation. */
		public Garland(BlockPos over, boolean alongX, int roof) {
			this(over, alongX, roof, Direction.UP, 0, 0);
		}

		public boolean alongWall() {
			return this.face.getAxis().isHorizontal();
		}
	}

	public static boolean enabled() {
		return Holidays.enabled() && ConfigManager.get().holidays.garlands;
	}

	/** The item the holiday's garlands look like, "" for none. */
	private static String item() {
		Holiday holiday = enabled() ? Holidays.active() : null;
		return holiday != null ? holiday.garland() : "";
	}

	/** The garland over this villager's shop on a holiday; null without a holiday, a job site here or a shop. */
	public static @Nullable Garland at(Villager villager, ServerLevel level) {
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (villager.isBaby() || item().isEmpty() || site.isEmpty() || !site.get().dimension().equals(level.dimension())) {
			return null;
		}

		BlockPos anchor = site.get().pos();
		ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, anchor, villager.getVillagerData().profession(), false);
		if (shop == null || shop.tier() < 1) {
			return null;
		}

		Garland wall = alongWall(level, anchor);
		if (wall != null) {
			return wall;
		}

		boolean alongX = ((anchor.getX() + anchor.getZ()) & 1) == 0;
		int roof = roof(level, anchor);
		if (roof > 0 && !endsFree(level, anchor.above(roof - 1), alongX)) {
			// Its ends would be in a wall: the other way, or round the workstation.
			alongX = !alongX;
			roof = endsFree(level, anchor.above(roof - 1), alongX) ? roof : 0;
		}

		return new Garland(anchor, alongX, roof);
	}

	/** The garland from the shop's sign along its wall; null without a sign on a wall for it. */
	private static @Nullable Garland alongWall(ServerLevel level, BlockPos anchor) {
		int reach = ConfigManager.get().holidays.garlandReach;
		Block block = FairTradeContent.shopSign();
		BlockPos sign = block == null || reach == 0 ? null : sign(level, anchor, block);
		if (sign == null) {
			return null;
		}

		Direction face = level.getBlockState(sign).getValue(ShopSignBlock.FACING);
		BlockPos behind = sign.relative(face.getOpposite());
		BlockPos base;
		if (wall(level, behind, face)) {
			base = behind;
		} else if (wall(level, sign.relative(face.getClockWise()), face) || wall(level, sign.relative(face.getCounterClockWise()), face)) {
			// Set in the wall itself, over a door.
			base = sign;
		} else {
			return null;
		}

		int left = run(level, base, face, face.getClockWise(), reach);
		int right = run(level, base, face, face.getCounterClockWise(), reach);
		return left + right == 0 ? null : new Garland(base, face.getAxis() == Direction.Axis.Z, 0, face, left, right);
	}

	/** The nearest shop sign round the workstation that belongs to it. */
	private static @Nullable BlockPos sign(ServerLevel level, BlockPos anchor, Block block) {
		int radius = ConfigManager.get().shops.signRadius;
		BlockPos nearest = null;
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-radius, -radius, -radius), anchor.offset(radius, radius, radius))) {
			if (level.getBlockState(pos).is(block) && (nearest == null || pos.distSqr(anchor) < nearest.distSqr(anchor))
				&& ShopSigns.linkedWorkstation(level, pos).filter(anchor::equals).isPresent()) {
				nearest = pos.immutable();
			}
		}

		return nearest;
	}

	/** How many blocks of wall go on that way from the sign's, with room in front of each, up to reach. */
	private static int run(ServerLevel level, BlockPos base, Direction face, Direction way, int reach) {
		int blocks = 0;
		while (blocks < reach) {
			BlockPos next = base.relative(way, blocks + 1);
			if (!wall(level, next, face) || !free(level, next.relative(face))) {
				break;
			}

			blocks++;
		}

		return blocks;
	}

	/** A whole face of a block this way: a wall, not a window, a door or a fence. */
	private static boolean wall(ServerLevel level, BlockPos pos, Direction face) {
		return level.getBlockState(pos).isFaceSturdy(level, pos, face);
	}

	private static boolean free(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Whether a garland right over the workstation, two blocks long, has room at both ends at this height. */
	private static boolean endsFree(ServerLevel level, BlockPos at, boolean alongX) {
		Direction way = alongX ? Direction.EAST : Direction.SOUTH;
		return free(level, at.relative(way)) && free(level, at.relative(way.getOpposite()));
	}

	private static int roof(ServerLevel level, BlockPos anchor) {
		for (int up = 1; up <= ROOF; up++) {
			BlockPos pos = anchor.above(up);
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
				// Right over the workstation there is no room to hang it.
				return up > 1 ? up : 0;
			}
		}

		return 0;
	}

	/** Every tick of a villager: every other second tells of the garland at its shop. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		Garland garland = at(villager, level);
		if (garland != null) {
			HUNG.computeIfAbsent(level.dimension(), key -> new HashMap<>()).put(garland.over(), new Hung(garland, level.getServer().getTickCount()));
		}
	}

	/** Every other second: garlands no villager tells of any more go, and players whose garlands changed are told. */
	public static void serverTick(MinecraftServer server) {
		if (server.getTickCount() % UPDATE_INTERVAL != 0) {
			return;
		}

		String item = item();
		if (item.isEmpty()) {
			HUNG.clear();
		} else {
			HUNG.values().forEach(hung -> hung.values().removeIf(one -> server.getTickCount() - one.at() > FORGET));
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			GarlandsPayload near = near(player, item);
			GarlandsPayload sent = SENT.get(player.getUUID());
			if (near.equals(sent) || sent == null && near.garlands().isEmpty() || !Platform.INSTANCE.canSend(player, GarlandsPayload.TYPE)) {
				continue;
			}

			SENT.put(player.getUUID(), near);
			Platform.INSTANCE.send(player, near);
		}
	}

	private static GarlandsPayload near(ServerPlayer player, String item) {
		List<Garland> garlands = new ArrayList<>();
		for (Hung hung : HUNG.getOrDefault(player.level().dimension(), Map.of()).values()) {
			if (hung.garland().over().closerToCenterThan(player.position(), RADIUS)) {
				garlands.add(hung.garland());
			}
		}

		// In one order, so the same garlands are the same payload.
		garlands.sort((a, b) -> a.over().compareTo(b.over()));
		return new GarlandsPayload(item, player.level().dimension().identifier(), List.copyOf(garlands.subList(0, Math.min(MOST, garlands.size()))));
	}

	public static void playerLeft(UUID player) {
		SENT.remove(player);
	}

	public static void clear() {
		HUNG.clear();
		SENT.clear();
	}
}
