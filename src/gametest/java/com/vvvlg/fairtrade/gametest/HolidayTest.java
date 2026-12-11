package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.HolidayHats;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.GreetingMath.Gesture;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.HolidayManager;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trust.Greetings;

import java.time.MonthDay;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The New Year from the mod's datapack: it is on from December 20 to January 7 and not in June; every villager's
 * price is 10% lower; a stranger is greeted with a nod; at noon the village bell rings and fireworks go up; holidays
 * off in the settings: nothing of it.
 */
public class HolidayTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 8800);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos STATION = CENTER.offset(0, 0, -2);
	private static final MonthDay CHRISTMAS = MonthDay.of(12, 24);
	private static final MonthDay SUMMER = MonthDay.of(6, 15);
	/** Long enough for a villager to look out for players (once a second) and start a gesture, or the bell to ring. */
	private static final int WAIT = 80;

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 8803.5 180 -30");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(STATION, Blocks.LECTERN.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() + 1.5, VillagerProfession.LIBRARIAN,
					STATION, PoiTypes.LIBRARIAN, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				this.villagerId = villager.getUUID();
			});
			server.runCommand("tp @a 0.5 200 8803.5 180 -30");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			double radius = config.greetings.radius;
			config.greetings.radius = 24.0;
			try {
				this.holiday(context, server, config);
			} finally {
				config.greetings.radius = radius;
				config.holidays.enabled = true;
				server.runOnServer(s -> Holidays.setTestDate(null));
			}
		}
	}

	private void holiday(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		server.runOnServer(s -> {
			require(HolidayManager.INSTANCE.all().stream().anyMatch(entry -> entry.id().equals(FairTrade.id("new_year"))),
				"the New Year isn't loaded: " + HolidayManager.INSTANCE.all());
			for (MonthDay day : new MonthDay[] {MonthDay.of(12, 20), CHRISTMAS, MonthDay.of(1, 1), MonthDay.of(1, 7)}) {
				Holidays.setTestDate(day);
				require(Holidays.active() != null, "no holiday on " + day);
			}

			for (MonthDay day : new MonthDay[] {MonthDay.of(12, 19), MonthDay.of(1, 8), SUMMER}) {
				Holidays.setTestDate(day);
				require(Holidays.active() == null, "a holiday on " + day + ": " + Holidays.activeEntry());
			}

			// The same villager, the same moment: only the date differs.
			ServerLevel level = s.overworld();
			Villager villager = this.villager(s);
			double usual = TradeController.wellbeingMultiplier(villager, level, ConfigManager.get().laws);
			Holidays.setTestDate(CHRISTMAS);
			double festive = TradeController.wellbeingMultiplier(villager, level, ConfigManager.get().laws);
			require(Math.abs(festive / usual - 0.9) < 1e-9, "the holiday price is " + festive + " against " + usual + ", expected 10% off");
			require(Holidays.discounting(), "the holiday doesn't discount");
		});

		// A stranger is greeted on a holiday, with a nod.
		server.runOnServer(s -> Greetings.forget(this.villager(s)));
		this.awaitGesture(context, server, Gesture.NOD, "a stranger on a holiday");
		context.waitTicks(Gesture.NOD.ticks() + 5);

		// Villagers wear the holiday's hat, on the client only.
		this.awaitHat(context, true);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(villager.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "the hat was put on the villager itself");
			villager.snapTo(0.5, 200, 8801.0, 0.0F, 0.0F);
		});
		server.runCommand("tp @a 0.5 200 8803.5 180 15");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_holiday_hat");

		// At noon the bell rings and fireworks go up over it.
		server.runCommand("time set noon");
		boolean rockets = false;
		for (int waited = 0; waited < WAIT && !rockets; waited += 2) {
			context.waitTicks(2);
			rockets = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(FireworkRocketEntity.class, new AABB(BELL).inflate(16.0, 48.0, 16.0)).isEmpty());
		}

		require(rockets, "no fireworks over the bell at noon");
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_holiday_fireworks");

		// The bell rings once a day: rung, it waits for tomorrow.
		context.waitTicks(60);
		boolean again = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(FireworkRocketEntity.class, new AABB(BELL).inflate(16.0, 48.0, 16.0)).isEmpty());
		require(!again, "the bell rang for the holiday a second time the same day");

		// Under a roof no rocket goes up.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int x = -6; x <= 6; x++) {
				for (int z = -6; z <= 6; z++) {
					level.setBlockAndUpdate(BELL.offset(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState());
				}
			}

			Holiday holiday = Holidays.active();
			require(holiday != null, "the holiday is gone");
			int launched = Holidays.celebrate(level, BELL, holiday);
			require(launched == 0, launched + " rockets went up under a roof");
		});

		// Off in the settings: no discount, no holiday.
		config.holidays.enabled = false;
		server.runOnServer(s -> {
			require(Holidays.active() == null && !Holidays.discounting(), "holidays off, but one is on");
			require(TraderStatusPayload.HOLIDAY != TraderStatusPayload.VILLAGE_HOUSE, "the holiday's bit is taken");
		});
		this.awaitHat(context, false);
		config.holidays.enabled = true;
	}

	private void awaitHat(ClientGameTestContext context, boolean worn) {
		for (int waited = 0; waited < WAIT; waited += 2) {
			boolean now = context.computeOnClient(client -> {
				ItemStack hat = HolidayHats.hat();
				return !hat.isEmpty() && BuiltInRegistries.ITEM.getKey(hat.getItem()).equals(FairTrade.id("holiday_hat"));
			});
			if (now == worn) {
				return;
			}

			context.waitTicks(2);
		}

		throw new AssertionError(worn ? "the client got no holiday hat" : "the client still has the holiday hat");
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
			Villager villager = this.villager(s);
			return "distance " + Math.sqrt(villager.distanceToSqr(player(s))) + ", sees " + villager.hasLineOfSight(player(s)) + ", sleeping "
				+ villager.isSleeping() + ", choice " + Greetings.choose(villager, s.overworld(), BELL, player(s)) + ", holiday " + Holidays.activeEntry();
		});
		throw new AssertionError(who + ": the villager made no gesture, expected " + expected + " (" + why + ")");
	}

	private Villager villager(MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
