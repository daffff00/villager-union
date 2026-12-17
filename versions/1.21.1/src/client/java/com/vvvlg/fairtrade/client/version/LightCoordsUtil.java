package com.vvvlg.fairtrade.client.version;

import net.minecraft.client.renderer.LightTexture;

/** 26.x's LightCoordsUtil on 1.21.1's LightTexture: a packed light's block part, and the same light with another one. */
public final class LightCoordsUtil {
	private LightCoordsUtil() {
	}

	public static int block(int light) {
		return LightTexture.block(light);
	}

	public static int withBlock(int light, int block) {
		return LightTexture.pack(Math.clamp(block, 0, 15), LightTexture.sky(light));
	}
}
