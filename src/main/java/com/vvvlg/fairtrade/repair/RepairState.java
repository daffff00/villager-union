package com.vvvlg.fairtrade.repair;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

/**
 * An item a master is repairing, stored on the villager (and saved with it).
 *
 * @param id       the repair's number, written on its ticket too
 * @param owner    who brought it, told when it is ready
 * @param item     the item, as it was brought
 * @param paid     emeralds paid for it, given back if the repair is called off
 * @param progress ticks of work done on it
 * @param duration ticks of work it takes
 */
public record RepairState(int id, UUID owner, ItemStack item, int paid, int progress, int duration) {
	public static final Codec<RepairState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.INT.fieldOf("id").forGetter(RepairState::id),
		UUIDUtil.CODEC.fieldOf("owner").forGetter(RepairState::owner),
		ItemStack.CODEC.fieldOf("item").forGetter(RepairState::item),
		Codec.INT.fieldOf("paid").forGetter(RepairState::paid),
		Codec.INT.fieldOf("progress").forGetter(RepairState::progress),
		Codec.INT.fieldOf("duration").forGetter(RepairState::duration)
	).apply(i, (format, id, owner, item, paid, progress, duration) -> new RepairState(id, owner, item, paid, progress, duration)));

	public boolean ready() {
		return this.progress >= this.duration;
	}

	public int ticksLeft() {
		return Math.max(0, this.duration - this.progress);
	}

	public RepairState worked(int ticks) {
		return new RepairState(this.id, this.owner, this.item, this.paid, Math.min(this.duration, this.progress + ticks), this.duration);
	}
}
