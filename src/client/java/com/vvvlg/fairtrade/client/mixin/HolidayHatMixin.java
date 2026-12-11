package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.client.HolidayHats;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On a holiday the head layer finds the holiday's hat on a villager's head (see {@link HolidayHats}). */
@Mixin(LivingEntityRenderer.class)
public abstract class HolidayHatMixin {
	@WrapOperation(
		method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack fairtrade$holidayHat(LivingEntity entity, EquipmentSlot slot, Operation<ItemStack> original) {
		return HolidayHats.onHead(entity, slot, original.call(entity, slot));
	}
}
