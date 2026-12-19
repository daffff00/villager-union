package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.client.village.VillageTitle;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.union.UnionTablet;
import com.vvvlg.fairtrade.village.Villages;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * A village's name where players read it: at the top of the screen on coming to the village, once a visit (a walk out and
 * back is the same one, a journey isn't) and not for who turned it off; then on the tablet, its sheet in the hand, the
 * market board and the ledger's village page.
 */
public class ArrivalsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 11600);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos BOARD = CENTER.offset(-3, 0, 3);
	private static final String NAME = "Repkino by the River";
	/** Long enough for the server to look where players are (once a second). */
	private static final int LOOK = 30;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// The same flat place the player stands on in the air, at each stop of the way.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 12, true);
				for (int away : new int[] {80, 300}) {
					for (int dx = -2; dx <= 2; dx++) {
						for (int dz = -2; dz <= 2; dz++) {
							level.setBlockAndUpdate(CENTER.offset(away + dx, -1, dz - 2), Blocks.STONE.defaultBlockState());
						}
					}
				}

				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(BOARD, FairTradeContent.marketBoard().defaultBlockState());
			});
			this.go(context, server, 300);
			context.runOnClient(mc -> VillageTitle.clear());
			server.runCommand("tp @a 0.5 200 11597.5 0 10");
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < 3; i++) {
					BlockPos station = CENTER.offset(-4 + 3 * i, -1, -3);
					level.setBlockAndUpdate(station, Blocks.COMPOSTER.defaultBlockState());
					Villager villager = Arena.spawnVillager(level, station.getX() + 0.5, 200, station.getZ() + 0.5, VillagerProfession.FARMER, station, PoiTypes.FARMER, true);
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				}

				Villages.rename(level, BELL, NAME, player(s).getScoreboardName(), -1L);
			});

			this.waitForTitle(context, "coming to the village");
			context.waitTicks(22);
			context.takeScreenshot("fairtrade_village_title");
			context.waitTicks(100);
			require(context.computeOnClient(mc -> VillageTitle.shown() == null), "the title doesn't go away");

			// Out of the village for a moment: the same visit. A journey: another one.
			this.go(context, server, 80);
			this.go(context, server, 0);
			require(context.computeOnClient(mc -> VillageTitle.shown() == null), "the title shows again in the same visit");
			this.go(context, server, 300);
			server.runCommand("tp @a 0.5 200 11597.5 0 10");
			this.waitForTitle(context, "coming back from afar");

			FairTradeConfig config = ConfigManager.get();
			config.client.villageTitles = false;
			try {
				context.runOnClient(mc -> VillageTitle.clear());
				this.go(context, server, 300);
				this.go(context, server, 0);
				require(context.computeOnClient(mc -> VillageTitle.shown() == null), "the title shows to who turned it off");
			} finally {
				config.client.villageTitles = true;
			}

			this.tablet(context, server);
			this.boardAndLedger(context, server);
		}
	}

	private void tablet(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FairTradeContent.unionTablet())));
		for (int waited = 0; waited < 200 && context.computeOnClient(mc -> TabletInHand.glance() == null || TabletInHand.glance().blank()); waited += 5) {
			context.waitTicks(5);
		}

		String onSheet = context.computeOnClient(mc -> TabletInHand.glance() == null ? "nothing" : TabletInHand.glance().village().getString());
		require(onSheet.equals(NAME), "the sheet in the hand is about " + onSheet);
		context.waitTicks(60);
		context.takeScreenshot("fairtrade_village_name_in_hand");

		server.runOnServer(s -> UnionTablet.open(player(s), s.overworld()));
		this.waitFor(context, UnionTabletScreen.class);
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.skipAnimation();
			require(screen.data().village().getString().equals(NAME), "the tablet is about " + screen.data().village().getString());
			require(screen.data().villages().getFirst().where().getString().equals(NAME), "the village on the page is " + screen.data().villages().getFirst());
			require(!screen.data().villages().getFirst().namedBy().isEmpty(), "nobody named the village: " + screen.data().villages().getFirst());
			screen.flip();
			screen.flip();
		});
		context.waitTicks(40);
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).skipAnimation());
		context.waitTicks(2);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showsVillages()), "two pages on there are no villages");
		context.takeScreenshot("fairtrade_village_name_tablet");
		context.setScreen(() -> null);
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		context.waitTicks(20);
	}

	private void boardAndLedger(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> MarketBoard.open(player(s), BOARD));
		this.waitFor(context, MarketBoardScreen.class);
		context.runOnClient(mc -> require(((MarketBoardScreen) mc.gui.screen()).village().map(name -> name.getString().equals(NAME)).orElse(false),
			"the board is of " + ((MarketBoardScreen) mc.gui.screen()).village()));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_village_name_board");
		context.setScreen(() -> null);

		server.runOnServer(s -> Platform.INSTANCE.send(player(s), LedgerCatalog.book(player(s), "village")));
		this.waitFor(context, LedgerBookScreen.class);
		context.runOnClient(mc -> ((LedgerBookScreen) mc.gui.screen()).openTab("village"));
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_village_name_ledger");
		context.setScreen(() -> null);
	}

	private void go(ClientGameTestContext context, TestServerContext server, int away) {
		server.runCommand("tp @a " + (away + 0.5) + " 200 11597.5 0 10");
		context.waitTicks(LOOK);
	}

	private void waitForTitle(ClientGameTestContext context, String when) {
		// Up to 20 seconds: a title waits that long for the village's first count, and a village whose villagers stand still (no AI) isn't counted.
		for (int waited = 0; waited < 500 && context.computeOnClient(mc -> VillageTitle.shown() == null); waited += 2) {
			context.waitTicks(2);
		}

		String shown = context.computeOnClient(mc -> VillageTitle.shown() == null ? "" : VillageTitle.shown().name().getString());
		require(shown.equals(NAME), when + ": the title is \"" + shown + "\"");
	}

	private void waitFor(ClientGameTestContext context, Class<? extends Screen> screen) {
		for (int waited = 0; waited < 200 && !context.computeOnClient(mc -> screen.isInstance(mc.gui.screen())); waited += 2) {
			context.waitTicks(2);
		}

		require(context.computeOnClient(mc -> screen.isInstance(mc.gui.screen())), "no " + screen.getSimpleName() + " opened");
	}
}
