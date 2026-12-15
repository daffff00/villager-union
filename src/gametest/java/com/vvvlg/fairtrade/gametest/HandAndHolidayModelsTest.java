package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.Garlands;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.CalendarBlock;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.MarketBoardBlock;
import com.vvvlg.fairtrade.core.HandMath;
import com.vvvlg.fairtrade.holiday.Holidays;

import java.time.MonthDay;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The calendar hangs on a wall and stands on a floor, the market board hangs on a wall and stands on its post, each
 * placed as a player would, and they fall with what holds them. The ledger and the tablet open in the hand before
 * their screens, and right away with the animations off. Garlands hang at the shops on a holiday, under a roof and
 * without one, and are gone after it.
 */
public class HandAndHolidayModelsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 12800);
	/** South of it, a stone wall; the player looks at it from the north. */
	private static final BlockPos WALL = CENTER.offset(0, 0, 5);
	private static final BlockPos OPEN_SHOP = CENTER.offset(-3, 0, -5);
	private static final BlockPos ROOFED_SHOP = CENTER.offset(3, 0, -5);
	/** A shop in front of a house's wall, with its sign on the wall. */
	private static final BlockPos FRONT_SHOP = CENTER.offset(-7, 0, 1);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("time set 6000");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, false);
				for (int x = -5; x <= 5; x++) {
					for (int y = 0; y < 4; y++) {
						level.setBlockAndUpdate(WALL.offset(x, y, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
					}
				}
			});
			// The tablet tells of the nearest bell.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(CENTER.offset(7, 0, 0), Blocks.BELL.defaultBlockState()));
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a 0.5 200 12797.5 0 8");
			context.waitTicks(10);

			this.blocks(context, server);
			try {
				this.hand(context, server, "fairtrade:ledger", LedgerBookScreen.class, "ledger", HandAnimations.Track.LEDGER);
				this.hand(context, server, "fairtrade:union_tablet", UnionTabletScreen.class, "tablet", HandAnimations.Track.TABLET_FLIP);

				// The tablet in the other hand.
				server.runCommand("clear @a");
				server.runCommand("item replace entity @a weapon.offhand with fairtrade:union_tablet");
				server.runCommand("item replace entity @a weapon.mainhand with fairtrade:ledger");
				context.waitTicks(20);
				require(context.computeOnClient(mc -> !mc.player.getOffhandItem().isEmpty()), "no tablet in the other hand");
				context.takeScreenshot("fairtrade_hand_both");
			} finally {
				ConfigManager.get().client.handAnimations = true;
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}

			try {
				this.garlands(context, server);
			} finally {
				server.runOnServer(s -> Holidays.setTestDate(null));
			}
		}
	}

	// ---- Blocks ------------------------------------------------------------------------------------------------------

	private void blocks(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int x = -4; x <= -1; x++) {
				BlockState hung = place(s, FairTradeContent.calendar(), WALL.offset(x, 1, 0), Direction.NORTH);
				require(hung.is(FairTradeContent.calendar()) && !hung.getValue(CalendarBlock.FLOOR)
					&& hung.getValue(HorizontalDirectionalBlock.FACING) == Direction.NORTH, "the calendar on the wall: " + hung);
			}

			BlockState standing = place(s, FairTradeContent.calendar(), CENTER.offset(-1, -1, 3), Direction.UP);
			require(standing.is(FairTradeContent.calendar()) && standing.getValue(CalendarBlock.FLOOR), "the calendar on the floor: " + standing);
			BlockState board = place(s, FairTradeContent.marketBoard(), WALL.offset(2, 1, 0), Direction.NORTH);
			require(board.is(FairTradeContent.marketBoard()) && board.getValue(MarketBoardBlock.WALL), "the board on the wall: " + board);
			BlockState post = place(s, FairTradeContent.marketBoard(), CENTER.offset(3, -1, 3), Direction.UP);
			require(post.is(FairTradeContent.marketBoard()) && !post.getValue(MarketBoardBlock.WALL), "the board on its post: " + post);
		});
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_models_blocks");

		// What held them goes, and they with it; the board on its post needs nothing.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.removeBlock(WALL.offset(-4, 1, 0), false);
			level.removeBlock(WALL.offset(2, 1, 0), false);
			level.removeBlock(CENTER.offset(-1, -1, 3), false);
			level.removeBlock(CENTER.offset(3, -1, 3), false);
			require(level.getBlockState(WALL.offset(-4, 1, -1)).isAir(), "the calendar hangs on nothing");
			require(level.getBlockState(WALL.offset(2, 1, -1)).isAir(), "the board hangs on nothing");
			require(level.getBlockState(CENTER.offset(-1, 0, 3)).isAir(), "the calendar stands on nothing");
			require(level.getBlockState(CENTER.offset(3, 0, 3)).is(FairTradeContent.marketBoard()), "the board on its post fell");
			level.setBlockAndUpdate(CENTER.offset(-1, -1, 3), Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(CENTER.offset(3, -1, 3), Blocks.STONE.defaultBlockState());
		});
	}

	/** The block put on that side of this block by the player's hand; what stands there after. */
	private static BlockState place(MinecraftServer server, Block block, BlockPos on, Direction side) {
		ServerLevel level = server.overworld();
		ItemStack stack = new ItemStack(block);
		Vec3 at = Vec3.atCenterOf(on).relative(side, 0.5);
		stack.useOn(new UseOnContext(level, player(server), InteractionHand.MAIN_HAND, stack, new BlockHitResult(at, side, on, false)));
		return level.getBlockState(on.relative(side));
	}

	// ---- In the hand -------------------------------------------------------------------------------------------------

	private void hand(ClientGameTestContext context, TestServerContext server, String item, Class<? extends Screen> screen, String name,
		HandAnimations.Track track) {
		server.runCommand("clear @a");
		server.runCommand("give @a " + item);
		// Looking up, at nothing to click.
		server.runCommand("tp @a 0.5 200 12801.5 0 -60");
		context.waitTicks(15);
		context.takeScreenshot("fairtrade_hand_" + name + "_still");

		context.getInput().pressKey(options -> options.keyUse);
		boolean moved = false;
		for (int i = 0; i < 40 && !open(context, screen); i++) {
			context.waitTicks(1);
			// The ledger opens first; the tablet comes up with its screen already there.
			boolean moving = context.computeOnClient(mc -> mc.gui.screen() == null && HandAnimations.frame(track) > 0);
			if (moving && !moved) {
				moved = true;
				context.takeScreenshot("fairtrade_hand_" + name + "_opening");
			}
		}

		require(open(context, screen), "the " + name + " did not open its screen");
		require(moved || screen == UnionTabletScreen.class, "the " + name + " did not move in the hand before its screen");

		// From outside, behind the screen: held open.
		context.runOnClient(mc -> {
			mc.gui.setScreen(null);
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		});
		context.waitTicks(1);
		context.takeScreenshot("fairtrade_hand_" + name + "_closing");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		for (int i = 0; i < 60 && context.computeOnClient(mc -> HandAnimations.frame(track) != 0 || HandAnimations.tabletRaised() > 0.0); i++) {
			context.waitTicks(1);
		}

		require(context.computeOnClient(mc -> HandAnimations.frame(track)) == 0 && context.computeOnClient(mc -> HandAnimations.tabletRaised() == 0.0),
			"the " + name + " stayed open in the hand");

		// The server lets it be opened again after half a second.
		context.waitTicks(12);
		// Off: the screen at once, as before.
		ConfigManager.get().client.handAnimations = false;
		context.getInput().pressKey(options -> options.keyUse);
		for (int i = 0; i < 20 && !open(context, screen); i++) {
			context.waitTicks(1);
			require(context.computeOnClient(mc -> mc.gui.screen() != null || HandAnimations.frame(track) == 0), "the " + name + " moves with the animations off");
		}

		require(open(context, screen), "the " + name + " did not open with the animations off");
		ConfigManager.get().client.handAnimations = true;
		context.runOnClient(mc -> mc.gui.setScreen(null));
		long closed = HandMath.OPENING / 50 + 4;
		context.waitTicks((int) closed);
	}

	private static boolean open(ClientGameTestContext context, Class<? extends Screen> screen) {
		return context.computeOnClient(mc -> screen.isInstance(mc.gui.screen()));
	}

	// ---- Garlands ----------------------------------------------------------------------------------------------------

	private void garlands(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(OPEN_SHOP, Blocks.COMPOSTER.defaultBlockState());
			level.setBlockAndUpdate(ROOFED_SHOP, Blocks.COMPOSTER.defaultBlockState());
			for (int x = -2; x <= 2; x++) {
				for (int z = -1; z <= 2; z++) {
					level.setBlockAndUpdate(ROOFED_SHOP.offset(x, 3, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
			}

			// A house's front looking east, its corner two blocks south of the sign; the sign hangs under the eaves.
			level.setBlockAndUpdate(FRONT_SHOP, Blocks.COMPOSTER.defaultBlockState());
			for (int z = -3; z <= 2; z++) {
				for (int y = 0; y <= 3; y++) {
					level.setBlockAndUpdate(FRONT_SHOP.offset(-1, y, z), Blocks.STONE_BRICKS.defaultBlockState());
				}

				level.setBlockAndUpdate(FRONT_SHOP.offset(0, 3, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
			}

			level.setBlockAndUpdate(FRONT_SHOP.above(2), FairTradeContent.shopSign().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (BlockPos shop : new BlockPos[] {OPEN_SHOP, ROOFED_SHOP, FRONT_SHOP}) {
				Arena.spawnVillager(level, shop.getX() + 0.5, shop.getY(), shop.getZ() - 0.8, VillagerProfession.FARMER, shop, PoiTypes.FARMER, false);
			}

			Holidays.setTestDate(MonthDay.of(12, 24));
		});
		server.runCommand("tp @a 0.5 200.5 12800.5 180 5");
		int pieces = 0;
		for (int i = 0; i < 200 && pieces < 11; i += 5) {
			context.waitTicks(5);
			pieces = pieces(context);
		}

		// One under the roof, four round the other workstation, six along the front: the sign's, three north, two
		// south to the corner.
		require(pieces == 11, "pieces of garland at three shops: " + pieces);
		String inside = context.computeOnClient(mc -> Garlands.pieces(mc.level, mc.player.position()).stream()
			.filter(piece -> {
				BlockPos block = BlockPos.containing(piece.at());
				return mc.level.getBlockState(block).getCollisionShape(mc.level, block).move(block).toAabbs().stream().anyMatch(box -> box.contains(piece.at()));
			})
			.map(piece -> piece.at().toString()).reduce("", (a, b) -> a + " " + b));
		require(inside.isEmpty(), "pieces of garland inside blocks:" + inside);
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_garlands_day");
		server.runCommand("tp @a -2.5 200 12800.5 90 -5");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_garlands_front");
		server.runCommand("tp @a 0.5 200.5 12800.5 180 5");
		context.waitTicks(5);
		server.runCommand("time set 18000");
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_garlands_night");

		ConfigManager.get().client.holidayGarlands = false;
		require(pieces(context) == 0, "garlands are drawn with them off");
		ConfigManager.get().client.holidayGarlands = true;

		server.runOnServer(s -> Holidays.setTestDate(MonthDay.of(3, 3)));
		context.waitTicks(100);
		require(pieces(context) == 0, "garlands hang after the holiday: " + pieces(context));
	}

	private static int pieces(ClientGameTestContext context) {
		return context.computeOnClient(mc -> Garlands.pieces(mc.level, mc.player.position()).size());
	}
}
