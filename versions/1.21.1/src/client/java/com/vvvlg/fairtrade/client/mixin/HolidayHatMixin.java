package com.vvvlg.fairtrade.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.client.HolidayHats;

import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.21.1: the head layer reads the head slot itself; on a holiday it finds the holiday's hat on a villager (see {@link HolidayHats}). */
@Mixin(CustomHeadLayer.class)
public abstract class HolidayHatMixin {
	@WrapOperation(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack fairtrade$holidayHat(LivingEntity entity, EquipmentSlot slot, Operation<ItemStack> original) {
		return HolidayHats.onHead(entity, slot, original.call(entity, slot));
	}
}
