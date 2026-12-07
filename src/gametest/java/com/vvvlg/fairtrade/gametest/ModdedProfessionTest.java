package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A villager of a profession another mod adds (-Dfairtrade.moddedProfession=namespace:name, Aki's Radio's announcer by
 * default) trades with the mod's rules like any other. The test does nothing when that profession is not loaded, so it
 * is safe in a plain run; it runs for real with the other mod on the loader's path (-Dfabric.addMods=<jar>).
 */
public class ModdedProfessionTest implements FabricClientGameTest {
	private static final BlockPos BASE = TradingScenariosTest.BASE;
	private static final BlockPos STATION = TradingScenariosTest.LECTERN;

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		String wanted = System.getProperty("fairtrade.moddedProfession", "akisradiomod:announcer");
		Optional<Holder<VillagerProfession>> found = BuiltInRegistries.VILLAGER_PROFESSION.listElements()
			.filter(p -> p.unwrapKey().map(key -> key.identifier().toString().equals(wanted)).orElse(false))
			.<Holder<VillagerProfession>>map(p -> p).findFirst();
		if (found.isEmpty()) {
			System.out.println("[fairtrade] ModdedProfessionTest: " + wanted + " is not loaded, skipped");
			return;
		}

		Holder<VillagerProfession> profession = found.get();
		Holder<PoiType> poi = BuiltInRegistries.POINT_OF_INTEREST_TYPE.listElements()
			.filter(type -> profession.value().heldJobSite().test(type)).<Holder<PoiType>>map(type -> type).findFirst()
			.orElseThrow(() -> new AssertionError(wanted + " has no job site"));
		BlockState station = poi.value().matchingStates().iterator().next();
		ResourceKey<VillagerProfession> professionKey = profession.unwrapKey().orElseThrow();
		ResourceKey<PoiType> poiKey = poi.unwrapKey().orElseThrow();
		System.out.println("[fairtrade] ModdedProfessionTest: " + professionKey.identifier() + " works at " + station.getBlock());

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				TradingScenariosTest.buildShop(level);
				level.setBlockAndUpdate(STATION, station);
			});
			context.waitTicks(5);
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(20);
			server.runOnServer(s -> this.villagerId = Arena.spawnVillager(s.overworld(), BASE.getX() + 0.5, BASE.getY(), BASE.getZ() + 0.5,
				professionKey, STATION, poiKey, true).getUUID());
			context.waitTicks(5);

			this.trade(context, server, "modded_at_shop", TraderState.AT_SHOP);

			// Out of its workplace, and boxed in: the same rules as for a librarian.
			server.runOnServer(s -> this.villager(s).snapTo(-5.5, 200, 0.5));
			server.runCommand("tp @a -5.5 200 -2.5 0 0");
			context.waitTicks(5);
			this.trade(context, server, "modded_away", TraderState.AWAY);

			server.runOnServer(s -> {
				this.villager(s).snapTo(0.5, 200, 0.5);
				ServerLevel level = s.overworld();
				for (int y = 0; y <= 1; y++) {
					level.setBlockAndUpdate(BASE.offset(-1, y, 0), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(BASE.offset(1, y, 0), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(BASE.offset(0, y, -1), Blocks.GLASS.defaultBlockState());
				}

				level.setBlockAndUpdate(STATION.above(), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(BASE.above(2), Blocks.GLASS.defaultBlockState());
			});
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(5);
			this.trade(context, server, "modded_confined", TraderState.CONFINED);

			// The commands and the market that list every trader meet the other mod's villager too.
			server.runCommand("fairtrade inspect @e[type=minecraft:villager,limit=1]");
			server.runCommand("fairtrade debug village 32");
			server.runCommand("fairtrade reload");
			context.waitTicks(10);
			server.runOnServer(s -> require(this.villager(s).isAlive(), "the villager is gone"));
		}
	}

	private void trade(ClientGameTestContext context, TestServerContext server, String name, TraderState state) {
		server.runOnServer(s -> {
			ShopRegistry.INSTANCE.clear();
			this.villager(s).mobInteract(player(s), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_" + name);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(player(s).containerMenu instanceof MerchantMenu, name + ": trading screen did not open");
			TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
			require(session != null, name + ": no trade session");
			require(session.assessment().primary() == state, name + ": state " + session.assessment().primary() + ", expected " + state);
			require(ConfigManager.get().enabled, name + ": the mod is off");
			require(!villager.getOffers().isEmpty(), name + ": no offers");
			for (MerchantOffer offer : villager.getOffers()) {
				require(offer.getCostA().getCount() >= 1, name + ": a price below 1 for " + offer.getBaseCostA());
			}

			player(s).closeContainer();
			require(villager.getTradingPlayer() == null, name + ": trade did not end");
			for (MerchantOffer offer : villager.getOffers()) {
				require(offer.getSpecialPriceDiff() == 0, name + ": special price left behind");
			}
		});
		context.waitTicks(5);
	}

	private Villager villager(net.minecraft.server.MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
