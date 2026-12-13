package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.HandAnimations;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hotbar, crosshair or chat over the union tablet while it is read in the hand: the game draws them over the hand. */
@Mixin(Hud.class)
public class TabletHudMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void fairtrade$nothingOverTablet(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (HandAnimations.readsTablet()) {
			ci.cancel();
		}
	}
}
