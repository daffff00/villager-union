package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server, from the fir's screen: hang an ornament of this kind from the player's inventory at a place of the
 * fir, or take off what hangs there. The server checks it all again.
 *
 * @param foot  the fir's lowest block
 * @param spot  the place on the fir
 * @param kind  the ornament's kind (its ordinal) to hang, or -1 to take off
 */
public record FirHangPayload(BlockPos foot, int spot, int kind) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<FirHangPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("fir_hang"));
	public static final StreamCodec<ByteBuf, FirHangPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, FirHangPayload::foot,
		ByteBufCodecs.VAR_INT, FirHangPayload::spot,
		ByteBufCodecs.VAR_INT, FirHangPayload::kind,
		FirHangPayload::new
	);

	@Override
	public CustomPacketPayload.Type<FirHangPayload> type() {
		return TYPE;
	}
}
