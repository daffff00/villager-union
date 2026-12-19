package com.vvvlg.fairtrade.holiday;

import it.unimi.dsi.fastutil.ints.IntList;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Fireworks over a village's bell: a holiday's noon, a town's fair, a village that has grown. */
public final class Rockets {
	/** Blocks from the bell the rockets go up, at most. */
	private static final int SPREAD = 4;
	private static final FireworkExplosion.Shape[] SHAPES = {
		FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.STAR, FireworkExplosion.Shape.BURST, FireworkExplosion.Shape.SMALL_BALL
	};

	private Rockets() {
	}

	/** Up to this many rockets go up round the bell, where the sky over it is open; how many did. */
	public static int launch(ServerLevel level, BlockPos bell, List<Integer> colors, int count) {
		RandomSource random = level.getRandom();
		int launched = 0;
		for (int i = 0; i < count; i++) {
			BlockPos from = bell.offset(random.nextIntBetweenInclusive(-SPREAD, SPREAD), 1, random.nextIntBetweenInclusive(-SPREAD, SPREAD));
			// Under a roof a rocket would burst over the villagers' heads, and hurt them.
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, from.getX(), from.getZ()) > from.getY() || !level.getBlockState(from).isAir()) {
				continue;
			}

			level.addFreshEntity(new FireworkRocketEntity(level, from.getX() + 0.5, from.getY(), from.getZ() + 0.5, rocket(colors, random)));
			launched++;
		}

		return launched;
	}

	private static ItemStack rocket(List<Integer> colors, RandomSource random) {
		int color = colors.get(random.nextInt(colors.size()));
		int fade = colors.get(random.nextInt(colors.size()));
		FireworkExplosion explosion = new FireworkExplosion(SHAPES[random.nextInt(SHAPES.length)], IntList.of(color), IntList.of(fade),
			random.nextBoolean(), random.nextBoolean());
		ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
		stack.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(2), List.of(explosion)));
		return stack;
	}
}
