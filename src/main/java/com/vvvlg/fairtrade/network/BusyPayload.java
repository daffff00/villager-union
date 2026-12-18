package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player is busy with now (the tablet up, the ledger open, a fir dressed, or nothing), for
 * the players near to see it ({@link com.vvvlg.fairtrade.content.BusyPlayers}). The server checks it again.
 *
 * @param busy  a {@link com.vvvlg.fairtrade.content.BusyPlayers.Busy}'s ordinal
 * @param fir   the fir's lowest block, while one is dressed (else any)
 */
public record BusyPayload(int busy, BlockPos fir) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BusyPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("busy"));
	public static final StreamCodec<ByteBuf, BusyPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, BusyPayload::busy,
		BlockPos.STREAM_CODEC, BusyPayload::fir,
		BusyPayload::new
	);

	@Override
	public CustomPacketPayload.Type<BusyPayload> type() {
		return TYPE;
	}
}
