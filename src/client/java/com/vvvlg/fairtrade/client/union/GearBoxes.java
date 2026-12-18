package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.resources.Identifier;

/**
 * Coloured boxes for the little 3D fittings on the tablet in the hand (the bell, the antenna, the map): each face a
 * little darker by the way it looks, drawn both ways round, on a white texture.
 */
final class GearBoxes {
	static final Identifier WHITE = FairTrade.id("textures/misc/white.png");
	private static final float[] SHADES = {0.62F, 1.0F, 0.8F, 0.8F, 0.7F, 0.7F};
	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private int light;
	private float shiftX;
	private float shiftZ;

	GearBoxes(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		this.pose = pose;
		this.buffer = buffer;
		this.light = light;
	}

	/** Where the boxes added next are centred across, round their up axis. */
	void at(float x, float z) {
		this.shiftX = x;
		this.shiftZ = z;
	}

	/** The light of the boxes added next (a glowing stone is lit by itself). */
	void light(int light) {
		this.light = light;
	}

	/** A box half this wide each way across, from bottom to top. */
	void add(float halfX, float bottom, float halfZ, float top, int argb) {
		this.box(this.shiftX - halfX, bottom, this.shiftZ - halfZ, this.shiftX + halfX, top, this.shiftZ + halfZ, argb);
	}

	/** A box between two corners. */
	void box(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
		float[][][] faces = {
			{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}},
			{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}},
			{{x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}},
			{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}},
			{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}},
			{{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}}};
		for (int face = 0; face < faces.length; face++) {
			int color = shaded(argb, SHADES[face]);
			for (int corner = 0; corner < 8; corner++) {
				float[] at = faces[face][corner < 4 ? corner : 7 - corner];
				this.buffer.addVertex(this.pose, at[0], at[1], at[2]).setColor(color).setUv(0.5F, 0.5F).setLight(this.light);
			}
		}
	}

	/**
	 * Something round along the up axis, from bottom to top: two crossed boxes and a square between them, their outline
	 * stepping round a circle of this radius.
	 */
	void round(float radius, float bottom, float top, int argb) {
		float cut = radius * 0.41F;
		this.add(radius, bottom, cut, top, argb);
		this.add(cut, bottom, radius, top, argb);
		this.add(radius * 0.71F, bottom, radius * 0.71F, top, argb);
	}

	private static int shaded(int argb, float shade) {
		int red = (int) ((argb >> 16 & 0xFF) * shade);
		int green = (int) ((argb >> 8 & 0xFF) * shade);
		int blue = (int) ((argb & 0xFF) * shade);
		return argb & 0xFF000000 | red << 16 | green << 8 | blue;
	}
}
