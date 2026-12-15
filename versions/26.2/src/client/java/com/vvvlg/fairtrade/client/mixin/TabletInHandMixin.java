package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.ledger.LedgerInHand;
import com.vvvlg.fairtrade.client.union.TabletInHand;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The union tablet is read in the hand: it comes up before the eyes, and its sheet is drawn on the item (see TabletInHand). */
@Mixin(ItemInHandRenderer.class)
public class TabletInHandMixin {
	@WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void fairtrade$tablet(ItemInHandRenderer renderer, LivingEntity holder, ItemStack stack, ItemDisplayContext context, PoseStack pose,
		SubmitNodeCollector nodes, int light, Operation<Void> original) {
		HumanoidArm arm = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
		int lit = TabletInHand.place(pose, arm, stack, light);
		LedgerInHand.place(pose, arm, stack);
		original.call(renderer, holder, stack, context, pose, nodes, lit);
		TabletInHand.draw(pose, nodes, arm, stack, lit);
		LedgerInHand.draw(pose, nodes, arm, stack, lit);
		if (TabletInHand.grip(pose, arm, stack) || LedgerInHand.grip(pose, arm, stack)) {
			Minecraft minecraft = Minecraft.getInstance();
			var player = minecraft.player;
			var avatar = minecraft.getEntityRenderDispatcher().getPlayerRenderer(player);
			var skin = player.getSkin().body().texturePath();
			if (arm == HumanoidArm.RIGHT) {
				avatar.renderRightHand(pose, nodes, lit, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
			} else {
				avatar.renderLeftHand(pose, nodes, lit, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
			}
			pose.popPose();
		}
	}
}
