package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.laws.BellLocks;
import com.vvvlg.fairtrade.laws.CrackedBell;
import com.vvvlg.fairtrade.laws.KeptBell;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Saves and loads what {@link BellCrackMixin} adds to a bell. Here and not as the bell's own methods: vanilla's bell has
 * none, and of two mods that each add them (Amendments does) only the first one's are kept. 1.21.1 saves to a tag.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {
	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void fairtrade$loadBell(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
		if ((Object) this instanceof CrackedBell bell) {
			bell.fairtrade$setCracked(tag.getBoolean(CrackedBell.KEY));
			((KeptBell) this).fairtrade$setKeepers(tag.getString(BellLocks.KEY));
		}
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void fairtrade$saveBell(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
		if (CrackedBell.is(this)) {
			tag.putBoolean(CrackedBell.KEY, true);
		}
	}
}
