package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.version.PoseBridge;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** Draws the holiday garlands in the level (see {@link Garlands}); 1.21.1 has its own. */
public final class GarlandDrawing {
	private GarlandDrawing() {
	}

	/** The pose stack is relative to the camera. */
	public static void submit(SubmitNodeCollector collector, PoseStack poseStack, Vec3 camera) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		List<Garlands.Piece> pieces = level == null ? List.of() : Garlands.pieces(level, camera);
		if (pieces.isEmpty()) {
			return;
		}

		ItemStackRenderState item = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForTopItem(item, Garlands.look(), ItemDisplayContext.NONE, level, null, 0);
		for (Garlands.Piece piece : pieces) {
			BlockPos at = BlockPos.containing(piece.at());
			int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, at), level.getBrightness(LightLayer.SKY, at));
			poseStack.pushPose();
			poseStack.translate(piece.at().x - camera.x, piece.at().y - camera.y, piece.at().z - camera.z);
			PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(piece.turn()));
			poseStack.scale(piece.scale(), piece.scale(), piece.scale());
			item.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
	}
}
