package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.holiday.Holiday;
import com.vvvlg.fairtrade.holiday.HolidayFair;
import com.vvvlg.fairtrade.holiday.HolidayGarlands;
import com.vvvlg.fairtrade.holiday.Holidays;

import java.time.MonthDay;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The holiday fair: in the morning of a holiday, with a player near, two traders come to the bell, each with the usual
 * wares, the last swapped for an offer of the holiday's file for emeralds, no name tag, leaving by the evening; not
 * twice a day; every offer of the file makes a trade (the totem and mending once a fair); an ordinary wandering trader
 * isn't one of them; none in the evening or with the fair off.
 * The traders wear the holiday's hat. Garlands: one hangs over the workstation of a villager with a shop.
 */
public class HolidayFairTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 10400);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos STATION = CENTER.offset(0, 0, -2);
	/** Long enough for a villager to look at its bell (once a second). */
	private static final int WAIT = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(STATION, Blocks.COMPOSTER.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// With its brain on: the fair is opened from the villager's own tick.
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() + 1.5, VillagerProfession.FARMER,
					STATION, PoiTypes.FARMER, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				Holidays.setTestDate(MonthDay.of(12, 24));
			});
			server.runCommand("tp @a 0.5 200 10397.5 0 10");
			server.runCommand("time set 3000");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			try {
				this.fair(context, server, config);
			} finally {
				config.holidays.fair = true;
				server.runOnServer(s -> {
					Holidays.setTestDate(null);
					this.traders(s).forEach(WanderingTrader::discard);
				});
			}
		}
	}

	private void fair(ClientGameTestContext context, TestServerContext server, FairTradeConfig config) {
		for (int waited = 0; waited < WAIT && server.computeOnServer(s -> this.traders(s).isEmpty()); waited += 2) {
			context.waitTicks(2);
		}

		server.runOnServer(s -> {
			List<WanderingTrader> traders = this.traders(s);
			require(traders.size() == config.holidays.fairTraders, "traders at the fair: " + traders.size() + ", expected " + config.holidays.fairTraders);
			Set<String> sold = new HashSet<>();
			for (WanderingTrader trader : traders) {
				// A wandering trader's wares, the last one swapped for the fair's rare offer.
				require(trader.getOffers().size() >= 2, "a fair trader has " + trader.getOffers().size() + " offers, no usual wares");
				MerchantOffer offer = trader.getOffers().get(trader.getOffers().size() - 1);
				require(offer.getCostA().is(Items.EMERALD), "a fair trader wants " + offer.getCostA());
				require(trader.getCustomName() == null, "a fair trader has a name tag: " + trader.getCustomName());
				require(ItemStack.isSameItem(trader.getItemBySlot(EquipmentSlot.HEAD), HolidayFair.hat(Holidays.active())), "a fair trader wears "
					+ trader.getItemBySlot(EquipmentSlot.HEAD) + ", not the holiday's hat");
				// 9:00 to 18:00: 9000 ticks, less what passed.
				require(trader.getDespawnDelay() > 8000 && trader.getDespawnDelay() <= 9000, "a fair trader leaves in " + trader.getDespawnDelay());
				sold.add(offer.getResult().getItem().toString());
			}

			require(sold.size() == traders.size(), "two traders sell the same: " + sold);
		});
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_holiday_fair");

		// Not twice a day.
		context.waitTicks(WAIT);
		server.runOnServer(s -> {
			require(this.traders(s).size() == config.holidays.fairTraders, "the fair came again the same day: " + this.traders(s).size());

			// Every offer of the file makes a trade; the totem and mending sell once a fair.
			ServerLevel level = s.overworld();
			Holiday holiday = Holidays.active();
			require(holiday != null && !holiday.fair().isEmpty(), "the New Year has no fair");
			for (HolidayFair.Offer entry : holiday.fair()) {
				MerchantOffer offer = HolidayFair.offer(level, BELL, entry);
				require(offer != null, "no trade for " + entry);
				if (!entry.loot().isEmpty()) {
					require(offer.getResult().is(Items.ENCHANTED_BOOK), "the mending offer sells " + offer.getResult());
				}

				if (offer.getResult().is(Items.TOTEM_OF_UNDYING) || offer.getResult().is(Items.ENCHANTED_BOOK)) {
					require(offer.getMaxUses() == 1, offer.getResult() + " sells " + offer.getMaxUses() + " times");
				}

				// A price over a stack: a full stack and the rest in the second slot.
				int asked = offer.getCostA().getCount() + offer.getCostB().getCount();
				require(asked == entry.price() && offer.getCostA().getCount() <= 64, entry.item() + " asks " + offer.getCostA() + " and " + offer.getCostB());
			}

			// An ordinary wandering trader is none of the fair's.
			WanderingTrader ordinary = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.COMMAND);
			require(ordinary != null && !HolidayFair.isFair(ordinary), "an ordinary wandering trader counts as the fair's");
			ordinary.discard();

			// The New Year's wares: each makes a trade, and about every other wandering trader has a couple, at the top.
			require(holiday.wares().chance() > 0.0 && !holiday.wares().offers().isEmpty(), "the New Year has no wares for wandering traders");
			for (HolidayFair.Offer entry : holiday.wares().offers()) {
				require(HolidayFair.offer(level, BELL, entry) != null, "no trade for the wares' " + entry);
			}

			int withWares = 0;
			for (int i = 0; i < 40; i++) {
				WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.COMMAND);
				require(trader != null, "no wandering trader");
				List<MerchantOffer> offers = trader.getOffers();
				long wares = offers.stream().filter(offer -> BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).getNamespace().equals("fairtrade")).count();
				boolean first = wares == 0 || offers.subList(0, (int) wares).stream()
					.allMatch(offer -> BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).getNamespace().equals("fairtrade"));
				require(wares <= holiday.wares().count() && first, "a wandering trader's holiday wares: " + offers.stream().map(MerchantOffer::getResult).toList());
				withWares += wares > 0 ? 1 : 0;
				trader.discard();
			}

			require(withWares > 5 && withWares < 35, withWares + " of 40 wandering traders sell the holiday's wares");


			// A garland hangs over the farmer's stall.
			Villager farmer = level.getEntitiesOfClass(Villager.class, new AABB(STATION).inflate(8.0)).stream().findFirst().orElseThrow();
			HolidayGarlands.Garland garland = HolidayGarlands.at(farmer, level);
			require(garland != null && garland.over().equals(STATION), "no garland over the farmer's stall: " + garland);
		});
		server.runOnServer(s -> {
			this.traders(s).forEach(WanderingTrader::discard);
			HolidayFair.forget(s.overworld(), BELL);
		});

		// In the evening, no fair.
		server.runCommand("time set 13000");
		context.waitTicks(WAIT);
		server.runOnServer(s -> require(this.traders(s).isEmpty(), "the fair came in the evening"));

		// Off in the settings, no fair.
		config.holidays.fair = false;
		server.runCommand("time set 3000");
		context.waitTicks(WAIT);
		server.runOnServer(s -> require(this.traders(s).isEmpty(), "the fair came with the fair off"));
	}

	private List<WanderingTrader> traders(MinecraftServer server) {
		return server.overworld().getEntitiesOfClass(WanderingTrader.class, new AABB(BELL).inflate(16.0), HolidayFair::isFair);
	}
}
