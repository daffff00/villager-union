package com.vvvlg.fairtrade.client.version;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

/**
 * 26.x's numeric item model property, for HandAnimations.Property: 1.21.1 has no such properties, ItemFrames asks it for
 * the frame while it reads the item's definition (assets/fairtrade/items/*.json).
 */
public interface RangeSelectItemModelProperty {
	float get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed);

	MapCodec<? extends RangeSelectItemModelProperty> type();
}
