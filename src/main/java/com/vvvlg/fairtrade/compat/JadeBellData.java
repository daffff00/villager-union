package com.vvvlg.fairtrade.compat;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.jspecify.annotations.Nullable;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Jade integration, server side, for a village's bell: what the village is and is called, and what it thinks of the player who looks
 * at it. Jade asks for each viewer on their own, so nobody is told another player's standing. Only loaded when Jade is installed.
 */
public final class JadeBellData implements IServerDataProvider<BlockAccessor> {
	public static final JadeBellData INSTANCE = new JadeBellData();
	public static final Identifier UID = FairTrade.id("bell");
	/** The village's rank and name, as a text component. */
	private static final String VILLAGE = "fairtrade_village_name";

	private JadeBellData() {
	}

	@Override
	public void appendServerData(CompoundTag data, BlockAccessor accessor) {
		if (!ConfigManager.get().enabled || !(accessor.getLevel() instanceof ServerLevel level) || !(accessor.getBlockEntity() instanceof BellBlockEntity)) {
			return;
		}

		Component village = Villages.name(level, accessor.getPosition());
		if (village != null) {
			ComponentSerialization.CODEC.encodeStart(NbtOps.INSTANCE, Ranks.titled(level, accessor.getPosition(), village)).result().ifPresent(tag -> data.put(VILLAGE, tag));
		}

		VillageTrust.describe(data, level, accessor.getPosition(), accessor.getPlayer());
	}

	/** What the village of the bell is called, from what the server sent; null without a name. */
	public static @Nullable Component village(CompoundTag data) {
		Tag tag = data.get(VILLAGE);
		return tag != null ? ComponentSerialization.CODEC.parse(NbtOps.INSTANCE, tag).result().orElse(null) : null;
	}

	@Override
	public Identifier getUid() {
		return UID;
	}
}
