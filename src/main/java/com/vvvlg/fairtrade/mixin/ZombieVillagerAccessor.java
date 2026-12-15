package com.vvvlg.fairtrade.mixin;

import java.util.UUID;

import net.minecraft.world.entity.monster.zombie.ZombieVillager;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ZombieVillager.class)
public interface ZombieVillagerAccessor {
	/** The server remembers who used the apple even if they logged out during the cure. */
	@Accessor("conversionStarter")
	@Nullable UUID fairtrade$healer();
}
