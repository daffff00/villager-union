package com.vvvlg.fairtrade.neoforge.smoketest;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.Garlands;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerInHand;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.client.speech.VoiceScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.client.winter.FirScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.CalendarBlock;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.FirBlock;
import com.vvvlg.fairtrade.content.Firs;
import com.vvvlg.fairtrade.content.MarketBoardBlock;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.content.StockingBlock;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.content.ShowcaseBlockEntity;
import com.vvvlg.fairtrade.content.ShowcaseTrade;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.holiday.HolidayGarlands;
import com.vvvlg.fairtrade.laws.CrackedBell;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.network.GarlandsPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * The client half of the smoke test (`runClient -Pfairtrade.smoke=client`, in a copy of the world the server half
 * made): the client mixins apply, a trade brings the status badge over the trading screen, a showcase gets the
 * librarian's goods, the market board and the settings screen open from the server's payloads. Takes screenshots,
 * prints "SMOKE PASSED" or "SMOKE FAILED" and quits.
 */
@Mod(value = "fairtrade_smoketest", dist = Dist.CLIENT)
public final class SmokeTestClient {
	private static final Logger LOG = LoggerFactory.getLogger("fairtrade-smoke");
	private static final BlockPos BASE = new BlockPos(0, 250, 0);
	private static final BlockPos BOARD = BASE.offset(-3, 0, -3);
	/** In front of the villager, to the player's left. */
	private static final BlockPos SHOWCASE = BASE.offset(-1, 0, -1);

	private final List<String> failures = new ArrayList<>();
	private int ticksInWorld;
	private boolean done;

	public SmokeTestClient() {
		if ("client".equals(System.getProperty("fairtrade.smoke"))) {
			NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> this.tick(Minecraft.getInstance()));
		}
	}

	private void tick(Minecraft minecraft) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (this.done || minecraft.player == null || server == null) {
			return;
		}

		try {
			switch (++this.ticksInWorld) {
				// A window without focus would pause the game, and the server with it.
				case 1 -> minecraft.options.pauseOnLostFocus = false;
				case 30 -> server.execute(() -> {
					// Working hours, and a showcase in front of the librarian: it shows what the librarian sells.
					ServerLevel level = server.overworld();
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 5000");
					BlockState counter = FairTradeContent.showcase().defaultBlockState().setValue(ShowcaseBlock.FACING, Direction.NORTH);
					level.setBlockAndUpdate(SHOWCASE, counter);
					if (level.getBlockEntity(SHOWCASE) instanceof ShowcaseBlockEntity showcase) {
						Showcases.update(level, SHOWCASE, counter, showcase, ConfigManager.get());
					}
				});
				case 40 -> {
					MixinEnvironment.getCurrentEnvironment().audit();
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						ServerLevel level = server.overworld();
						player.teleportTo(level, BASE.getX() + 0.5, BASE.getY(), BASE.getZ() - 2.5, Set.of(), 0.0F, 20.0F, true);
						Villager villager = level.getEntitiesOfClass(Villager.class, new AABB(BASE).inflate(8)).getFirst();
						villager.mobInteract(player, InteractionHand.MAIN_HAND);
					});
				}
				case 80 -> {
					TraderStatusPayload badge = TradeStatusBadge.current();
					this.check(minecraft.gui.screen() instanceof MerchantScreen, "the trading screen opened: " + minecraft.gui.screen());
					this.check(badge != null, "the status badge arrived: " + badge);
					this.screenshot(minecraft, "smoke_trade");
					minecraft.gui.setScreen(null);
				}
				case 85 -> {
					this.check(minecraft.level != null && minecraft.level.getBlockEntity(SHOWCASE) instanceof ShowcaseBlockEntity showcase
						&& !showcase.shown().getFirst().isEmpty(), "the showcase came to the client with the librarian's goods");
					this.screenshot(minecraft, "smoke_showcase");
				}
				case 90 -> {
					minecraft.gui.setScreen(null);
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						server.overworld().setBlockAndUpdate(BOARD, BuiltInRegistries.BLOCK.getValue(FairTrade.id("market_board")).defaultBlockState());
						MarketBoard.open(player, BOARD);
					});
				}
				case 130 -> {
					this.check(minecraft.gui.screen() instanceof MarketBoardScreen board && board.market().isPresent(),
						"the market board opened with the warehouse: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_board");
					minecraft.gui.setScreen(null);
					server.execute(() -> server.getCommands().performPrefixedCommand(
						server.getPlayerList().getPlayers().getFirst().createCommandSourceStack(), "fairtrade config"));
				}
				case 170 -> {
					this.check(minecraft.gui.screen() instanceof ConfigScreen, "/fairtrade config opened the settings: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_config");
				}
				case 180 -> {
					minecraft.gui.setScreen(null);
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						Platform.INSTANCE.send(player, LedgerCatalog.book(player, ""));
					});
				}
				case 210 -> {
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen, "the ledger book opened: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_ledger");
					if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
						book.openProfession(Identifier.withDefaultNamespace("librarian"));
					}
				}
				case 225 -> {
					this.screenshot(minecraft, "smoke_ledger_librarian");
					// The blueprint's blocks come back from the server: both ways of the network work.
					if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
						book.openBlueprint(FairTrade.id("demo_library"));
					}
				}
				case 255 -> {
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen book && book.plan(FairTrade.id("demo_library")) != null,
						"the demo library blueprint's blocks came to the book");
					this.screenshot(minecraft, "smoke_ledger_blueprint");
					// The ghost in the world, drawn through NeoForge's custom geometry event.
					if (minecraft.gui.screen() instanceof LedgerBookScreen book && book.showInWorld() && minecraft.player != null) {
						// In front of the player, beyond the villager.
						BlockPos ahead = minecraft.player.blockPosition().relative(minecraft.player.getDirection(), 9);
						BlueprintGhost.current().placeAt(ahead.offset(-3, 0, -3), Rotation.NONE);
					}
				}
				case 270 -> {
					BlueprintGhost ghost = BlueprintGhost.current();
					this.check(ghost != null && ghost.total() > 100 && !ghost.following(), "the blueprint's ghost stands in the world: "
						+ (ghost != null ? ghost.done() + " of " + ghost.total() : "none"));
					this.screenshot(minecraft, "smoke_ghost");
					BlueprintGhost.hide();
				}
				case 274 -> minecraft.gui.setScreen(new VoiceScreen());
				case 281 -> {
					// The voice window with its two villagers drawn (1.21.1 draws them its own way).
					this.check(minecraft.gui.screen() instanceof VoiceScreen, "the voice window opened: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_voice");
					minecraft.gui.setScreen(null);
				}
				case 285 -> server.execute(() -> this.models(server));
				case 320 -> {
					this.check(minecraft.level != null && minecraft.player != null && Garlands.pieces(minecraft.level, minecraft.player.position()).size() == 5,
						"the garlands came to the client");
					// The calendars, the boards, the garlands and the ledger in the hand.
					this.screenshot(minecraft, "smoke_models");
				}
				case 325 -> {
					// The union tablet's paper, a page half folded over the clip (1.21.1 draws and cuts it its own way).
					UnionTabletScreen tablet = new UnionTabletScreen(new UnionTabletPayload(BASE, Component.literal("Smoke"), true, List.of(0, 2, 3, 6, 5, 4, 4),
						List.of(3, 8), List.of(2, 1, 1), List.of(Component.literal("A note")), List.of(new UnionTabletPayload.Resident(Component.literal("Librarian"), 40, 0,
						"minecraft:librarian")), List.of(), List.of(new UnionTabletPayload.Place(-9, 4, "minecraft:librarian"), new UnionTabletPayload.Place(12, -7, "minecraft:armorer"))));
					minecraft.gui.setScreen(tablet);
					tablet.skipAnimation();
					tablet.freezeAt(10000.0);
					tablet.flip();
					tablet.freezeAt(10120.0);
				}
				case 330 -> {
					this.screenshot(minecraft, "smoke_tablet_folding");
					if (minecraft.gui.screen() instanceof UnionTabletScreen tablet) {
						tablet.flip();
						tablet.skipAnimation();
					}
				}
				case 335 -> {
					this.check(minecraft.gui.screen() instanceof UnionTabletScreen, "the union tablet's paper stayed open: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_tablet");
				}
				case 336 -> {
					if (minecraft.gui.screen() instanceof UnionTabletScreen tablet) {
						for (int i = 0; i < 4 && !tablet.showsMap(); i++) {
							tablet.flip();
						}

						this.check(tablet.showsMap(), "the map module's page is on the tablet");
						tablet.skipAnimation();
					}
				}
				case 338 -> {
					this.screenshot(minecraft, "smoke_tablet_map");
					minecraft.gui.setScreen(null);
				}
				case 340 -> server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
					"item replace entity @a weapon.mainhand with fairtrade:union_tablet"));
				case 400 -> {
					// Alive in the hand, then before the eyes (1.21.1: a picture, then its screen).
					this.screenshot(minecraft, "smoke_tablet_held");
					minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
				}
				case 440 -> {
					this.check(minecraft.gui.screen() instanceof UnionTabletScreen tablet && tablet.inHand(), "the union tablet is read in the hand");
					if (minecraft.gui.screen() instanceof UnionTabletScreen tablet) {
						tablet.skipAnimation();
					}
				}
				case 445 -> {
					this.screenshot(minecraft, "smoke_tablet_read");
					minecraft.gui.setScreen(null);
				}
				case 450 -> server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
					"item replace entity @a weapon.mainhand with fairtrade:ledger"));
				case 470 -> {
					// Opened from the hand, the ledger opens there and comes up before the eyes; first the book alone.
					LedgerBookScreen.onlyBook(true);
					minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
				}
				case 510 -> {
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen && LedgerInHand.raised() >= 1.0,
						"the ledger came up before the eyes: " + minecraft.gui.screen() + ", " + LedgerInHand.raised());
					this.screenshot(minecraft, "smoke_ledger_raised");
					LedgerBookScreen.onlyBook(false);
				}
				case 513 -> {
					// The spread is printed on the pages of the book in the hand.
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen book && book.printed(), "the spread is printed on the raised ledger");
					this.screenshot(minecraft, "smoke_ledger_raised_spread");
					if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
						book.openBlueprint(FairTrade.id("demo_library"));
					}
				}
				case 535 -> this.screenshot(minecraft, "smoke_ledger_raised_blueprint");
				case 540 -> {
					// The plan of the layer on the open ledger in the hand, while the ghost stands.
					if (minecraft.gui.screen() instanceof LedgerBookScreen book && book.showInWorld() && minecraft.player != null) {
						BlockPos ahead = minecraft.player.blockPosition().relative(minecraft.player.getDirection(), 9);
						BlueprintGhost.current().placeAt(ahead.offset(-3, 0, -3), Rotation.NONE);
					}
					minecraft.gui.setScreen(null);
				}
				case 580 -> {
					this.check(HandAnimations.ledgerPlan(), "the blueprint's plan is on the ledger in the hand");
					this.screenshot(minecraft, "smoke_ledger_plan");
					BlueprintGhost.hide();
					server.execute(() -> this.winter(server));
				}
				case 600 -> {
					this.check(minecraft.gui.screen() instanceof FirScreen, "the fir's screen opened: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_fir_screen");
					minecraft.gui.setScreen(null);
				}
				case 630 -> {
					this.screenshot(minecraft, "smoke_winter");
					server.execute(() -> this.unwrap(server));
				}
				case 635 -> server.execute(() -> this.looks(server));
				case 640 -> minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
				case 650 -> {
					// Each showcase with its own trade's goods, the petition and the two tickets not plain paper.
					this.screenshot(minecraft, "smoke_item_looks");
					minecraft.gui.setScreen(null);
				}
				case 655 -> this.finish(minecraft);
				default -> {
				}
			}
		} catch (Throwable t) {
			LOG.error("SMOKE client step failed", t);
			this.failures.add("exception: " + t);
			this.finish(minecraft);
		}
	}

	/** The showcases of all trades and the mod's papers in the player's inventory. */
	private void looks(IntegratedServer server) {
		Inventory inventory = server.getPlayerList().getPlayers().getFirst().getInventory();
		int slot = 9;
		for (ShowcaseTrade trade : ShowcaseTrade.values()) {
			inventory.setItem(slot++, FairTradeContent.showcase(trade));
		}

		// The bottom row: the tooltip of what is under the mouse would hide them.
		slot = 27;
		for (String model : List.of("petition", "order_ticket", "order_ticket_done")) {
			ItemStack paper = new ItemStack(Items.PAPER);
			VersionBridge.itemModel(paper, FairTrade.id(model));
			inventory.setItem(slot++, paper);
		}

		inventory.setItem(slot, new ItemStack(Items.PAPER));
	}

	/** North of the village: a wall with a calendar and a board, the desk calendar, a garland over it and one round a block. */
	private void models(IntegratedServer server) {
		ServerLevel level = server.overworld();
		ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
		BlockPos wall = BASE.offset(0, 0, -10);
		for (int x = -3; x <= 3; x++) {
			for (int z = 0; z <= 6; z++) {
				level.setBlockAndUpdate(wall.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				for (int y = 0; y <= 2; y++) {
					level.setBlockAndUpdate(wall.offset(x, y, z), (z == 0 ? Blocks.OAK_PLANKS : Blocks.AIR).defaultBlockState());
				}
			}
		}

		BlockState calendar = FairTradeContent.calendar().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
		level.setBlockAndUpdate(wall.offset(-2, 1, 1), calendar);
		level.setBlockAndUpdate(wall.offset(0, 0, 2), calendar.setValue(CalendarBlock.FLOOR, true));
		level.setBlockAndUpdate(wall.offset(2, 1, 1), FairTradeContent.marketBoard().defaultBlockState()
			.setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH).setValue(MarketBoardBlock.WALL, true));
		level.setBlockAndUpdate(wall.offset(-2, 0, 2), Blocks.COMPOSTER.defaultBlockState());
		// The trading of before is still open on the server, and its menu tells the client nothing of the other hand.
		player.closeContainer();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getValue(FairTradeContent.LEDGER_ITEM.identifier())));
		BellBlockEntity bell = new BellBlockEntity(wall, Blocks.BELL.defaultBlockState());
		((CrackedBell) bell).fairtrade$setCracked(true);
		CompoundTag saved = bell.saveWithFullMetadata(level.registryAccess());
		this.check(saved.getBooleanOr(CrackedBell.KEY, false), "a bell's crack is saved with it");
		// A contract on top of the tablet: its check mark shows, in 1.21.1 too.
		ItemStack tablet = new ItemStack(FairTradeContent.unionTablet());
		for (TabletModule module : TabletModule.values()) {
			TabletModules.putOn(tablet, FairTradeContent.tabletModule(module));
		}

		// One lamp fits: the first, the glowstone one. With it off, the other goes on and is fed.
		this.check(TabletModules.on(tablet).size() == TabletModule.values().length - 1, "all the modules but the second lamp are on the tablet");
		while (!TabletModules.takeOff(tablet).isEmpty()) {
			this.check(TabletModules.charge(tablet) == 0, "the glowstone lamp needs no redstone");
		}

		this.check(TabletModules.putOn(tablet, FairTradeContent.tabletModule(TabletModule.LAMP)) && TabletModules.feed(tablet, new ItemStack(Items.REDSTONE, 3))
			&& TabletModules.charge(tablet) > 0, "the redstone lamp takes redstone");
		ItemStack contract = new ItemStack(BuiltInRegistries.ITEM.getValue(FairTradeContent.LABOR_CONTRACT_ITEM.identifier()));
		if (!TabletSheets.putOn(tablet, contract) || TabletSheets.papers(tablet).size() != 1) {
			throw new AssertionError("the contract didn't go onto the tablet");
		}

		player.setItemInHand(InteractionHand.OFF_HAND, tablet);
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
			"tp @a " + (wall.getX() + 0.5) + " " + wall.getY() + " " + (wall.getZ() + 5.5) + " 180 5");
		Platform.INSTANCE.send(player, new GarlandsPayload("fairtrade:garland", level.dimension().identifier(), List.of(
			new HolidayGarlands.Garland(wall.offset(0, 0, 2), true, 3), new HolidayGarlands.Garland(wall.offset(-2, 0, 2), true, 0))));
	}

	/** In the room before the wall: a big fir dressed all over, its screen opened, and a full stocking on the wall. */
	private void winter(IntegratedServer server) {
		ServerLevel level = server.overworld();
		ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
		BlockPos wall = BASE.offset(0, 0, -10);
		BlockPos fir = wall.offset(-1, 0, 3);
		Block big = FairTradeContent.firs().get(2);
		int tall = ((FirBlock) big).height();
		for (int part = 0; part < tall; part++) {
			level.setBlock(fir.above(part), big.defaultBlockState().setValue(FirBlock.PART, part), Block.UPDATE_CLIENTS);
		}

		Ornaments.Kind[] kinds = {Ornaments.Kind.RED, Ornaments.Kind.GOLD, Ornaments.Kind.BLUE, Ornaments.Kind.SILVER, Ornaments.Kind.CANE};
		for (int spot = 0; spot < Ornaments.spots(tall).size(); spot++) {
			Ornaments.hang(level, fir, tall, spot, spot == 0 ? Ornaments.Kind.STAR : kinds[spot % kinds.length]);
		}

		this.check(Ornaments.hung(level, fir, tall).size() == Ornaments.spots(tall).size(), "the big fir is dressed all over");
		BlockPos stocking = wall.offset(1, 1, 1);
		level.setBlockAndUpdate(stocking, FairTradeContent.stocking().defaultBlockState().setValue(StockingBlock.FACING, Direction.SOUTH));
		StockingBlock.fill(level, stocking, level.getBlockState(stocking));
		Firs.open(player, level, fir);
	}

	/** The stocking gives its gift and is empty after. */
	private void unwrap(IntegratedServer server) {
		ServerLevel level = server.overworld();
		ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
		BlockPos stocking = BASE.offset(1, 1, -9);
		BlockState state = level.getBlockState(stocking);
		this.check(state.getBlock() instanceof StockingBlock && state.getValue(StockingBlock.FULL), "the stocking filled");
		int before = this.items(player);
		state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(stocking), Direction.SOUTH, stocking, false));
		this.check(this.items(player) > before && !level.getBlockState(stocking).getValue(StockingBlock.FULL), "the stocking gave its gift");
	}

	private int items(ServerPlayer player) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			count += player.getInventory().getItem(slot).getCount();
		}

		return count;
	}

	private void screenshot(Minecraft minecraft, String name) {
		Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.gameRenderer.mainRenderTarget(), 1, message -> {
		});
	}

	private void check(boolean condition, String what) {
		if (condition) {
			LOG.info("SMOKE ok: {}", what);
		} else {
			LOG.error("SMOKE not ok: {}", what);
			this.failures.add(what);
		}
	}

	private void finish(Minecraft minecraft) {
		this.done = true;
		if (this.failures.isEmpty()) {
			LOG.info("SMOKE PASSED (client)");
		} else {
			LOG.error("SMOKE FAILED (client): {}", this.failures);
		}

		minecraft.stop();
	}
}
