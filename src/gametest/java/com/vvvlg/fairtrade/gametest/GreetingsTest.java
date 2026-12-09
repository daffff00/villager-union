package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.GreetingMath.Gesture;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.trust.Greetings;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/**
 * A villager greets a player who comes near by the village's step: nothing for a stranger, a nod for a regular, a bow
 * for one of its own, a head shake for an outcast; not again before the cooldown; not at all with greetings off.
 */
public class GreetingsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 7000);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos STATION = CENTER.offset(0, 0, -2);
	/** Long enough for a villager to look out for players (once a second) and start a gesture. */
	private static final int WAIT = 60;

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 7003.5 180 0");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(STATION, Blocks.COMPOSTER.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// With its brain on: the greeting runs in the villager's own tick.
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() + 1.5, VillagerProfession.FARMER,
					STATION, PoiTypes.FARMER, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				this.villagerId = villager.getUUID();
			});
			server.runCommand("tp @a 0.5 200 7003.5 180 0");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			// The villager goes about its work in the pen: anywhere in it is near enough.
			double radius = config.greetings.radius;
			config.greetings.radius = 24.0;
			try {
				this.greetings(context, server, config);
			} finally {
				config.greetings.radius = radius;
			}
		}
	}

	private void greetings(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		// A stranger: nothing.
		this.requireNone(context, server, "a stranger");

		this.setStep(server, config.trust.regularAt);
		this.awaitGesture(context, server, Gesture.NOD, "a regular");
		context.waitTicks(Gesture.NOD.ticks() + 5);
		// The same villager doesn't greet the same player again before the cooldown.
		this.requireNone(context, server, "a regular greeted a moment ago");

		this.setStep(server, config.trust.oneOfUsAt);
		this.forget(server);
		this.awaitGesture(context, server, Gesture.BOW, "one of us");
		context.waitTicks(8);
		context.takeScreenshot("fairtrade_greeting_bow");
		context.waitTicks(Gesture.BOW.ticks());

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			VillageTrust.grant(level, BELL, player(s), 0.0);
			require(Union.debugOffend(level, BELL, player(s), UnionState.Reason.KILLING, UnionState.Cause.KILLING, 20, null), "the village holds nothing");
			VillageTrust.View view = VillageTrust.refresh(level, BELL, player(s).getUUID(), player(s), null);
			require(view != null && view.step() == TrustMath.Step.OUTCAST, "not an outcast: " + view);
		});
		this.forget(server);
		this.awaitGesture(context, server, Gesture.COLD, "an outcast");
		server.runOnServer(s -> require(this.villager(s).getUnhappyCounter() > 0, "the villager didn't shake its head at the outcast"));
		context.waitTicks(Gesture.COLD.ticks() + 5);

		// Off in the settings: no greeting at all.
		config.greetings.enabled = false;
		try {
			this.forget(server);
			this.requireNone(context, server, "greetings off");
		} finally {
			config.greetings.enabled = true;
		}
	}

	private void setStep(TestServerContext server, double trust) {
		server.runOnServer(s -> {
			VillageTrust.View view = VillageTrust.grant(s.overworld(), BELL, player(s), trust);
			require(view != null && view.trust() >= trust, "grant didn't raise the trust: " + view);
		});
	}

	private void forget(TestServerContext server) {
		server.runOnServer(s -> Greetings.forget(this.villager(s)));
	}

	private void awaitGesture(ClientGameTestContext context, TestServerContext server, Gesture expected, String who) {
		for (int waited = 0; waited < WAIT; waited += 2) {
			Gesture now = server.computeOnServer(s -> Greetings.current(this.villager(s)));
			if (now != null) {
				require(now == expected, who + ": the villager made " + now + ", expected " + expected);
				return;
			}

			context.waitTicks(2);
		}

		String why = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = this.villager(s);
			BlockPos bell = com.vvvlg.fairtrade.laws.Laws.bellOf(villager, level);
			return "bell " + bell + ", distance " + Math.sqrt(villager.distanceToSqr(player(s))) + ", sees " + villager.hasLineOfSight(player(s))
				+ ", sleeping " + villager.isSleeping() + ", passenger " + villager.isPassenger() + ", trading " + villager.getTradingPlayer()
				+ ", rallying " + Union.rallying(villager) + ", activity " + villager.getBrain().getActiveNonCoreActivity()
				+ ", step " + (bell != null ? VillageTrust.view(level, bell, player(s)) : null)
				+ ", choice " + (bell != null ? Greetings.choose(villager, level, bell, player(s)) : null) + ", noAi " + villager.isNoAi()
				+ ", at " + villager.blockPosition();
		});
		throw new AssertionError(who + ": the villager made no gesture, expected " + expected + " (" + why + ")");
	}

	private void requireNone(ClientGameTestContext context, TestServerContext server, String who) {
		for (int waited = 0; waited < WAIT; waited += 2) {
			Gesture now = server.computeOnServer(s -> Greetings.current(this.villager(s)));
			require(now == null, who + ": the villager made " + now);
			context.waitTicks(2);
		}
	}

	private Villager villager(net.minecraft.server.MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
