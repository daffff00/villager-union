package com.vvvlg.fairtrade.holiday;

import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

import org.jspecify.annotations.Nullable;

/**
 * Holiday garlands, not drawn yet: where a garland hangs on a holiday, over the workstation of a villager with a shop
 * (a stall or better). What hangs there is to be a model drawn by the client (nothing placed in the world, so nothing to
 * take away after the holiday): the owner adds the model, then a payload with the places for the players near and a
 * renderer per loader. Particles were tried and turned down. See ARCHITECTURE.md, "Праздники (0.6.0)".
 */
public final class HolidayGarlands {
	/** The garland hangs this high over the workstation's block. */
	public static final double HEIGHT = 2.4;

	private HolidayGarlands() {
	}

	/**
	 * A garland over a block, across x or across z (by the block's place, so neighbouring shops don't all face the same
	 * way).
	 */
	public record Garland(BlockPos over, boolean alongX) {
	}

	/** The garland over this villager's shop on a holiday; null without a holiday, a job site here or a shop. */
	public static @Nullable Garland at(Villager villager, ServerLevel level) {
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (villager.isBaby() || !Holidays.enabled() || Holidays.active() == null || site.isEmpty()
			|| !site.get().dimension().equals(level.dimension())) {
			return null;
		}

		BlockPos anchor = site.get().pos();
		ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, anchor, villager.getVillagerData().profession(), false);
		return shop != null && shop.tier() >= 1 ? new Garland(anchor, ((anchor.getX() + anchor.getZ()) & 1) == 0) : null;
	}
}
