package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.winter.FirScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.FirBlock;
import com.vvvlg.fairtrade.content.Firs;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.content.StockingBlock;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.holiday.VillageFir;

import java.time.MonthDay;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The winter decorations: a fir is dressed from its screen (an ornament picked and hung, the star on the top, one taken
 * back), its ornaments show round it and drop when it goes; a stocking with a gift gives it and is empty after. A rich
 * village's huge fir goes up dressed on the New Year, keeps the village's ornaments on, and goes after it.
 */
public class WinterTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(6, 200, 14408);
	private static final BlockPos BIG = CENTER.offset(0, 0, -3);
	private static final BlockPos MIDDLE = CENTER.offset(-3, 0, -3);
	private static final BlockPos SMALL = CENTER.offset(3, 0, -3);
	private static final BlockPos WALL = CENTER.offset(2, 0, 1);
	/** The big fir is four blocks tall. */
	private static final int TALL = 4;
	/** A village square of its own for the village's huge fir: its bell in the middle. */
	private static final BlockPos SQUARE = CENTER.offset(0, 0, 16);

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
				require(firs.size() == 4, "the firs are not there");
				plant(level, SMALL, firs.get(0), 1);
				plant(level, MIDDLE, firs.get(1), 2);
				plant(level, BIG, firs.get(2), TALL);
				level.setBlockAndUpdate(WALL.north(), Blocks.SPRUCE_PLANKS.defaultBlockState());
				level.setBlockAndUpdate(WALL, FairTradeContent.stocking().defaultBlockState().setValue(StockingBlock.FACING, Direction.SOUTH));
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 6.5 200 14410.5 180 10");
			server.runCommand("clear @a");
			server.runCommand("give @a fairtrade:ornament_red 3");
			server.runCommand("give @a fairtrade:tree_star 1");
			server.runCommand("give @a fairtrade:fir_lights 1");
			server.runCommand("give @a fairtrade:tinsel 1");
			context.waitTicks(10);
			this.dress(context, server);
			this.world(context, server);
			this.breaking(server);
			this.stocking(context, server);
			this.village(context, server);
		}
	}

	private static void plant(ServerLevel level, BlockPos foot, Block fir, int height) {
		for (int part = 0; part < height; part++) {
			level.setBlock(foot.above(part), fir.defaultBlockState().setValue(FirBlock.PART, part), Block.UPDATE_CLIENTS);
		}
	}

	private void dress(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Firs.open(player(s), s.overworld(), BIG));
		context.waitTicks(4);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof FirScreen), "the fir's screen didn't open");
		context.takeScreenshot("fairtrade_fir_flying");
		context.waitTicks(14);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof FirScreen screen && screen.settled()), "the camera didn't come to the fir");
		context.takeScreenshot("fairtrade_fir_screen_empty");

		// A red bauble picked in the strip and hung on a place the camera sees; then the star on the top.
		int[] seen = context.computeOnClient(mc -> seen((FirScreen) mc.gui.screen(), 3));
		click(context, mc -> ((FirScreen) mc.gui.screen()).kindCenter(Ornaments.Kind.RED));
		context.takeScreenshot("fairtrade_fir_picked");
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(seen[0]));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(0));
		context.waitTicks(5);
		require(server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, TALL).size()) == 2, "the bauble and the star didn't go on the fir");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.RED)) == 2, "hanging the bauble didn't take it from the inventory");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.STAR)) == 0, "hanging the star didn't take it from the inventory");
		// The star lights the fir up, every block of it.
		require(server.computeOnServer(s -> s.overworld().getBlockState(BIG.above(2)).getValue(FirBlock.LIGHT)) > 0, "the star didn't light the fir up");
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(seen[1]));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(seen[2]));

		// A garland round a ring: the lights wrap the second tier; the strip knows it is one, not a ball.
		click(context, mc -> ((FirScreen) mc.gui.screen()).kindCenter(Ornaments.Kind.LIGHTS));
		context.takeScreenshot("fairtrade_fir_garland_picked");
		int ring = Ornaments.spots(TALL).size() + 1;
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(ring));
		context.waitTicks(5);
		require(server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, TALL).get(ring)) == Ornaments.Kind.LIGHTS, "the lights didn't go round the tier");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.LIGHTS)) == 0, "hanging the lights didn't take them from the inventory");
		// The tinsel round the same tier, besides the lights: its own place there.
		click(context, mc -> ((FirScreen) mc.gui.screen()).kindCenter(Ornaments.Kind.TINSEL));
		int tinsel = Ornaments.spots(TALL).size() + Ornaments.garlands(TALL) + 1;
		require(Ornaments.garlandKind(TALL, tinsel) == Ornaments.Kind.TINSEL && !Ornaments.fits(TALL, ring, Ornaments.Kind.TINSEL), "tinsel would go on the lights' place");
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(tinsel));
		context.waitTicks(5);
		require(server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, TALL).get(tinsel)) == Ornaments.Kind.TINSEL, "the tinsel didn't go round the tier with the lights");
		require(server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, TALL).get(ring)) == Ornaments.Kind.LIGHTS, "the tinsel took the lights' place");
		context.takeScreenshot("fairtrade_fir_screen_dressed");

		// Walked round to the other side by dragging, nearer with the wheel.
		context.runOnClient(mc -> com.vvvlg.fairtrade.client.winter.FirView.lookFrom(Math.PI * 0.75, 30));
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_fir_screen_round");
		context.runOnClient(mc -> com.vvvlg.fairtrade.client.winter.FirView.lookFrom(Math.atan2(0, 1), 12));
		context.waitTicks(3);

		// A click on a hung bauble takes it back, and on the garland it too.
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(seen[0]));
		click(context, mc -> ((FirScreen) mc.gui.screen()).spotCenter(ring));
		context.waitTicks(5);
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.RED)) == 1, "taking the bauble off didn't give it back");
		require(server.computeOnServer(s -> count(player(s), Ornaments.Kind.LIGHTS)) == 1, "taking the lights off didn't give them back");
		context.runOnClient(mc -> mc.gui.screen().onClose());
		context.waitTicks(14);
		require(!context.computeOnClient(mc -> com.vvvlg.fairtrade.client.winter.FirView.active()), "the camera didn't come back to the eyes");
	}

	/** Places for a ball the camera sees now, nearest the middle of the screen first. */
	private static int[] seen(FirScreen screen, int count) {
		int spots = Ornaments.spots(TALL).size();
		java.util.List<int[]> found = new java.util.ArrayList<>();
		for (int i = 1; i < spots; i++) {
			int[] at = screen.spotCenter(i);
			if (at != null) {
				found.add(new int[] {i, Math.abs(at[0] - screen.width / 2) + Math.abs(at[1] - screen.height / 2)});
			}
		}

		found.sort(java.util.Comparator.comparingInt(entry -> entry[1]));
		require(found.size() >= count, "the camera sees " + found.size() + " places on the fir");
		int[] places = new int[count];
		for (int i = 0; i < count; i++) {
			places[i] = found.get(i)[0];
		}

		return places;
	}

	/** Every fir dressed all over, seen in the world; then the big one broken: its ornaments drop. */
	private void world(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Ornaments.Kind[] kinds = {Ornaments.Kind.RED, Ornaments.Kind.GOLD, Ornaments.Kind.BLUE, Ornaments.Kind.SILVER, Ornaments.Kind.CANE};
			BlockPos[] feet = {SMALL, MIDDLE, BIG};
			int[] heights = {1, 2, TALL};
			for (int fir = 0; fir < feet.length; fir++) {
				BlockPos foot = feet[fir];
				int height = heights[fir];
				int spots = Ornaments.spots(height).size();
				for (int spot = 0; spot < Ornaments.places(height); spot++) {
					if (!Ornaments.hung(level, foot, height).containsKey(spot)) {
						// Lights and tinsel round every ring.
						Ornaments.Kind kind = spot >= spots ? Ornaments.garlandKind(height, spot)
							: spot == 0 ? Ornaments.Kind.STAR : kinds[spot % kinds.length];
						Ornaments.hang(level, foot, height, spot, kind);
					}
				}
			}
		});
		server.runCommand("tp @a 6.5 200 14412.5 180 12");
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_fir_world");
		// Close by the big fir, and at night: the lights shine.
		server.runCommand("tp @a 6.5 200 14409.0 180 8");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_fir_close");
		server.runCommand("time set 18000");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_fir_night");
		// The dressed fir lights the ground round it.
		int lit = server.computeOnServer(s -> s.overworld().getBrightness(LightLayer.BLOCK, BIG.east()));
		require(lit >= ConfigManager.get().holidays.firLight - 2, "the dressed fir gives no light round it: " + lit);
		server.runCommand("time set 6000");

		int hung = server.computeOnServer(s -> Ornaments.hung(s.overworld(), BIG, TALL).size());
		require(hung == Ornaments.places(TALL), "the big fir is not dressed all over: " + hung);
		server.runOnServer(s -> s.overworld().destroyBlock(BIG.above(TALL - 1), false));
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(level.getBlockState(BIG).isAir(), "the big fir's foot stayed when its top was broken");
			AABB around = new AABB(BIG).inflate(2, TALL + 1, 2);
			// The other firs are near enough for their ornaments to be in the box: only the big fir's must be gone.
			require(Ornaments.hung(level, BIG, TALL).isEmpty(), "the ornaments stayed in the air");
			int dropped = level.getEntitiesOfClass(ItemEntity.class, around, item -> Ornaments.kind(item.getItem()) != null).stream()
				.mapToInt(item -> item.getItem().getCount()).sum();
			require(dropped == hung, "the ornaments didn't drop: " + dropped + " of " + hung);
		});
	}

	/** A fir broken at its top drops one fir in survival and none in creative, its foot going too. */
	private void breaking(TestServerContext server) {
		for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
			server.runCommand("kill @e[type=item]");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Block fir = FairTradeContent.firs().get(1);
				plant(level, MIDDLE, fir, 2);
				ServerPlayer player = player(s);
				player.setGameMode(mode);
				player.gameMode.destroyBlock(MIDDLE.above());
				require(level.getBlockState(MIDDLE).isAir(), "the fir's foot stayed when its top was broken in " + mode);
				int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(MIDDLE).inflate(1, 2, 1), item -> item.getItem().is(fir.asItem()))
					.stream().mapToInt(item -> item.getItem().getCount()).sum();
				int expected = mode == GameType.SURVIVAL ? 1 : 0;
				require(dropped == expected, "breaking the fir's top in " + mode + " dropped " + dropped + " firs, not " + expected);
				player.setGameMode(GameType.SURVIVAL);
			});
		}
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

		// Emptied, it is not due for days: not at once, and days skipped with a command count.
		int days = ConfigManager.get().holidays.stockingDays;
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(WALL), Direction.SOUTH, WALL, false);
			require(level.getBlockState(WALL).useWithoutItem(level, player(s), hit) == InteractionResult.PASS, "the stocking filled again at once");
			require(!level.getBlockState(WALL).getValue(StockingBlock.FULL), "the stocking filled again at once");
		});
		server.runCommand("time add " + 24000 * (days - 1));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(WALL), Direction.SOUTH, WALL, false);
			require(level.getBlockState(WALL).useWithoutItem(level, player(s), hit) == InteractionResult.PASS, "the stocking filled a day early");
		});
		server.runCommand("time add 48000");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(WALL), Direction.SOUTH, WALL, false);
			require(level.getBlockState(WALL).useWithoutItem(level, player(s), hit) == InteractionResult.SUCCESS, "the days skipped didn't count for the stocking");
			require(!level.getBlockState(WALL).getValue(StockingBlock.FULL), "the stocking stayed full after it was taken");
		});
	}

	/**
	 * The village's huge fir by its bell (a rich village's, here any bell's): up and dressed on the New Year, the
	 * village's ornaments staying on, a player's hung beside them; seen by day and at night; after the holiday it is gone
	 * and the player's ornament has dropped.
	 */
	private void village(ClientGameTestContext context, TestServerContext server) {
		int tall = 8;
		BlockPos[] foot = new BlockPos[1];
		int[] village = new int[1];
		MonthDay before = Holidays.testDate();
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, SQUARE, 7, false);
			level.setBlockAndUpdate(SQUARE, Blocks.BELL.defaultBlockState());
			Holidays.setTestDate(MonthDay.of(12, 24));
			// A square paved in stone, a street: no fir goes up on it.
			VillageFir.update(level, SQUARE, () -> true);
			require(VillageFir.standing(level, SQUARE) == null, "the village put its fir up on a paved street");
			// On grass it does (a new bell: the old one has looked for a place today).
			level.setBlockAndUpdate(SQUARE, Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(SQUARE, Blocks.BELL.defaultBlockState());
			for (int dx = -7; dx <= 7; dx++) {
				for (int dz = -7; dz <= 7; dz++) {
					BlockPos ground = SQUARE.offset(dx, -1, dz);
					if (level.getBlockState(ground).is(Blocks.STONE)) {
						level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
					}
				}
			}

			VillageFir.update(level, SQUARE, () -> true);
			foot[0] = VillageFir.standing(level, SQUARE);
			require(foot[0] != null, "the village put up no fir by its bell");
			for (int part = 0; part < tall; part++) {
				require(level.getBlockState(foot[0].above(part)).is(FairTradeContent.firs().get(3)), "the village's fir is not whole at " + part);
			}

			Map<Integer, Ornaments.Kind> hung = Ornaments.hung(level, foot[0], tall);
			village[0] = hung.size();
			require(hung.get(0) == Ornaments.Kind.STAR && hung.size() > 60, "the village's fir is not dressed: " + hung.size());
			require(Ornaments.takeOff(level, foot[0], tall, 0) == null, "the village's star came off");
			require(level.getBlockState(foot[0]).getValue(FirBlock.LIGHT) > 0, "the village's fir gives no light");
			// A player's own ball on a place the village left free: that one can come off.
			int free = 1;
			while (hung.containsKey(free)) {
				free++;
			}

			Ornaments.hang(level, foot[0], tall, free, Ornaments.Kind.RED);
			require(!Ornaments.locked(level, foot[0], tall).contains(free) && Ornaments.locked(level, foot[0], tall).size() == village[0],
				"a player's ornament counts as the village's");
			// Looked at again in the same holiday: the same fir.
			VillageFir.update(level, SQUARE, () -> true);
			require(foot[0].equals(VillageFir.standing(level, SQUARE)), "the village put up its fir again");
		});
		BlockPos at = foot[0];
		server.runCommand("tp @a " + (SQUARE.getX() + 6.5) + " " + SQUARE.getY() + " " + (SQUARE.getZ() + 5.5) + " facing " + (at.getX() + 0.5) + " "
			+ (at.getY() + 3.5) + " " + (at.getZ() + 0.5));
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_fir_village");
		server.runCommand("time set 18000");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_fir_village_night");
		server.runCommand("time set 6000");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Holidays.setTestDate(MonthDay.of(1, 20));
			VillageFir.update(level, SQUARE, () -> true);
			require(VillageFir.standing(level, SQUARE) == null && level.getBlockState(at).isAir() && level.getBlockState(at.above(tall - 1)).isAir(),
				"the village's fir stayed after the holiday");
			require(Ornaments.hung(level, at, tall).isEmpty(), "the village's ornaments stayed in the air");
			int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3, tall + 1, 3), item -> Ornaments.kind(item.getItem()) != null)
				.stream().mapToInt(item -> item.getItem().getCount()).sum();
			require(dropped == 1, "only the player's ball should drop from the village's fir: " + dropped);
			Holidays.setTestDate(before);
		});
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
