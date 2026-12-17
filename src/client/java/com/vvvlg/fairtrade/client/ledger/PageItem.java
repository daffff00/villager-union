package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * An item printed on a page of the book in the hand, as an inventory shows it: the pose puts its middle on the page, a
 * unit across. 26.x submits it; 1.21.1 has a file of its own.
 */
final class PageItem {
	private PageItem() {
	}

	static void submit(PoseStack poseStack, SubmitNodeCollector collector, ItemStack stack, int light) {
		Minecraft minecraft = Minecraft.getInstance();
		// A state of its own: what is submitted is drawn later, after the next item has been looked up.
		ItemStackRenderState state = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, minecraft.level, null, 0);
		state.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
	}
}
