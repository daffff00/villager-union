package com.vvvlg.fairtrade.holiday;

import com.vvvlg.fairtrade.config.ConfigManager;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;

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
	 * A garland at a workstation, across x or across z (by the block's place, so neighbouring shops don't all face the
	 * same way).
	 *
	 * @param roof  how many blocks over the workstation the roof is (2 is one block of air between), 0 for none: the
	 *              garland goes round the workstation
	 */
	public record Garland(BlockPos over, boolean alongX, int roof) {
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
		return shop != null && shop.tier() >= 1 ? new Garland(anchor, ((anchor.getX() + anchor.getZ()) & 1) == 0, roof(level, anchor)) : null;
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
