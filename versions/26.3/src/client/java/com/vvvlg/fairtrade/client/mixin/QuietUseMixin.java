package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.client.HandAnimations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * A right click in the air with the union tablet or the ledger: it comes up or opens in the hand, without the arm's swing
 * and the item's dip that the game shows first ({@link HandAnimations#quietUse}). The use still goes to the server as
 * usual (Fabric sends it only for a plain SUCCESS). The swing and the dip after the item's own use (NeoForge swings
 * more before it). 26.3: the swing takes the item's animation, the player tells the hand renderer.
 */
@Mixin(Minecraft.class)
public class QuietUseMixin {
	private static final String USE = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;";

	@WrapOperation(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z"), slice = @Slice(from = @At(value = "INVOKE", target = USE)))
	private boolean fairtrade$noSwing(LocalPlayer player, InteractionHand hand, SwingAnimation animation, boolean predicted, Operation<Boolean> original) {
		return !HandAnimations.quietUse(player.getItemInHand(hand)) && original.call(player, hand, animation, predicted);
	}

	@WrapOperation(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;itemUsed(Lnet/minecraft/world/InteractionHand;)V"), slice = @Slice(from = @At(value = "INVOKE", target = USE)))
	private void fairtrade$noDip(LocalPlayer player, InteractionHand hand, Operation<Void> original) {
		if (!HandAnimations.quietUse(player.getItemInHand(hand))) {
			original.call(player, hand);
		}
	}
}
