package com.vvvlg.fairtrade.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a stocking remembers: the day of the world on which a gift turns up in it (the world's clock in days, so a day
 * skipped with a command or slept through counts). -1: not worked out yet, as in a stocking placed before this was kept.
 */
public class StockingBlockEntity extends BlockEntity {
	static final String KEY = "ready_day";
	long readyDay = -1;

	public StockingBlockEntity(BlockPos pos, BlockState state) {
		super(FairTradeContent.stockingEntity(), pos, state);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.readyDay = tag.contains(KEY) ? tag.getLong(KEY) : -1L;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putLong(KEY, this.readyDay);
	}
}
