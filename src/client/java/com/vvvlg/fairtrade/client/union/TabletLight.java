package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModules;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;

/** How well the union tablet can be seen: by the world's light where the player is, or by the lamp on the tablet. */
final class TabletLight {
	private static final double FULL = 15.0;
	/** The sheet goes this dark without any light: not wholly black. */
	private static final double DARKEST = 0.97;
	/** It can't be read any more. */
	private static final double UNREADABLE = 0.9;

	private TabletLight() {
	}

	/** How dark the tablet's sheet is on a screen of its own, 0 to nearly 1, as the shade to lay over it. */
	static double darkness() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || !ConfigManager.get().rallies.tabletNeedsLight) {
			return 0.0;
		}

		BlockPos eyes = BlockPos.containing(minecraft.player.getEyePosition());
		// 1.21.1 doesn't count the night on the client: there the port works it out (port.java.replace).
		int light = Math.max(minecraft.level.getBrightness(LightLayer.BLOCK, eyes),
			minecraft.level.getBrightness(LightLayer.SKY, eyes) - minecraft.level.getSkyDarken());
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack held = minecraft.player.getItemInHand(hand);
			if (FairTradeContent.isUnionTablet(held)) {
				light = Math.max(light, TabletModules.light(held));
			}
		}

		return DARKEST * Math.pow(1.0 - Math.min(FULL, light) / FULL, 1.5);
	}

	/** Too dark to read: what is under the mouse isn't told either. */
	static boolean unreadable() {
		return darkness() > UNREADABLE;
	}
}
