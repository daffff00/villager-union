package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** 1.21.1: draws the holiday garlands in the level (see {@link Garlands}), straight into the level's buffers. */
public final class GarlandDrawing {
	private GarlandDrawing() {
	}

	/** The pose stack is relative to the camera. */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return;
		}

		for (Garlands.Piece piece : Garlands.pieces(level, camera)) {
			BlockPos at = BlockPos.containing(piece.at());
			int light = LightTexture.pack(level.getBrightness(LightLayer.BLOCK, at), level.getBrightness(LightLayer.SKY, at));
			poseStack.pushPose();
			poseStack.translate(piece.at().x - camera.x, piece.at().y - camera.y, piece.at().z - camera.z);
			poseStack.mulPose(Axis.YP.rotationDegrees(piece.turn()));
			poseStack.scale(piece.scale(), piece.scale(), piece.scale());
			minecraft.getItemRenderer().renderStatic(Garlands.look(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, poseStack, buffers, level, 0);
			poseStack.popPose();
		}
	}
}
