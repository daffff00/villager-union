package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HandAnimations;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.entity.HumanoidArm;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The union tablet comes up before the eyes before its screen opens, and goes down again after (see HandAnimations.lift). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class TabletLiftMixin {
	@Inject(method = "applyItemArmTransform", at = @At("TAIL"))
	private void fairtrade$liftTablet(PoseStack poseStack, HumanoidArm arm, float inverseArmHeight, CallbackInfo ci) {
		Matrix4f lift = HandAnimations.lift(arm);
		if (lift != null) {
			poseStack.mulPose(lift);
		}
	}
}
