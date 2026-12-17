package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.union.TabletInHand;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hotbar, crosshair or chat over the union tablet while it is read in the hand: the game draws them over the hand. 1.21.1's Gui. */
@Mixin(Gui.class)
public class TabletHudMixin {
	/** Use the bell's actual server notification, also when the top sheet hides the village chart. */
	@Inject(method = "setOverlayMessage", at = @At("HEAD"))
	private void fairtrade$ring(Component message, boolean animate, CallbackInfo ci) {
		if (message.getContents() instanceof TranslatableContents text && text.getKey().equals("fairtrade.tablet.bell")) {
			TabletInHand.ring();
		}
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void fairtrade$nothingOverTablet(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (HandAnimations.readsTablet() || com.vvvlg.fairtrade.client.winter.FirView.active()
			|| net.minecraft.client.Minecraft.getInstance().screen instanceof com.vvvlg.fairtrade.client.ledger.LedgerBookScreen book && book.printed()) {
			ci.cancel();
		}
	}
}
