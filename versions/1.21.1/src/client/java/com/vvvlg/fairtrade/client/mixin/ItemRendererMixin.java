package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.version.ItemFrames;

import java.util.List;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.21.1: the ledger, the union tablet, the showcases and the mod's papers are drawn from their 26.x item model
 * definitions (ItemFrames): the frames of the hand's animations, the paper on top and the modules on the frame, the
 * showcase of the stack's trade, each model with its own display. The renderer
 * is asked for an item's model, with who holds it, right before it draws it: the holder is kept for the frames, which
 * move only in the player's own hands.
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
	@Unique
	private static boolean fairtrade$drawing;

	@Inject(method = "getModel", at = @At("HEAD"))
	private void fairtrade$holder(ItemStack stack, Level level, LivingEntity holder, int seed, CallbackInfoReturnable<BakedModel> cir) {
		ItemFrames.owner(holder);
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void fairtrade$frames(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
		int overlay, BakedModel model, CallbackInfo ci) {
		if (fairtrade$drawing || stack.isEmpty()) {
			return;
		}

		List<BakedModel> frames = ItemFrames.models(stack, context);
		if (frames == null) {
			return;
		}

		fairtrade$drawing = true;
		try {
			for (BakedModel frame : frames) {
				((ItemRenderer) (Object) this).render(stack, context, leftHand, pose, buffers, light, overlay, frame);
			}
		} finally {
			fairtrade$drawing = false;
		}

		ci.cancel();
	}
}
