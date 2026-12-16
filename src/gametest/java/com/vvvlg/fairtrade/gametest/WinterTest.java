package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.winter.FirScreen;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.FirBlock;
import com.vvvlg.fairtrade.content.Firs;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.content.StockingBlock;

import java.util.List;
import java.util.function.Function;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The winter decorations: a fir is dressed from its screen (an ornament picked and hung, the star on the top, one taken
 * back), its ornaments show round it and drop when it goes; a stocking with a gift gives it and is empty after.
 */
public class WinterTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(6, 200, 14408);
	private static final BlockPos BIG = CENTER.offset(0, 0, -3);
	private static final BlockPos MIDDLE = CENTER.offset(-3, 0, -3);
	private static final BlockPos SMALL = CENTER.offset(3, 0, -3);
	private static final BlockPos WALL = CENTER.offset(2, 0, 1);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("forceload add -16 14384 16 14431");
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 7, false);
				List<Block> firs = FairTradeContent.firs();
				require(firs.size() == 3, "the firs are not there");
				plant(level, SMALL, firs.get(0), 1);
				plant(level, MIDDLE, firs.get(1), 2);
				plant(level, BIG, firs.get(2), 3);
				level.setBlockAndUpdate(WALL.north(), Blocks.SPRUCE_PLANKS.defaultBlockState());
				level.setBlockAndUpdate(WALL, FairTradeContent.stocking().defaultBlockState().setValue(StockingBlock.FACING, Direction.SOUTH));
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 6.5 200 14410.5 180 10");
			server.runCommand("clear @a");
			server.runCommand("give @a fairtrade:ornament_red 3");
			server.runCommand("give @a fairtrade:tree_star 1");
			context.waitTicks(10);
			this.dress(context, server);
			this.world(context, server);
			this.stocking(context, server);
		}
	}

	private static void plant(ServerLevel level, BlockPos foot, Block fir, int height) {
		for (int part = 0; part < height; part++) {
			level.setBlock(foot.above(part), fir.defaultBlockState().setValue(FirBlock.PART, part), Block.UPDATE_CLIENTS);
		}
	}

	private void dress(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Firs.open(player(s), s.overworld(), BIG));
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof FirScreen), "the fir's screen didn't open");
		context.takeScreenshot("fairtrade_fir_screen_empty");

		// A red bauble picked on the right and hung on the fir; then the star on the top.
		click(context, mc -> ((FirScreen) mc.gui.screen()).kindCenter(Ornaments.Kind.RED));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(3));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(0));
		context.waitTicks(5);
		require(server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, 3).size()) == 2, "the bauble and the star didn't go on the fir");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.RED)) == 2, "hanging the bauble didn't take it from the inventory");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.STAR)) == 0, "hanging the star didn't take it from the inventory");
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(5));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(9));
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_fir_screen_dressed");

		// A click on a hung bauble takes it back.
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(3));
		context.waitTicks(5);
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.RED)) == 1, "taking the bauble off didn't give it back");
		context.runOnClient(mc -> mc.gui.screen().onClose());
		context.waitTicks(5);
	}

	/** Every fir dressed all over, seen in the world; then the big one broken: its ornaments drop. */
	private void world(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Ornaments.Kind[] kinds = {Ornaments.Kind.RED, Ornaments.Kind.GOLD, Ornaments.Kind.BLUE, Ornaments.Kind.SILVER, Ornaments.Kind.CANE};
			BlockPos[] feet = {SMALL, MIDDLE, BIG};
			for (int height = 1; height <= 3; height++) {
				BlockPos foot = feet[height - 1];
				int spots = Ornaments.spots(height).size();
				for (int spot = 0; spot < spots; spot++) {
					if (!Ornaments.hung(level, foot, height).containsKey(spot)) {
						Ornaments.hang(level, foot, height, spot, spot == 0 ? Ornaments.Kind.STAR : kinds[spot % kinds.length]);
					}
				}
			}
		});
		server.runCommand("tp @a 6.5 200 14412.5 180 12");
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_fir_world");

		int hung = server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, 3).size());
		require(hung == Ornaments.spots(3).size(), "the big fir is not dressed all over: " + hung);
		server.runOnServer(s -> s.overworld().destroyBlock(BIG.above(2), false));
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(level.getBlockState(BIG).isAir(), "the big fir's foot stayed when its top was broken");
			AABB around = new AABB(BIG).inflate(2, 4, 2);
			require(level.getEntitiesOfClass(Display.ItemDisplay.class, around).isEmpty(), "the ornaments stayed in the air");
			int dropped = level.getEntitiesOfClass(ItemEntity.class, around, item -> Ornaments.kind(item.getItem()) != null).stream()
				.mapToInt(item -> item.getItem().getCount()).sum();
			require(dropped == hung, "the ornaments didn't drop: " + dropped + " of " + hung);
		});
	}

	private void stocking(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			StockingBlock.fill(level, WALL, level.getBlockState(WALL));
		});
		server.runCommand("tp @a 8.5 200 14412.5 180 20");
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_stocking_full");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			int before = player.getInventory().getContainerSize();
			int items = 0;
			for (int slot = 0; slot < before; slot++) {
				items += player.getInventory().getItem(slot).getCount();
			}

			BlockState state = level.getBlockState(WALL);
			require(state.getValue(StockingBlock.FULL), "the stocking didn't fill");
			state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(WALL), Direction.SOUTH, WALL, false));
			int after = 0;
			for (int slot = 0; slot < before; slot++) {
				after += player.getInventory().getItem(slot).getCount();
			}

			require(after > items, "the stocking gave nothing");
			require(!level.getBlockState(WALL).getValue(StockingBlock.FULL), "the stocking stayed full");
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_stocking_empty");
	}

	private static int count(ServerPlayer player, Ornaments.Kind kind) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (Ornaments.kind(stack) == kind) {
				count += stack.getCount();
			}
		}

		return count;
	}

	private static void click(ClientGameTestContext context, Function<Minecraft, int[]> where) {
		double[] cursor = context.computeOnClient(mc -> {
			int[] at = where.apply(mc);
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {(at[0] + 0.5) * scale, (at[1] + 0.5) * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(6);
	}
}
