package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server, from the tablet's modules screen: put on the module (or feed the lamp the redstone) in this slot of
 * the player's inventory, or take this module off the tablet in the hand. The server checks it all again.
 *
 * @param put    put on from the inventory, else take off
 * @param which  the inventory's slot to put on from, or the module's ordinal to take off
 */
public record TabletFitPayload(boolean put, int which) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TabletFitPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("tablet_fit"));
	public static final StreamCodec<ByteBuf, TabletFitPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, TabletFitPayload::put,
		ByteBufCodecs.VAR_INT, TabletFitPayload::which,
		TabletFitPayload::new
	);

	@Override
	public CustomPacketPayload.Type<TabletFitPayload> type() {
		return TYPE;
	}
}
