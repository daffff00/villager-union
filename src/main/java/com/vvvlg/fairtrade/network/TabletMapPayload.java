package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The village from above for the map page of the union tablet, as a vanilla map draws it: a square of {@code 2 * radius
 * + 1} blocks round the bell, north up, row by row. {@code colors} are vanilla's packed map colors (0: not known, the
 * chunk not loaded); {@code shops} marks the columns of each shop's house, 1 for the first place of the tablet's map,
 * 2 for the next and so on, 0 for none: the tablet draws their outlines.
 */
public record TabletMapPayload(BlockPos bell, int radius, byte[] colors, byte[] shops) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TabletMapPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("tablet_map"));
	/** At most 64 blocks round the bell: 129 by 129. */
	public static final int MOST_RADIUS = 64;
	private static final int MOST_BYTES = (2 * MOST_RADIUS + 1) * (2 * MOST_RADIUS + 1);
	public static final StreamCodec<ByteBuf, TabletMapPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, TabletMapPayload::bell,
		ByteBufCodecs.VAR_INT, TabletMapPayload::radius,
		ByteBufCodecs.byteArray(MOST_BYTES), TabletMapPayload::colors,
		ByteBufCodecs.byteArray(MOST_BYTES), TabletMapPayload::shops,
		TabletMapPayload::new
	);

	public int size() {
		return 2 * this.radius + 1;
	}

	/** Whether it holds as many of each as its size says: a payload from elsewhere might not. */
	public boolean whole() {
		return this.radius > 0 && this.radius <= MOST_RADIUS && this.colors.length == this.size() * this.size() && this.shops.length == this.colors.length;
	}

	@Override
	public CustomPacketPayload.Type<TabletMapPayload> type() {
		return TYPE;
	}
}
