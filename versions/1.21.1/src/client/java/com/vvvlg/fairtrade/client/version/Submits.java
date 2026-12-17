package com.vvvlg.fairtrade.client.version;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 26.x's SubmitNodeCollector (and its OrderedSubmitNodeCollector) over 1.21.1's buffers, for the shared drawing in the
 * hand (TabletInHand, LedgerInHand, SheetInk, TabletFittings, TabletBell). 26.x draws what is submitted in the order of
 * its layer; here each piece is drawn as it comes, which is the order the shared code submits it in: the buffers are
 * flushed after each, so a layer is painted over the one before it.
 */
public final class Submits {
	private final MultiBufferSource buffers;

	public Submits(MultiBufferSource buffers) {
		this.buffers = buffers;
	}

	/** 26.x's layers: here the order of the calls is the order of the layers. */
	public Submits order(int layer) {
		return this;
	}

	public void submitCustomGeometry(PoseStack poseStack, RenderType type, CustomGeometryRenderer renderer) {
		renderer.render(poseStack.last(), this.buffers.getBuffer(type));
		this.flush();
	}

	public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light,
		int color, int background, int outline) {
		Minecraft.getInstance().font.drawInBatch(text, x, y, color, shadow, poseStack.last().pose(), this.buffers, mode, background, light);
		this.flush();
	}

	/** 26.x's MapRenderer.render with an extracted state: the map, drawn 128 pixels wide from the pose's corner. */
	public void map(MapRenderState map, PoseStack poseStack, boolean active, int light) {
		if (map.id() != null && map.data() != null) {
			Minecraft.getInstance().gameRenderer.getMapRenderer().render(poseStack, this.buffers, map.id(), map.data(), active, light);
			this.flush();
		}
	}

	/** An item as an inventory shows it, its middle at the pose's corner, a unit across (the ledger's printed pages). */
	public void item(PoseStack poseStack, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.getItemRenderer().renderStatic(stack, ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY, poseStack, this.buffers,
			minecraft.level, 0);
		this.flush();
	}

	private void flush() {
		if (this.buffers instanceof MultiBufferSource.BufferSource source) {
			source.endBatch();
		}
	}

	@FunctionalInterface
	public interface CustomGeometryRenderer {
		void render(PoseStack.Pose pose, VertexConsumer buffer);
	}
}
