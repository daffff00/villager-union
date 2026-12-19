package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.BusyPoses;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.union.TabletBell;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.union.TabletModulesScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.BusyPlayers;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.TabletMapPayload;
import com.vvvlg.fairtrade.network.UnionGlancePayload;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.GrievanceHistory;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.TabletMap;
import com.vvvlg.fairtrade.union.UnionTablet;
import com.vvvlg.fairtrade.union.UnionJournal;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BellBlockEntity;

/**
 * The union tablet's paper, for the eye: a village at a bell (a librarian a little tired, an armorer tired, a
 * weaponsmith locked in a glass cell, a fletcher on sick leave, a fisherman kept in a boat, a child) and a week of
 * grievances against the player, with its journal. The player hits the librarian: one point, once a day. The tablet
 * used: the board comes in and its sheet is drawn in pencil. Screenshots half drawn, then "My affairs", "Villagers" and "Villages"
 * (this one and another that knows the player) drawn in full; then "More": the board grows and the journal is drawn on
 * it, and a bubble by the hit's point; in survival
 * (words, sticks) and in creative (numbers, "_creative").
 */
public class TabletTest implements FabricClientGameTest {
	/** When a page is turned here, on the screen's stopped clock: long after it opened. */
	private static final double FOLDING = 10000.0;
	private static final BlockPos CENTER = new BlockPos(0, 200, 2600);
	private static final BlockPos BELL = CENTER;
	/** The bell of another village, and the deeds the player did there: enough for an acquaintance. */
	private static final BlockPos OTHER_BELL = CENTER.offset(40, 0, 0);
	private static final double OTHER_DEEDS = 12.0;
	private static final BlockPos LECTERN = CENTER.offset(-6, 0, -2);
	private static final BlockPos BLAST_FURNACE = CENTER.offset(6, 0, -2);
	private static final BlockPos FLETCHING_TABLE = CENTER.offset(-6, 0, 4);
	private static final BlockPos GRINDSTONE = CENTER.offset(4, 0, 9);
	private static final BlockPos BARREL = CENTER.offset(9, 0, 3);
	/** The weaponsmith's 1x1 glass cell, two blocks high. */
	private static final BlockPos CELL = CENTER.offset(0, 0, 8);
	private static final BlockPos BOAT = CENTER.offset(8, 0, 6);
	/** The end of each of the six days before today, oldest first; today the grievance's points, the hit's one in. */
	private static final List<Integer> WEEK = List.of(0, 2, 4, 9, 8, 7);
	private static final int TODAY = 7;

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// Day 10, in the morning: the week on the board needs days before today.
			server.runCommand("time set 243000");
			this.build(context, server);
			this.grievance(server);
			this.hit(context, server);
			// A second village that knows the player, a way off: a bell with a deed done there.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(OTHER_BELL.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(OTHER_BELL, Blocks.BELL.defaultBlockState());
				require(VillageTrust.deed(level, OTHER_BELL, player(s), OTHER_DEEDS) != null, "no standing at the second bell");
			});

			try {
				ConfigManager.get().client.handAnimations = false;
				server.runCommand("gamemode survival @a");
				this.board(context, server, "", false);
				server.runCommand("gamemode creative @a");
				this.board(context, server, "_creative", true);
				ConfigManager.get().client.handAnimations = true;
				server.runCommand("gamemode survival @a");
				context.getInput().resizeWindow(1600, 900);
				context.waitTicks(10);
				this.inHand(context, server);
				this.modules(context, server);
				this.modulesScreen(context, server);
				this.houses(server);
			} finally {
				ConfigManager.get().client.handAnimations = true;
				context.getInput().resizeWindow(854, 480);
			}
		}
	}

	/**
	 * The map's houses: two shops in a row under one roof, a wall between them. Each gets its own room on the map, to its
	 * walls; neither runs through the wall into the other's (as the first used to take half the next room). Then two
	 * market stalls open to the street under one long roof: each is its stall, not the eaves round it nor the way between.
	 */
	private void houses(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos middle = CENTER.offset(0, 0, -24);
			BlockPos west = middle.offset(-2, 1, 0);
			BlockPos east = middle.offset(4, 1, 0);
			try {
				level.getChunkAt(middle.offset(-8, 0, 0));
				level.getChunkAt(middle.offset(8, 0, 0));
				fill(level, middle.offset(-6, 0, -3), middle.offset(6, 3, 3), Blocks.STONE.defaultBlockState());
				fill(level, middle.offset(-5, 1, -2), middle.offset(5, 2, 2), Blocks.AIR.defaultBlockState());
				fill(level, middle.offset(0, 1, -2), middle.offset(0, 2, 2), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(west, Blocks.BARREL.defaultBlockState());
				level.setBlockAndUpdate(east, Blocks.BARREL.defaultBlockState());
				TabletMapPayload map = TabletMap.of(level, middle, List.of(west, east));
				int size = 2 * map.radius() + 1;
				for (int z = -2; z <= 2; z++) {
					for (int x = -5; x <= 5; x++) {
						int shop = map.shops()[(z + map.radius()) * size + x + map.radius()];
						int expected = x < 0 ? 1 : x > 0 ? 2 : 0;
						require(shop == expected, "the map's house at " + x + ", " + z + " from the wall: " + shop + ", not " + expected);
					}
				}
			} finally {
				fill(level, middle.offset(-6, 0, -3), middle.offset(6, 3, 3), Blocks.AIR.defaultBlockState());
			}

			BlockPos left = middle.offset(-5, 1, -1);
			BlockPos right = middle.offset(5, 1, -1);
			try {
				fill(level, middle.offset(-9, 0, -4), middle.offset(9, 0, 4), Blocks.STONE.defaultBlockState());
				fill(level, middle.offset(-9, 4, -4), middle.offset(9, 4, 4), Blocks.STONE.defaultBlockState());
				for (int side : new int[] {-1, 1}) {
					fill(level, middle.offset(side * 8, 1, -2), middle.offset(side * 8, 3, 2), Blocks.STONE.defaultBlockState());
					fill(level, middle.offset(side * 2, 1, -2), middle.offset(side * 2, 3, 2), Blocks.STONE.defaultBlockState());
					fill(level, middle.offset(side * 8, 1, 2), middle.offset(side * 2, 3, 2), Blocks.STONE.defaultBlockState());
				}

				level.setBlockAndUpdate(left, Blocks.BARREL.defaultBlockState());
				level.setBlockAndUpdate(right, Blocks.BARREL.defaultBlockState());
				TabletMapPayload map = TabletMap.of(level, middle, List.of(left, right));
				int size = 2 * map.radius() + 1;
				for (int z = -4; z <= 4; z++) {
					for (int x = -9; x <= 9; x++) {
						int shop = map.shops()[(z + map.radius()) * size + x + map.radius()];
						boolean stall = z >= -2 && z <= 1 && Math.abs(x) >= 3 && Math.abs(x) <= 7;
						int expected = !stall ? 0 : x < 0 ? 1 : 2;
						require(shop == expected, "the map's stall at " + x + ", " + z + ": " + shop + ", not " + expected);
					}
				}
			} finally {
				fill(level, middle.offset(-9, 0, -4), middle.offset(9, 4, 4), Blocks.AIR.defaultBlockState());
			}
		});
	}

	private static void fill(ServerLevel level, BlockPos from, BlockPos to, BlockState state) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			level.setBlockAndUpdate(pos, state);
		}
	}

	/**
	 * The tablet alive in the hand: the week drawn on the model by itself, then a right-click brings it up on its side,
	 * and the mouse presses the buttons drawn on it.
	 */
	private void inHand(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runCommand("clear @a");
		// Over the village, looking at it, with nothing to click.
		server.runCommand("setblock 0 205 2590 minecraft:barrier");
		server.runCommand("tp @a 0.5 206 2590.5 0 25");
		context.waitTicks(20);
		server.runCommand("give @a fairtrade:union_tablet");
		for (int waited = 0; context.computeOnClient(mc -> TabletInHand.glance()) == null; waited++) {
			require(waited < 60, "the tablet in the hand was told nothing");
			context.waitTicks(1);
		}

		List<Integer> week = new ArrayList<>(WEEK);
		week.add(TODAY);
		require(context.computeOnClient(mc -> TabletInHand.glance()).history().equals(week), "the week on the tablet in the hand: " + TabletInHand.glance());
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_live_writing");
		context.waitTicks(40);
		context.takeScreenshot("fairtrade_live_held");

		context.getInput().pressKey(options -> options.keyUse);
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof UnionTabletScreen); waited++) {
			require(waited < 40, "the tablet in the hand didn't open");
			context.waitTicks(1);
		}

		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).inHand()), "the tablet isn't read in the hand");
		for (int i = 0; i < 3; i++) {
			context.takeScreenshot("fairtrade_live_rising");
			context.waitTicks(2);
		}

		context.waitTicks(12);
		context.takeScreenshot("fairtrade_live_drawing");
		this.raised(context);
		context.takeScreenshot("fairtrade_live_affairs");

		// The first button turns the page: it bends over the clip.
		this.press(context, 0);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showsVillagers()), "the button on the sheet didn't turn the page");
		for (int ms : new int[] {70, 130, 190, 270}) {
			context.runOnClient(mc -> {
				UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
				screen.skipAnimation();
				screen.freezeAt(FOLDING);
				screen.flip();
				screen.freezeAt(FOLDING + ms);
			});
			context.waitTicks(1);
			context.takeScreenshot("fairtrade_live_turning_" + ms);
		}

		// Turned over, the sheets stay thrown back over the clip, one for each page before; to the first page they come back.
		int[] thrown = new int[4];
		for (int page = 0; page < 4; page++) {
			int at = page;
			context.runOnClient(mc -> {
				UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
				screen.skipAnimation();
				screen.freezeAt(FOLDING + 4000 * (at + 1));
				screen.flip();
				screen.freezeAt(FOLDING + 4000 * (at + 1) + 2000);
			});
			context.waitTicks(1);
			thrown[page] = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).thrownBack());
		}

		// Without the map's module three pages here: no more sheets thrown back than pages before the last.
		int most = java.util.Arrays.stream(thrown).max().orElse(0);
		for (int page = 1; page < thrown.length; page++) {
			require(thrown[page] == thrown[page - 1] + 1 || thrown[page] == 0 && thrown[page - 1] == most,
				"the sheets thrown back, page by page: " + java.util.Arrays.toString(thrown));
		}

		require(most >= 2, "the sheets thrown back, page by page: " + java.util.Arrays.toString(thrown));
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			for (int i = 0; i < 4 && screen.thrownBack() != most; i++) {
				screen.flip();
				screen.skipAnimation();
			}
		});
		context.waitTicks(1);
		context.takeScreenshot("fairtrade_live_thrown_back");
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.skipAnimation();
			screen.freezeAt(FOLDING + 30000);
			screen.flip();
			screen.freezeAt(FOLDING + 30000 + 150);
		});
		context.waitTicks(1);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).returning()) >= 0.0, "the sheets don't come back");
		context.takeScreenshot("fairtrade_live_coming_back");

		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			while (!screen.showsVillagers()) {
				screen.flip();
			}
		});
		this.raised(context);
		context.takeScreenshot("fairtrade_live_villagers");

		// "More" in the middle: nearer, with the journal; a corner leans after the mouse.
		this.press(context, 1);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showsDetail()), "More on the sheet did nothing");
		for (int waited = 0; context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journalSize()) < 0; waited += 2) {
			require(waited < 100, "the journal didn't come");
			context.waitTicks(2);
		}

		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).freezeAt(FOLDING + 5000.0));
		this.raised(context);
		context.takeScreenshot("fairtrade_live_detail");

		// The mouse on the last point of the line: a bubble by it.
		int entries = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journalSize());
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).hover(entries - 1));
		this.raised(context);
		context.takeScreenshot("fairtrade_live_bubble");
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).hover(-1));

		// Under the moon it is as dark as everything.
		server.runCommand("time set 258000");
		context.waitTicks(20);
		this.press(context, 0);
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).freezeAt(FOLDING + 9000.0));
		this.raised(context);
		require(!context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showsDetail()), "Back on the sheet did nothing");
		context.takeScreenshot("fairtrade_live_night");

		// "Done" puts it down, and the week is on it again.
		this.press(context, 3);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "Done on the sheet did nothing");
		context.takeScreenshot("fairtrade_live_lowering");
		context.waitTicks(14);
		require(context.computeOnClient(mc -> HandAnimations.tabletRaised()) == 0.0, "the tablet stayed up");
		context.takeScreenshot("fairtrade_live_held_night");

		// In the other hand, by day.
		server.runCommand("time set 243000");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a weapon.offhand with fairtrade:union_tablet");
		context.waitTicks(60);
		context.takeScreenshot("fairtrade_live_left_held");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(8);
		context.takeScreenshot("fairtrade_live_left_rising");
		context.waitTicks(20);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof UnionTabletScreen tablet && tablet.inHand()), "the tablet in the other hand isn't read there");
		this.raised(context);
		context.takeScreenshot("fairtrade_live_left_affairs");

		// Taken away, its pages close.
		server.runCommand("clear @a");
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the pages stayed without the tablet");
	}

	/** A tablet in the hand with these modules, the lamp full. */
	private static void hold(TestServerContext server, TabletModule... modules) {
		server.runOnServer(s -> {
			ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
			for (TabletModule module : modules) {
				require(TabletModules.putOn(tablet, FairTradeContent.tabletModule(module)), module + " didn't go on");
			}

			TabletModules.feed(tablet, new ItemStack(Items.REDSTONE, 64));
			player(s).setItemInHand(InteractionHand.MAIN_HAND, tablet);
		});
	}

	/**
	 * The modules screen (key U): the tablet comes up with the sockets round it; a module from the inventory goes on, a
	 * second lamp takes the first one's place, redstone feeds the lamp, a module comes off into the inventory. Then the
	 * picture of the tablet drawn in the third person.
	 */
	private void modulesScreen(ClientGameTestContext context, TestServerContext server) {
		// Where the compass part left the player, on its barrier, out of harm's way.
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a 0.5 206 2760.5 180 25");
		hold(server, TabletModule.GLOW_LAMP, TabletModule.BELL, TabletModule.COMPASS);
		server.runOnServer(s -> {
			Inventory inventory = player(s).getInventory();
			for (int slot = 1; slot < inventory.getContainerSize(); slot++) {
				inventory.setItem(slot, ItemStack.EMPTY);
			}

			inventory.setItem(3, FairTradeContent.tabletModule(TabletModule.CLIP));
			inventory.setItem(4, FairTradeContent.tabletModule(TabletModule.STAMP));
			inventory.setItem(5, FairTradeContent.tabletModule(TabletModule.LAMP));
			inventory.setItem(6, new ItemStack(Items.REDSTONE, 5));
			inventory.setItem(12, FairTradeContent.tabletModule(TabletModule.MAP));
		});
		context.waitTicks(10);
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.TABLET_MODULES));
		// On its way up the tablet is alone: the panels come once it is up, not a picture of it first.
		context.waitTicks(4);
		context.takeScreenshot("fairtrade_modules_screen_rising");
		context.waitTicks(36);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof TabletModulesScreen), "the modules screen did not open: "
			+ context.computeOnClient(mc -> mc.gui.screen() + ", key " + GhostKeys.mapping(GhostKeys.Key.TABLET_MODULES) + ", hurt " + mc.player.hurtTime));
		require(context.computeOnClient(mc -> HandAnimations.tabletRaised()) >= 0.98, "the tablet did not come up for its modules");
		context.takeScreenshot("fairtrade_modules_screen");

		// With the mouse, as a player does: a click on the clip in the strip puts it on.
		click(context, mc -> ((TabletModulesScreen) mc.gui.screen()).slotCenter(3));
		require(server.computeOnServer(s -> TabletModules.has(player(s).getMainHandItem(), TabletModule.CLIP)), "a click on the clip did not put it on");
		fit(context, true, 5);
		require(server.computeOnServer(s -> TabletModules.has(player(s).getMainHandItem(), TabletModule.LAMP)
			&& !TabletModules.has(player(s).getMainHandItem(), TabletModule.GLOW_LAMP)
			&& player(s).getInventory().countItem(FairTradeContent.tabletModule(TabletModule.GLOW_LAMP).getItem()) == 1), "the lamp did not take the glowstone lamp's place");
		int before = server.computeOnServer(s -> TabletModules.charge(player(s).getMainHandItem()));
		fit(context, true, 6);
		require(server.computeOnServer(s -> TabletModules.charge(player(s).getMainHandItem())) > before, "the redstone did not feed the lamp");
		click(context, mc -> ((TabletModulesScreen) mc.gui.screen()).socketCenter(TabletModule.BELL));
		require(server.computeOnServer(s -> !TabletModules.has(player(s).getMainHandItem(), TabletModule.BELL)
			&& player(s).getInventory().countItem(FairTradeContent.tabletModule(TabletModule.BELL).getItem()) == 1), "a click on the bell's socket did not take it off");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_modules_screen_after");
		double[] cursor = context.computeOnClient(mc -> {
			int[] at = ((TabletModulesScreen) mc.gui.screen()).socketCenter(TabletModule.LAMP);
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {at[0] * scale, at[1] * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_modules_screen_hover");

		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_modules_screen_flat");

		// All seven on: the antenna stands from its corner, the map lies rolled on the frame.
		server.runOnServer(s -> {
			ItemStack tablet = player(s).getMainHandItem();
			for (TabletModule module : List.of(TabletModule.MAP, TabletModule.LINK, TabletModule.BELL, TabletModule.STAMP)) {
				if (!TabletModules.on(tablet).contains(module)) {
					require(TabletModules.putOn(tablet, FairTradeContent.tabletModule(module)), module + " didn't go on");
				}
			}
		});
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_modules_screen_full_flat");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_modules_screen_full");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runCommand("gamemode survival @a");
		context.waitTicks(10);
	}

	private static void click(ClientGameTestContext context, java.util.function.Function<net.minecraft.client.Minecraft, int[]> where) {
		double[] cursor = context.computeOnClient(mc -> {
			int[] at = where.apply(mc);
			require(at != null, "nothing to click on the modules screen");
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {(at[0] + 0.5) * scale, (at[1] + 0.5) * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(6);
	}

	private static void fit(ClientGameTestContext context, boolean put, int which) {
		context.runOnClient(mc -> ((TabletModulesScreen) mc.gui.screen()).fit(put, which));
		context.waitTicks(5);
	}

	/** The modules: the lamps in a room without light, the map's page, the compass far from the village, the bell. */
	private void modules(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill -3 209 2586 3 214 2594 minecraft:stone hollow");
		server.runCommand("tp @a 0.5 210 2590.5 0 10");
		hold(server);
		context.waitTicks(60);
		context.takeScreenshot("fairtrade_module_dark");
		hold(server, TabletModule.GLOW_LAMP);
		context.waitTicks(40);
		context.takeScreenshot("fairtrade_module_glow_lamp");

		hold(server, TabletModule.LAMP);
		int full = server.computeOnServer(s -> TabletModules.charge(player(s).getMainHandItem()));
		require(full == ConfigManager.get().rallies.tabletLampDust * ConfigManager.get().rallies.tabletLampMinutes * 60, "the lamp isn't full: " + full);
		context.waitTicks(TabletModules.BURN_SECONDS * 20 + 20);
		context.takeScreenshot("fairtrade_module_lamp");
		int left = server.computeOnServer(s -> TabletModules.charge(player(s).getMainHandItem()));
		require(left < full && left >= full - 3 * TabletModules.BURN_SECONDS, "the lamp in the dark burned " + (full - left) + " seconds");
		this.use(context);
		this.raised(context);
		context.takeScreenshot("fairtrade_module_lamp_raised");
		context.runOnClient(mc -> mc.gui.setScreen(null));

		// By day over the village: the lamp is spared, all of them are on the board, and the map's page is there.
		server.runCommand("fill -3 209 2586 3 214 2594 minecraft:air");
		server.runCommand("tp @a 0.5 206 2590.5 0 25");
		hold(server, TabletModule.LAMP, TabletModule.BELL, TabletModule.COMPASS, TabletModule.MAP, TabletModule.CLIP, TabletModule.STAMP);
		context.waitTicks(TabletModules.BURN_SECONDS * 20 + 20);
		require(server.computeOnServer(s -> TabletModules.charge(player(s).getMainHandItem())) == full, "the lamp burned by day");
		require(context.computeOnClient(mc -> TabletInHand.glance()).compass().filter(BELL::equals).isPresent(), "the compass: " + TabletInHand.glance());
		context.takeScreenshot("fairtrade_module_all");
		server.runCommand("tp @a 0.5 206 2590.5 90 25");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_module_compass_aside");
		// One of them only on its way to its workstation, as one kept in a boat stays: its shop is on the map all the same.
		UUID wayward = server.computeOnServer(s -> {
			Villager villager = Union.villagersOf(s.overworld(), BELL).stream()
				.filter(v -> v.getBrain().getMemory(MemoryModuleType.JOB_SITE).isPresent()).findFirst().orElseThrow();
			villager.getBrain().setMemory(MemoryModuleType.POTENTIAL_JOB_SITE, villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElseThrow());
			villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
			villager.setNoAi(true);
			return villager.getUUID();
		});
		this.use(context);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).data().places().size()) == 5, "the map's shops: "
			+ context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).data().places()));
		server.runOnServer(s -> {
			Villager villager = (Villager) s.overworld().getEntity(wayward);
			villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, villager.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).orElseThrow());
			villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
			villager.setNoAi(false);
		});
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			for (int i = 0; i < 4 && !screen.showsMap(); i++) {
				screen.flip();
			}

			require(screen.showsMap(), "no page with the map");
		});
		this.raised(context);
		context.takeScreenshot("fairtrade_module_map");
		// A shop's house outlined as the mouse is on its sign; a right click brings the map nearer there.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).pinMapShop(1));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_module_map_hover");
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).clickMap(0.5, 0.5)) == 2, "the map didn't come nearer");
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).pinMapShop(-1));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_module_map_near");
		// Put down on the map, the tablet in the hand keeps showing it, round the player.
		context.runOnClient(mc -> mc.gui.setScreen(null));
		require(context.computeOnClient(mc -> TabletInHand.putDownOnMap()), "the tablet put down on its map forgot it");
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_module_map_held");

		// Seen from aside, a player reading the tablet holds it up before the face; the server checks what it is told.
		context.runOnClient(mc -> {
			BusyPoses.pin(BusyPlayers.Busy.TABLET);
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		});
		context.waitTicks(10);
		require(server.computeOnServer(s -> BusyPlayers.of(player(s))) == BusyPlayers.Busy.TABLET, "the server didn't hear the tablet was up");
		context.takeScreenshot("fairtrade_busy_tablet");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_busy_tablet_back");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.runOnClient(mc -> BusyPoses.pin(BusyPlayers.Busy.LEDGER));
		context.waitTicks(10);
		require(server.computeOnServer(s -> BusyPlayers.of(player(s))) == BusyPlayers.Busy.NONE, "the server believed a ledger read without one");
		context.runOnClient(mc -> BusyPoses.pin(BusyPlayers.Busy.FIR));
		context.waitTicks(10);
		require(server.computeOnServer(s -> BusyPlayers.of(player(s))) == BusyPlayers.Busy.NONE, "the server believed a fir dressed far from any");
		context.takeScreenshot("fairtrade_busy_fir");
		context.runOnClient(mc -> {
			BusyPoses.pin(null);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		});
		context.waitTicks(5);

		// The bell hangs towards the ground: along the frame held up, with the eyes down, and under the board read on its side.
		server.runCommand("tp @a 0.5 206 2590.5 0 25");
		this.bellHangs(context, "fairtrade_module_bell_held", 10.0);
		server.runCommand("tp @a 0.5 206 2590.5 0 75");
		this.bellHangs(context, "fairtrade_module_bell_down", 10.0);
		server.runCommand("tp @a 0.5 206 2590.5 0 25");
		this.use(context);
		this.raised(context);
		this.bellHangs(context, "fairtrade_module_bell_raised", 10.0);
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(20);

		// The village got worse: the bell on the tablet rings (its line is over the hotbar).
		for (int points : new int[] {0, 20}) {
			server.runOnServer(s -> {
				UnionState.Grievance g = this.state(s).grievance(player(s).getUUID());
				Union.STATE.set((BellBlockEntity) s.overworld().getBlockEntity(BELL), this.state(s).withGrievance(player(s).getUUID(),
					new UnionState.Grievance(g.name(), points, g.reasons(), g.lastDay(), g.ignored(), g.boycottUntil(), g.golemDay(), g.causes(),
						g.prisoners(), g.wrecked())));
			});
			if (points == 0) {
				context.waitTicks(25);
			} else {
				for (int wait = 0; wait < 45 && context.computeOnClient(mc -> TabletInHand.swing()) == 0; wait++) {
					context.waitTicks(1);
				}
				require(context.computeOnClient(mc -> TabletInHand.swing()) != 0, "the tablet bell did not swing on the alert");
				double most = 0.0;
				for (int tick = 0; tick < 20; tick++) {
					most = Math.max(most, context.computeOnClient(mc -> TabletBell.tilt(mc.player.getMainArm())));
					context.waitTicks(1);
				}

				require(most > 15.0, "the tablet's bell was not knocked on the alert: " + most);
			}
		}

		context.takeScreenshot("fairtrade_module_bell");

		// Far from every bell: the compass knows the way to a village that knows the player.
		server.runCommand("forceload add 0 2760");
		context.waitTicks(20);
		server.runCommand("setblock 0 205 2760 minecraft:barrier");
		server.runCommand("tp @a 0.5 206 2760.5 180 10");
		context.waitTicks(60);
		UnionGlancePayload far = context.computeOnClient(mc -> TabletInHand.glance());
		require(context.computeOnClient(mc -> TabletInHand.swing()) == 0, "the tablet bell kept swinging");
		require(far.blank() && far.compass().isPresent(), "the compass far off: " + far);
		context.takeScreenshot("fairtrade_module_compass_far");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "a tablet far from every bell opened");
		context.takeScreenshot("fairtrade_module_compass_way");

		// The antenna: a tablet read at the village hears its bell from 160 blocks off, and opens on it.
		server.runOnServer(s -> {
			ItemStack tablet = player(s).getMainHandItem();
			require(TabletModules.putOn(tablet, FairTradeContent.tabletModule(TabletModule.LINK)), "the antenna didn't go on");
			TabletModules.link(tablet, s.overworld(), BELL);
		});
		context.waitTicks(40);
		UnionGlancePayload heard = context.computeOnClient(mc -> TabletInHand.glance());
		require(!heard.blank(), "the antenna did not hear the village's bell from afar: " + heard);
		context.takeScreenshot("fairtrade_module_antenna");
		require(BELL.equals(server.computeOnServer(s -> UnionTablet.readsBell(player(s)))), "the antenna's tablet doesn't read the village's bell");
		// A village far away is heard from what the level keeps, its chunk not loaded for it every second.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos away = new BlockPos(96000, 64, 96000);
			require(!level.isLoaded(away), "the far spot was loaded before the test");
			require(Union.heard(level, away) != null, "a far village is not heard");
			VillageTrust.heard(level, away, player(s));
			require(!level.isLoaded(away), "hearing a far village loaded its chunk");
		});
		context.waitTicks(20);
		use(context);
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_module_antenna_open");
		context.runOnClient(mc -> mc.gui.setScreen(null));
	}

	private void use(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyUse);
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof UnionTabletScreen); waited++) {
			require(waited < 40, "the tablet in the hand didn't open");
			context.waitTicks(1);
		}
	}

	/** The bell module settles and hangs within this many degrees of straight down. */
	private void bellHangs(ClientGameTestContext context, String screenshot, double most) {
		context.waitTicks(70);
		double tilt = context.computeOnClient(mc -> TabletBell.tilt(mc.player.getMainArm()));
		FairTrade.LOGGER.info("[fairtrade] {}: the tablet's bell hangs {} degrees from straight down", screenshot, Math.round(tilt));
		context.takeScreenshot(screenshot);
		require(tilt >= 0.0 && tilt < most, "the tablet's bell doesn't hang down (" + screenshot + "): " + tilt);
	}

	/** Draws the page in full and lets the tablet come to rest. */
	private void raised(ClientGameTestContext context) {
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).skipAnimation());
		context.waitTicks(12);
	}

	/** The mouse on a button drawn on the sheet in the hand, wherever on the screen that is, and a click. */
	private void press(ClientGameTestContext context, int button) {
		for (int i = 0; i < 3; i++) {
			// The tablet leans after the mouse: find it again.
			double[] at = context.computeOnClient(mc -> {
				double[] on = ((UnionTabletScreen) mc.gui.screen()).button(button);
				double[] seen = TabletInHand.onScreen(on[0], on[1]);
				double scale = mc.getWindow().getGuiScale();
				return new double[] {seen[0] * scale, seen[1] * scale};
			});
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTicks(8);
		}

		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
	}

	private void build(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, CENTER, 14, true);
			level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(BLAST_FURNACE, Blocks.BLAST_FURNACE.defaultBlockState());
			level.setBlockAndUpdate(FLETCHING_TABLE, Blocks.FLETCHING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState());
			level.setBlockAndUpdate(BARREL, Blocks.BARREL.defaultBlockState());
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(CELL.relative(side), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(CELL.relative(side).above(), Blocks.GLASS.defaultBlockState());
			}

			level.setBlockAndUpdate(CELL.above(2), Blocks.GLASS.defaultBlockState());
		});
		server.runCommand("tp @a 0 200 2597");
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			// The librarian lives (the union looks at a villager in its own ticks): the player hits it below.
			Villager librarian = this.villager(level, LECTERN.east(), VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
			tired(librarian, 22.0, false);
			this.librarianId = librarian.getUUID();
			tired(this.villager(level, BLAST_FURNACE.west(), VillagerProfession.ARMORER, BLAST_FURNACE, PoiTypes.ARMORER, true), 50.0, false);
			tired(this.villager(level, CELL, VillagerProfession.WEAPONSMITH, GRINDSTONE, PoiTypes.WEAPONSMITH, true), 30.0, false);
			tired(this.villager(level, FLETCHING_TABLE.east(), VillagerProfession.FLETCHER, FLETCHING_TABLE, PoiTypes.FLETCHER, true), FatigueMath.MAX,
				true);

			Villager fisherman = this.villager(level, BOAT, VillagerProfession.FISHERMAN, BARREL, PoiTypes.FISHERMAN, true);
			Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
			require(boat != null, "boat not created");
			boat.snapTo(BOAT.getX() + 0.5, BOAT.getY(), BOAT.getZ() + 0.5);
			level.addFreshEntity(boat);
			fisherman.startRiding(boat, true, true);
			require(fisherman.isPassenger(), "the fisherman didn't get in the boat");

			Villager child = EntityTypes.VILLAGER.create(level, EntitySpawnReason.BREEDING);
			require(child != null, "child not created");
			child.setAge(AgeableMob.BABY_START_AGE);
			child.snapTo(CENTER.getX() + 3.5, CENTER.getY(), CENTER.getZ() + 3.5);
			child.setNoAi(true);
			level.addFreshEntity(child);
			child.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		});
		context.waitTicks(20);
	}

	/** A villager of the bell's village at its job site; standing still without its AI. */
	private Villager villager(ServerLevel level, BlockPos at, ResourceKey<VillagerProfession> profession, BlockPos jobSite, ResourceKey<PoiType> poi,
		boolean noAi) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, jobSite, poi, noAi);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}

	private static void tired(Villager villager, double fatigue, boolean sick) {
		Laws.setFatigue(villager, new FatigueState(fatigue, sick, sick ? ConfigManager.get().laws.sickLeaveHours : 0.0));
	}

	/**
	 * What the village holds against the player now (by cause, before the hit), what it held at the end of each day of
	 * the week, and the journal of that week: a fisherman in a boat, the weaponsmith in its cell twice, the fletcher
	 * worked into sick leave, the grudge fading on the quiet days.
	 */
	private void grievance(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			UnionState state = Union.at(level, BELL);
			require(state != null && level.getBlockEntity(BELL) instanceof BellBlockEntity, "no bell");
			long today = state.day();
			require(today >= GrievanceHistory.DAYS, "the world is too young for a week on the board: day " + today);
			UnionState.Grievance grievance = new UnionState.Grievance(player.getScoreboardName(), TODAY - 1,
				Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.OVERWORK), today, 0, 0L, -1L,
				Map.of(UnionState.Cause.CELLS, 6, UnionState.Cause.BOATS, 2, UnionState.Cause.OVERWORK, 3));
			GrievanceHistory history = GrievanceHistory.of(today - 1, List.of(0, WEEK.get(0), WEEK.get(1), WEEK.get(2), WEEK.get(3), WEEK.get(4),
				WEEK.get(5)));
			UnionJournal journal = UnionJournal.EMPTY
				.add(UnionJournal.Entry.of(today - 5, 5000, UnionJournal.Kind.BOATS, "minecraft:fisherman", 2, 2))
				.add(UnionJournal.Entry.of(today - 4, 0, UnionJournal.Kind.DECAY, "", -1, 1))
				.add(UnionJournal.Entry.of(today - 4, 7000, UnionJournal.Kind.CELLS, "minecraft:weaponsmith", 3, 4))
				.add(UnionJournal.Entry.of(today - 3, 0, UnionJournal.Kind.DECAY, "", -1, 3))
				.add(UnionJournal.Entry.of(today - 3, 4000, UnionJournal.Kind.CELLS, "minecraft:weaponsmith", 3, 6))
				.add(UnionJournal.Entry.of(today - 3, 9000, UnionJournal.Kind.OVERWORK, "minecraft:fletcher", 3, 9))
				.add(UnionJournal.Entry.of(today - 2, 0, UnionJournal.Kind.DECAY, "", -1, 8))
				.add(UnionJournal.Entry.of(today - 1, 0, UnionJournal.Kind.DECAY, "", -1, 7))
				.add(UnionJournal.Entry.of(today, 0, UnionJournal.Kind.DECAY, "", -1, 6));
			UnionState changed = state.withGrievance(player.getUUID(), grievance).withHistory(Map.of(player.getUUID(), history))
				.withJournal(Map.of(player.getUUID(), journal));
			Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), changed);
		});
	}

	/** The player hits the librarian: a point held against them, written in the journal; hit again the same day, nothing more. */
	private void hit(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> player(s).attack(Arena.villager(s, this.librarianId)));
		for (int waited = 0; server.computeOnServer(s -> this.state(s).grievance(player(s).getUUID()).points()) < TODAY; waited += 5) {
			require(waited < 100, "hitting a villager wasn't held against the player");
			context.waitTicks(5);
		}

		server.runOnServer(s -> player(s).attack(Arena.villager(s, this.librarianId)));
		context.waitTicks(60);
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			UUID player = player(s).getUUID();
			require(state.grievance(player).points() == TODAY, "a second hit the same day was held against the player: " + state.grievance(player));
			require(state.grievance(player).causes().getOrDefault(UnionState.Cause.HIT, 0) == 1, "the hit isn't its own cause");
			UnionJournal.Entry last = state.journalOf(player).last();
			require(last.kind() == UnionJournal.Kind.HIT && last.count() == 1 && last.who().equals("minecraft:librarian") && last.after() == TODAY,
				"the hit isn't in the journal as it was: " + last);
		});
	}

	private UnionState state(MinecraftServer server) {
		UnionState state = Union.at(server.overworld(), BELL);
		require(state != null, "no bell");
		return state;
	}

	/** The tablet used by the bell: the board half drawn, "My affairs" drawn, "Villagers" drawn. */
	private void board(ClientGameTestContext context, TestServerContext server, String suffix, boolean exact) {
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Item tablet = FairTradeContent.unionTablet();
			require(tablet != null, "the union tablet isn't registered");
			player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() - 3.0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tablet));
			require(GameEvents.useItem(player, s.overworld(), InteractionHand.MAIN_HAND).consumesAction(), "using the tablet did nothing");
		});
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof UnionTabletScreen); waited += 2) {
			require(waited < 100, "the union tablet didn't open");
			context.waitTicks(2);
		}

		UnionTabletPayload data = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).data());
		require(data.exact() == exact, "the board's numbers don't follow the game mode: exact " + data.exact());
		List<Integer> week = new ArrayList<>(WEEK);
		week.add(TODAY);
		require(data.history().equals(week), "the board's week isn't the grievance's: " + data.history());
		require(data.causes().get(UnionState.Cause.CELLS.ordinal()) > 0 && data.causes().get(UnionState.Cause.BOATS.ordinal()) > 0,
			"the board doesn't have the causes: " + data.causes());
		long locked = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.LOCKED_UP)).count();
		long boat = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.IN_BOAT)).count();
		long sick = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.SICK)).count();
		// Five professions, each with its sign by the head: librarian, armorer, weaponsmith, fletcher, fisherman.
		long professions = data.villagers().stream().map(UnionTabletPayload.Resident::profession).filter(id -> id.startsWith("minecraft:")).distinct().count();
		require(professions == 5, "the board doesn't know the villagers' professions: " + data.villagers());
		require(data.villagers().size() == 6 && locked == 1 && boat == 1 && sick == 1,
			"the board's villagers aren't the village's: " + data.villagers().size() + " villagers, " + locked + " locked up, " + boat + " in a boat, " + sick
				+ " sick");

		// Half way through the drawing.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).freezeAt(ChalkSchedule.SLIDE_MS + ChalkSchedule.DRAW_MS / 2.0));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).animating()), "the board isn't being drawn half way through");
		context.takeScreenshot("fairtrade_tablet_drawing" + suffix);

		// Drawn: a click shows it all at once.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).skipAnimation());
		context.waitTicks(2);
		require(context.computeOnClient(mc -> !((UnionTabletScreen) mc.gui.screen()).animating()), "skipping didn't finish the drawing");
		context.takeScreenshot("fairtrade_tablet_affairs" + suffix);

		// The other page is drawn anew, the board stays.
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			// Half way through the page folding up over the clip.
			screen.freezeAt(FOLDING);
			screen.flip();
			require(screen.showsVillagers() && screen.animating(), "the villagers' page isn't drawn anew");
			screen.freezeAt(FOLDING + 120.0);
		});
		context.waitTicks(1);
		context.takeScreenshot("fairtrade_tablet_folding" + suffix);
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).skipAnimation());
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_villagers" + suffix);

		// "Villages": this one first, then the other that knows the player, with how far it is.
		List<UnionTabletPayload.Known> villages = data.villages();
		require(villages.size() == 2 && villages.getFirst().here() && villages.getFirst().step().equals(TrustMath.Step.STRANGER.key()),
			"the board's villages: " + villages);
		UnionTabletPayload.Known other = villages.getLast();
		require(other.distance() >= 39 && other.distance() <= 42 && other.step().equals(TrustMath.Step.ACQUAINTANCE.key()),
			"the other village on the board: " + other);
		require(exact ? other.trust() == (int) OTHER_DEEDS && other.nextAt() == (int) ConfigManager.get().trust.math().regularAt()
			: other.trust() == 0 && other.nextAt() == 0, "the numbers don't follow the game mode: " + other);
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.flip();
			require(screen.showsVillages() && screen.animating(), "the villages' page isn't drawn anew");
			screen.skipAnimation();
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_villages" + suffix);

		// "More": the board grows, the journal comes from the server and is drawn on it.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showDetail());
		for (int waited = 0; context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journalSize()) < 0; waited += 2) {
			require(waited < 100, "the journal didn't come");
			context.waitTicks(2);
		}

		UnionJournalPayload journal = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journal());
		require(journal != null && journal.exact() == exact && journal.points() == TODAY, "the journal isn't the village's: " + journal);
		List<UnionJournal.Entry> entries = journal.journal();
		server.runOnServer(s -> AdvancementsTest.require(player(s), FairTradeAdvancements.UNION_TABLET, FairTradeAdvancements.FINE_PRINT));
		require(entries.size() == 10 && entries.getLast().kind() == UnionJournal.Kind.HIT, "the journal isn't the week's: " + entries);
		require(journal.entries().getLast().text().getString().contains(Component.translatable("fairtrade.journal.who.librarian.whom").getString()),
			"the hit's line doesn't name the librarian: " + journal.entries().getLast().text().getString());
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			require(screen.showsDetail() && screen.animating(), "the detail page isn't drawn anew");
			screen.skipAnimation();
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_detail" + suffix);

		// The mouse on the hit's point: a bubble says what it was and what it cost.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).hover(entries.size() - 1));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_bubble" + suffix);
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.hover(-1);
			screen.back();
			require(!screen.showsDetail(), "back didn't bring the short page back");
			mc.gui.setScreen(null);
		});
	}
}
