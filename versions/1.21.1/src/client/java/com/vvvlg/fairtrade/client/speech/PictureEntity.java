package com.vvvlg.fairtrade.client.speech;

import com.vvvlg.fairtrade.client.version.Gfx;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 1.21.1's: the entity's own angles, set for the drawing and put back after, as the inventory does it there. */
public final class PictureEntity {
	private PictureEntity() {
	}

	public static void draw(Gfx graphics, int x0, int y0, int x1, int y1, int size, LivingEntity entity, float yaw, float pitch) {
		float body = entity.yBodyRot;
		float yRot = entity.getYRot();
		float xRot = entity.getXRot();
		float head = entity.yHeadRot;
		float headBefore = entity.yHeadRotO;
		entity.yBodyRot = 180.0F;
		entity.setYRot(180.0F + yaw);
		entity.setXRot(pitch);
		entity.yHeadRot = entity.getYRot();
		entity.yHeadRotO = entity.getYRot();
		float scale = entity.getScale();
		Vector3f middle = new Vector3f(0.0F, entity.getBbHeight() / 2.0F + 0.0625F * scale, 0.0F);
		graphics.graphics().enableScissor(x0, y0, x1, y1);
		InventoryScreen.renderEntityInInventory(graphics.graphics(), (x0 + x1) / 2.0F, (y0 + y1) / 2.0F, size / scale, middle,
			new Quaternionf().rotateZ((float) Math.PI), null, entity);
		graphics.graphics().disableScissor();
		entity.yBodyRot = body;
		entity.setYRot(yRot);
		entity.setXRot(xRot);
		entity.yHeadRot = head;
		entity.yHeadRotO = headBefore;
	}
}
