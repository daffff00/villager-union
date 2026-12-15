package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.holiday.HolidayGarlands.Garland;

import io.netty.buffer.ByteBuf;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the holiday garlands near the player, all of them each time something changed. The client draws the
 * item there; nothing is placed in the world.
 *
 * @param item      what a garland looks like, an item id
 * @param dimension where they hang
 */
public record GarlandsPayload(String item, Identifier dimension, List<Garland> garlands) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<GarlandsPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("garlands"));
	private static final StreamCodec<ByteBuf, Garland> GARLAND = StreamCodec.composite(
		BlockPos.STREAM_CODEC, Garland::over,
		ByteBufCodecs.BOOL, Garland::alongX,
		ByteBufCodecs.VAR_INT, Garland::roof,
		Direction.STREAM_CODEC, Garland::face,
		ByteBufCodecs.VAR_INT, Garland::left,
		ByteBufCodecs.VAR_INT, Garland::right,
		Garland::new
	);
	public static final StreamCodec<ByteBuf, GarlandsPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, GarlandsPayload::item,
		Identifier.STREAM_CODEC, GarlandsPayload::dimension,
		GARLAND.apply(ByteBufCodecs.list(64)), GarlandsPayload::garlands,
		GarlandsPayload::new
	);

	@Override
	public CustomPacketPayload.Type<GarlandsPayload> type() {
		return TYPE;
	}
}
