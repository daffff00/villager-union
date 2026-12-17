package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.ledger.LedgerInHand;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.version.Submits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The union tablet is read in the hand: it comes up before the eyes, and its sheet is drawn on the item (see
 * TabletInHand); the ledger opens in the hand (LedgerInHand). 1.21.1's renderArmWithItem, as 26.2's submitArmWithItem.
 */
@Mixin(ItemInHandRenderer.class)
public class TabletInHandMixin {
	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void fairtrade$tablet(ItemInHandRenderer renderer, LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand,
		PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		HumanoidArm arm = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
		int lit = TabletInHand.place(pose, arm, stack, light);
		LedgerInHand.place(pose, arm, stack);
		original.call(renderer, holder, stack, context, leftHand, pose, buffers, lit);
		Submits nodes = new Submits(buffers);
		TabletInHand.draw(pose, nodes, arm, stack, lit);
		LedgerInHand.draw(pose, nodes, arm, stack, lit);
		if (TabletInHand.grip(pose, arm, stack) || LedgerInHand.grip(pose, arm, stack)) {
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player) instanceof PlayerRenderer avatar) {
				if (arm == HumanoidArm.RIGHT) {
					avatar.renderRightHand(pose, buffers, lit, minecraft.player);
				} else {
					avatar.renderLeftHand(pose, buffers, lit, minecraft.player);
				}
			}

			pose.popPose();
		}
	}
}
