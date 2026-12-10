package com.vvvlg.fairtrade.client.speech;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * An entity drawn in a screen, facing the viewer, its head turned as asked and the body still: as the inventory
 * draws the player, but the game's way tilts the whole body when the head looks down (a nod looked like a fall).
 * 1.21.1 has a file of its own.
 */
public final class PictureEntity {
	private PictureEntity() {
	}

	/**
	 * @param yaw    the head's turn from facing the viewer, degrees
	 * @param pitch  the head's tilt, degrees; down is positive
	 */
	public static void draw(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int size, LivingEntity entity, float yaw, float pitch) {
		EntityRenderState state = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).createRenderState(entity, 1.0F);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180.0F;
			living.yRot = yaw;
			living.xRot = pitch;
			living.boundingBoxWidth /= living.scale;
			living.boundingBoxHeight /= living.scale;
			living.scale = 1.0F;
		}

		Quaternionf facing = new Quaternionf().rotateZ((float) Math.PI);
		Vector3f middle = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.0625F, 0.0F);
		graphics.entity(state, size, middle, facing, new Quaternionf(), x0, y0, x1, y1);
	}
}
