package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.network.BusyPayload;
import com.vvvlg.fairtrade.network.PlayerBusyPayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What each player is busy with, for the others to see: the union tablet held up before the eyes, the ledger open in the
 * hands, a fir being dressed. A player's client says it ({@link BusyPayload}); the server checks it (the tablet or the
 * ledger in a hand, the fir there and near) and tells the players near ({@link PlayerBusyPayload}), whose clients pose
 * that player's arms. Told when it changes, and again now and then while it lasts, for those who came near since. Not
 * saved: it is over when the player leaves.
 */
public final class BusyPlayers {
	/** While a player is busy, the players near are told again this often, in ticks. */
	public static final int RETELL_TICKS = 40;

	public enum Busy {
		NONE, TABLET, LEDGER, FIR;

		public static Busy of(int ordinal) {
			return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : NONE;
		}
	}

	private record State(Busy busy, BlockPos fir) {
	}

	private static final Map<UUID, State> BUSY = new HashMap<>();
	/** What the players near were last told of each player. */
	private static final Map<UUID, Busy> TOLD = new HashMap<>();

	private BusyPlayers() {
	}

	/** From the player's client: what it is busy with now. */
	public static void set(ServerPlayer player, BusyPayload request) {
		State state = new State(Busy.of(request.busy()), request.fir().immutable());
		if (state.busy() == Busy.NONE || !still(player, state)) {
			BUSY.remove(player.getUUID());
		} else {
			BUSY.put(player.getUUID(), state);
		}
	}

	/** Whether the player can still be busy so: the tablet or the ledger in a hand, the fir there and in reach. */
	private static boolean still(ServerPlayer player, State state) {
		if (player.isSpectator() || !(player.level() instanceof ServerLevel level)) {
			return false;
		}

		return switch (state.busy()) {
			case TABLET -> FairTradeContent.isUnionTablet(player.getMainHandItem()) || FairTradeContent.isUnionTablet(player.getOffhandItem());
			case LEDGER -> FairTradeContent.isLedger(player.getMainHandItem()) || FairTradeContent.isLedger(player.getOffhandItem());
			case FIR -> Firs.dressing(player, level, state.fir());
			case NONE -> false;
		};
	}

	/** Every tick: tells the players near of a change at once (at most once a tick), and of a lasting one again now and then. */
	public static void tick(MinecraftServer server) {
		boolean again = server.getTickCount() % RETELL_TICKS == 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			State state = BUSY.get(player.getUUID());
			if (state != null && !still(player, state)) {
				BUSY.remove(player.getUUID());
				state = null;
			}

			Busy busy = state != null ? state.busy() : Busy.NONE;
			Busy told = TOLD.getOrDefault(player.getUUID(), Busy.NONE);
			if (busy != told || again && busy != Busy.NONE) {
				tell(server, player, busy);
				if (busy == Busy.NONE) {
					TOLD.remove(player.getUUID());
				} else {
					TOLD.put(player.getUUID(), busy);
				}
			}
		}
	}

	/** Tells the players who may see this one (as far as the server sends players to each other) and have the mod. */
	private static void tell(MinecraftServer server, ServerPlayer player, Busy busy) {
		PlayerBusyPayload payload = new PlayerBusyPayload(player.getId(), busy.ordinal());
		double range = server.getPlayerList().getViewDistance() * 16.0;
		for (ServerPlayer other : ((ServerLevel) player.level()).players()) {
			if (other != player && other.distanceToSqr(player) <= range * range && Platform.INSTANCE.canSend(other, PlayerBusyPayload.TYPE)) {
				Platform.INSTANCE.send(other, payload);
			}
		}
	}

	/** For tests: what the server holds the player busy with. */
	public static Busy of(ServerPlayer player) {
		State state = BUSY.get(player.getUUID());
		return state != null ? state.busy() : Busy.NONE;
	}

	public static void left(UUID player) {
		BUSY.remove(player);
		TOLD.remove(player);
	}

	public static void clear() {
		BUSY.clear();
		TOLD.clear();
	}
}
