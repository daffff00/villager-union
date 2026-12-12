package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vvvlg.fairtrade.client.HolidayHats;

import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.VillagerHeadModel;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.21.1: the profession layer shows the villager's own hat again (hatVisible(true)) for the type's and the profession's
 * textures; under the holiday's hat it stays hidden (see VillagerModelMixin and {@link HolidayHats}).
 */
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerProfessionLayerMixin {
	@WrapOperation(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/VillagerHeadModel;hatVisible(Z)V")
	)
	private void fairtrade$holidayHat(VillagerHeadModel model, boolean visible, Operation<Void> original, @Local(argsOnly = true) LivingEntity entity) {
		original.call(model, visible);
		if (visible && model instanceof HeadedModel headed && HolidayHats.wears(entity)) {
			HolidayHats.showOwnHat(headed.getHead(), false);
		}
	}
}
