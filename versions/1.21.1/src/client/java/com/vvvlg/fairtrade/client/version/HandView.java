package com.vvvlg.fairtrade.client.version;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;

/** 26.x's cameraRenderState.hudFov on 1.21.1: the hand is drawn with 70 degrees, a little less under water or lava. */
public final class HandView {
	private HandView() {
	}

	public static float fov(Minecraft minecraft) {
		FogType fluid = minecraft.gameRenderer.getMainCamera().getFluidInCamera();
		if (fluid == FogType.WATER || fluid == FogType.LAVA) {
			return (float) (70.0 * (1.0 + (0.85714287 - 1.0) * minecraft.options.fovEffectScale().get()));
		}

		return 70.0F;
	}
}
