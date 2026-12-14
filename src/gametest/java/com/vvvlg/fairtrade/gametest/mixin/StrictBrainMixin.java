package com.vvvlg.fairtrade.gametest.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * As strict as a player's mod (Soulbound's possession addon, 1.21.1): asking an entity still being made for its brain
 * crashes. Every villager of every test goes through this.
 */
@Mixin(LivingEntity.class)
public abstract class StrictBrainMixin {
	@Inject(method = "getBrain", at = @At("RETURN"))
	private void fairtrade$noBrainYet(CallbackInfoReturnable<Brain<?>> cir) {
		if (cir.getReturnValue() == null) {
			throw new IllegalStateException("getBrain() before the entity is made: " + this.getClass().getSimpleName());
		}
	}
}
