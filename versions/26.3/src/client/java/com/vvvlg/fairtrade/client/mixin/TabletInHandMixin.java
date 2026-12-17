package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.ledger.LedgerInHand;
import com.vvvlg.fairtrade.client.ledger.LibrarianSpread;
import com.vvvlg.fairtrade.client.union.TabletInHand;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The union tablet is read in the hand: it comes up before the eyes, and its sheet is drawn on the item (see TabletInHand). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class TabletInHandMixin {
	@Shadow
	protected abstract void renderPlayerHand(PoseStack pose, SubmitNodeCollector nodes, int light, HumanoidArm arm, PlayerRenderState player);

	@WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void fairtrade$tablet(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector nodes, int itemLight, int overlay, int outline,
		Operation<Void> original, PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand,
		float attack, ItemStack stack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.avatarRenderState.mainArm : player.avatarRenderState.mainArm.getOpposite();
		int lit = TabletInHand.place(pose, arm, stack, itemLight);
		LedgerInHand.place(pose, arm, stack);
		original.call(item, pose, nodes, lit, overlay, outline);
		TabletInHand.draw(pose, nodes, arm, stack, lit);
		LedgerInHand.draw(pose, nodes, arm, stack, lit);
		LibrarianSpread.draw(pose, nodes, arm, stack, lit);
		if (TabletInHand.grip(pose, arm, stack) || LedgerInHand.grip(pose, arm, stack)) {
			renderPlayerHand(pose, nodes, lit, arm, player);
			pose.popPose();
		}
	}
}
