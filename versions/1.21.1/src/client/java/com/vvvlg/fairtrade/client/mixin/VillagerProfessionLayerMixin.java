package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HolidayHats;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.21.1: under the holiday's hat a villager's type and profession textures are drawn trimmed: nothing worn above the
 * eyebrows sticks out from under the holiday's hat, glasses and eye patches stay (see {@link HolidayHats#festive}).
 * A child here has an adult's model and textures, made smaller.
 */
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerProfessionLayerMixin {
	@WrapOperation(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/VillagerProfessionLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;I)V")
	)
	private void fairtrade$holidayHat(EntityModel<?> model, ResourceLocation texture, PoseStack poseStack, MultiBufferSource buffers, int light,
		LivingEntity entity, int color, Operation<Void> original) {
		original.call(model, HolidayHats.wears(entity) ? HolidayHats.festive(texture) : texture, poseStack, buffers, light, entity, color);
	}
}
