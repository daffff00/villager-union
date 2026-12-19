package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionMath;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

/** Real conversions and vanilla trade repricing, with an ordinary shop and no other price modifiers. */
public class CureTest implements FabricClientGameTest {
	private static final BlockPos BELL = new BlockPos(0, 200, 0);
	private static final AABB AREA = new AABB(BELL).inflate(6);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 202 0");
			server.runCommand("fill -6 199 -6 6 199 6 stone");
			server.runCommand("setblock 0 200 0 bell");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager first = cure(level, null, player(s).getUUID());
				check(first, player(s), 14, 0);
				Villager second = cure(level, first, player(s).getUUID());
				check(second, player(s), 22, 1);
				check(second, FakePlayer.get(level), 20, 0);
			});
			int days = ConfigManager.get().pricing.repeatCureDays;
			server.runCommand("time add " + (days - 1) * 24000);
			server.runOnServer(s -> {
				Villager renewed = cure(s.overworld(), current(s.overworld()), player(s).getUUID());
				check(renewed, player(s), 22, 1);
			});
			server.runCommand("time add 24000");
			server.runOnServer(s -> check(current(s.overworld()), player(s), 22, 1));
			server.runCommand("time add " + (days - 1) * 24000);
			server.runOnServer(s -> {
				Villager expired = current(s.overworld());
				check(expired, player(s), 14, 0);
				// Once cured again too soon, for good: however grateful it is, only one cure's worth counts.
				expired.getGossips().add(player(s).getUUID(), GossipType.MINOR_POSITIVE, 200);
				check(expired, player(s), 14, 0);
				expired.discard();
				Villager first = cure(s.overworld(), null, player(s).getUUID());
				check(first, player(s), 14, 0);
			});
			server.runCommand("time add " + (days + 2) * 24000);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager later = cure(level, current(level), player(s).getUUID());
				check(later, player(s), 14, 0);
				// A different healer gets a separate first cure. The original healer's window still runs.
				Villager other = cure(level, later, FakePlayer.get(level).getUUID());
				check(other, player(s), 14, 0);
				check(cure(level, other, player(s).getUUID()), player(s), 22, 1);
			});
		}
	}

	private static Villager current(ServerLevel level) {
		return level.getEntitiesOfClass(Villager.class, AREA, Villager::isAlive).getFirst();
	}

	private static Villager cure(ServerLevel level, Villager before, UUID healer) {
		ZombieVillager zombie;
		if (before == null) {
			zombie = EntityTypes.ZOMBIE_VILLAGER.create(level, EntitySpawnReason.COMMAND);
			zombie.snapTo(2.5, 200, 0.5);
		} else {
			Zombie attacker = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
			require(attacker.convertVillagerToZombieVillager(level, before), "infection failed");
			zombie = level.getEntitiesOfClass(ZombieVillager.class, AREA, ZombieVillager::isAlive).getFirst();
		}

		// Reload the zombie from its actual save with only one tick left in the apple's countdown.
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		zombie.saveWithoutId(out);
		out.store("ConversionPlayer", UUIDUtil.CODEC, healer);
		out.putInt("ConversionTime", 1);
		zombie.discard();
		ZombieVillager loaded = EntityTypes.ZOMBIE_VILLAGER.create(level, EntitySpawnReason.LOAD);
		loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
		require(level.addFreshEntity(loaded), "could not reload the zombie");
		loaded.tick();
		Villager after = current(level);
		after.setNoAi(true);
		return after;
	}

	private static void check(Villager villager, Player healer, int expected, int points) {
		ServerLevel level = (ServerLevel) villager.level();
		MerchantOffer offer = new MerchantOffer(new ItemCost(Items.EMERALD, 20), new ItemStack(Items.BREAD), 8, 0, 0.05F);
		villager.getOffers().clear();
		villager.getOffers().add(offer);
		FairTradeMerchant trader = (FairTradeMerchant) villager;
		trader.fairtrade$setSession(TradeSession.of(new TraderAssessment(TraderState.AT_SHOP, Set.of(), 1, false, 1, 1), 1));
		try {
			var update = Villager.class.getDeclaredMethod("updateSpecialPrices", Player.class);
			update.setAccessible(true);
			update.invoke(villager, healer);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		} finally {
			trader.fairtrade$setSession(null);
		}
		int cost = offer.getCostA().getCount();
		require(cost == expected, "on day " + Days.today(level) + " expected " + expected + " emeralds, got " + cost);
		UnionState.Grievance grievance = Union.at(level, BELL).grievance(healer.getUUID());
		require(UnionMath.causePoints(grievance).getOrDefault(UnionState.Cause.CURE, 0) == points, "wrong cure points: " + grievance);
	}
}
