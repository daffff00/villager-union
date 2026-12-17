package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.winter.FirView;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While a fir is dressed the camera stands before it ({@link FirView}): once the game has put the camera at the eyes
 * for this frame, it is moved there. 26.x places it in alignWithEntity, 1.21.1 in setup (a port rule renames it).
 */
@Mixin(Camera.class)
public abstract class FirCameraMixin {
	@Shadow
	private Vec3 position;
	@Shadow
	private float xRot;
	@Shadow
	private float yRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void fairtrade$beforeTheFir(CallbackInfo ci) {
		FirView.Pose pose = FirView.camera(this.position, this.yRot, this.xRot);
		if (pose != null) {
			this.setRotation(pose.yaw(), pose.pitch());
			this.setPosition(pose.position());
		}
	}
}
