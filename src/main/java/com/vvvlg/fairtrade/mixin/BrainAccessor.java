package com.vvvlg.fairtrade.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * An entity's brain as the field has it: null while the entity is being made. {@code getBrain()} isn't to be called
 * then: other mods (Soulbound's possession addon, for one) look into what it returns and crash on null.
 */
@Mixin(LivingEntity.class)
public interface BrainAccessor {
	@Accessor("brain")
	@Nullable Brain<?> fairtrade$brain();
}
