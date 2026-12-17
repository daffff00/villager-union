package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.version.ModelRotations;

import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.client.renderer.block.model.FaceBakery;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An element turned about all three axes, as 26.x's models turn it (see ModelRotations): its corners turned about its origin. */
@Mixin(FaceBakery.class)
public abstract class FaceBakeryMixin {
	@Inject(method = "applyElementRotation", at = @At("HEAD"), cancellable = true)
	private void fairtrade$threeAxes(Vector3f corner, BlockElementRotation rotation, CallbackInfo ci) {
		Matrix4f turn = rotation != null ? ModelRotations.turn(rotation) : null;
		if (turn != null) {
			Vector3f origin = rotation.origin();
			turn.transformPosition(corner.sub(origin)).add(origin);
			ci.cancel();
		}
	}
}
