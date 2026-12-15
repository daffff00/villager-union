package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.Cures;

import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the underlying overload, so the delegating overload cannot count a cure twice. */
@Mixin(Mob.class)
public abstract class MobConversionMixin {
	@Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;", at = @At("RETURN"))
	private void fairtrade$conversion(CallbackInfoReturnable<Mob> cir) {
		if (cir.getReturnValue() != null) {
			Cures.converted((Mob) (Object) this, cir.getReturnValue());
		}
	}
}
