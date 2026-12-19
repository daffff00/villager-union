package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player has come to a village (see {@link com.vvvlg.fairtrade.village.Arrivals}). Its name shows at
 * the top of the screen for a moment.
 *
 * @param rank  what the village is ("Town"), over its name; empty for none
 * @param name  what it is called
 */
public record VillageTitlePayload(Component rank, Component name) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<VillageTitlePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("village_title"));

	public static final StreamCodec<RegistryFriendlyByteBuf, VillageTitlePayload> CODEC = StreamCodec.composite(
		ComponentSerialization.TRUSTED_STREAM_CODEC, VillageTitlePayload::rank,
		ComponentSerialization.TRUSTED_STREAM_CODEC, VillageTitlePayload::name,
		VillageTitlePayload::new
	);

	@Override
	public CustomPacketPayload.Type<VillageTitlePayload> type() {
		return TYPE;
	}
}
