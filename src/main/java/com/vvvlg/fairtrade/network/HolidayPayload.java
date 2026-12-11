package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: what villagers wear on their heads for the holiday that is on, as an item id ("" for nothing).
 * Sent when a player joins and whenever it changes; the client draws it, nothing is saved or given.
 */
public record HolidayPayload(String hat) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<HolidayPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("holiday"));
	public static final StreamCodec<ByteBuf, HolidayPayload> CODEC = ByteBufCodecs.STRING_UTF8.map(HolidayPayload::new, HolidayPayload::hat);

	@Override
	public CustomPacketPayload.Type<HolidayPayload> type() {
		return TYPE;
	}
}
