package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.HolidayHatState;
import com.vvvlg.fairtrade.client.HolidayHats;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Under the holiday's hat an adult villager's type and profession textures are drawn trimmed: nothing worn above the
 * eyebrows sticks out from under the holiday's hat, glasses and eye patches stay (see {@link HolidayHats#festive}).
 * A child loses its own hat whole instead (VillagerModelMixin).
 */
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerProfessionLayerMixin {
	@WrapOperation(
		method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/VillagerProfessionLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/Model;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;II)V")
	)
	private void fairtrade$holidayHat(Model<?> model, Identifier texture, PoseStack poseStack, SubmitNodeCollector collector, int light,
		LivingEntityRenderState state, int color, int order, Operation<Void> original) {
		boolean festive = !state.isBaby && state instanceof HolidayHatState worn && worn.fairtrade$holidayHat();
		original.call(model, festive ? HolidayHats.festive(texture) : texture, poseStack, collector, light, state, color, order);
	}
}
