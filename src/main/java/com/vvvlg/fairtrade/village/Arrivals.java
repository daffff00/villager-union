package com.vvvlg.fairtrade.village;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.Visits;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.VillageTitlePayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/**
 * A player who comes near a village's bell (villages.title_radius) reads what the village is and its name: at the top of the screen with
 * the mod on the client ({@link VillageTitlePayload}), else over the hotbar. Once a visit (see {@link Visits}): again only
 * after going twice as far away, or after villages.title_minutes out of the village. Nothing is saved: on joining the
 * world in a village its name shows.
 */
public final class Arrivals {
	private static final int CHECK_TICKS = 20;
	/** A visit is over this many times the radius away from the bell. */
	private static final int AWAY = 2;
	/** A village just found is counted for its rank in a moment: its title waits for that, but not for ever. */
	private static final long PATIENCE = 400L;
	/** By the player. */
	private static final Map<UUID, Traveller> TRAVELLERS = new HashMap<>();

	/** A player on the way: the world they are in, the villages they visit there, and since when they wait for the rank of one. */
	private record Traveller(ResourceKey<Level> world, Visits visits, Map<Long, Long> waiting) {
	}

	private Arrivals() {
	}

	public static boolean enabled() {
		FairTradeConfig.Villages config = ConfigManager.get().villages;
		return Villages.enabled() && config.announce && config.titleRadius > 0;
	}

	/** Once a second: who has come to a village. */
	public static void serverTick(MinecraftServer server) {
		if (server.getTickCount() % CHECK_TICKS != 0 || !enabled()) {
			return;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isSpectator()) {
				BlockPos bell = look(player, server.getTickCount());
				if (bell != null) {
					greet(player, player.level(), bell);
				}
			}
		}
	}

	/** The bell of the village the player has just come to, or null. */
	private static @Nullable BlockPos look(ServerPlayer player, long now) {
		FairTradeConfig.Villages config = ConfigManager.get().villages;
		ServerLevel level = player.level();
		Traveller traveller = TRAVELLERS.get(player.getUUID());
		if (traveller == null || !traveller.world().equals(level.dimension())) {
			traveller = new Traveller(level.dimension(), new Visits(), new HashMap<>());
			TRAVELLERS.put(player.getUUID(), traveller);
		}

		BlockPos at = player.blockPosition();
		traveller.visits().leave(now, config.titleMinutes * 60L * 20L, bell -> !BlockPos.of(bell).closerThan(at, (double) config.titleRadius * AWAY));
		BlockPos bell = Markets.nearestBell(level, at, config.titleRadius);
		// A bell nobody lives by has no name yet: the title waits for its villagers.
		if (bell == null || Villages.name(level, bell) == null) {
			return null;
		}

		if (!Ranks.known(level, bell) && now - traveller.waiting().computeIfAbsent(bell.asLong(), key -> now) < PATIENCE) {
			return null;
		}

		traveller.waiting().remove(bell.asLong());
		return traveller.visits().arrive(bell.asLong(), now) ? bell : null;
	}

	/** Shows the player the rank and the name of the village at this bell. */
	public static void greet(ServerPlayer player, ServerLevel level, BlockPos bell) {
		Component name = Villages.name(level, bell);
		if (name == null) {
			return;
		}

		if (Platform.INSTANCE.canSend(player, VillageTitlePayload.TYPE)) {
			Component rank = Ranks.name(level, bell);
			Platform.INSTANCE.send(player, new VillageTitlePayload(rank != null ? rank : Component.empty(), name));
		} else {
			player.sendOverlayMessage(Ranks.titled(level, bell, name).copy().withStyle(ChatFormatting.GOLD));
		}
	}

	/** For tests: whether the player is on a visit to the village of this bell. */
	public static boolean visiting(ServerPlayer player, BlockPos bell) {
		Traveller traveller = TRAVELLERS.get(player.getUUID());
		return traveller != null && traveller.visits().visiting(bell.asLong());
	}

	public static void left(UUID player) {
		TRAVELLERS.remove(player);
	}

	/** Nothing of a world is left behind in the next one. */
	public static void clear() {
		TRAVELLERS.clear();
	}
}
