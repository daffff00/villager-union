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
 * @param height  how many blocks tall it is: 1, 2, 4 or 8
 * @param hung    by place on the fir, the ornament that hangs there (its kind's ordinal, plus {@link #VILLAGE} if the
 *                village hung it and it stays on), or -1
 */
public record FirPayload(BlockPos foot, int height, byte[] hung) implements CustomPacketPayload {
	/** Added to an ornament's kind in {@link #hung} when it is the village's. */
	public static final int VILLAGE = 0x40;
	public static final CustomPacketPayload.Type<FirPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("fir"));
	public static final StreamCodec<ByteBuf, FirPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, FirPayload::foot,
		ByteBufCodecs.VAR_INT, FirPayload::height,
		ByteBufCodecs.byteArray(256), FirPayload::hung,
		FirPayload::new
	);

	@Override
	public CustomPacketPayload.Type<FirPayload> type() {
		return TYPE;
	}
}
