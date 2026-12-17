package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.winter.FirView;

import net.minecraft.client.renderer.GameRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hand and held item before the camera while it stands before a fir ({@link FirView}): the hand stays with the eyes. */
@Mixin(GameRenderer.class)
public class FirHandMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void fairtrade$noHandAtTheFir(CallbackInfo ci) {
		if (FirView.active()) {
			ci.cancel();
		}
	}
}
