package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.BusyPoses;
import com.vvvlg.fairtrade.client.version.PoseBridge;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player reading the union tablet holds it with its face to the eyes ({@link BusyPoses#tabletTurn}): the item turns
 * about its length in the hand, just before it is drawn. 26.x; 1.21.1 has its own file.
 */
@Mixin(ItemInHandLayer.class)
public class BusyHandItemMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void fairtrade$faceTablet(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack poseStack,
		SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (state instanceof AvatarRenderState avatar) {
			float turn = BusyPoses.tabletTurn(avatar.id, stack, arm);
			if (turn != 0.0F) {
				PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(turn));
			}
		}
	}
}
