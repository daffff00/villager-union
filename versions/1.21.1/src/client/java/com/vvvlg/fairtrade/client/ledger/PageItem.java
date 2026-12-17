package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.version.Submits;

import net.minecraft.world.item.ItemStack;

/** An item printed on a page of the book in the hand (1.21.1: drawn at once through the buffers). */
final class PageItem {
	private PageItem() {
	}

	static void submit(PoseStack poseStack, Submits collector, ItemStack stack, int light) {
		collector.item(poseStack, stack, light);
	}
}
