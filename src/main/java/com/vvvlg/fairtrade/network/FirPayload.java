package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: opens (or brings up to date) the screen to dress a fir.
 *
 * @param foot    the fir's lowest block
 * @param height  how many blocks tall it is: 1 to 3
 * @param hung    by place on the fir, the ornament that hangs there (its kind's ordinal), or -1
 */
public record FirPayload(BlockPos foot, int height, byte[] hung) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<FirPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("fir"));
	public static final StreamCodec<ByteBuf, FirPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, FirPayload::foot,
		ByteBufCodecs.VAR_INT, FirPayload::height,
		ByteBufCodecs.byteArray(64), FirPayload::hung,
		FirPayload::new
	);

	@Override
	public CustomPacketPayload.Type<FirPayload> type() {
		return TYPE;
	}
}
