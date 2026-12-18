package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the players near another: what that player is busy with ({@link com.vvvlg.fairtrade.content.BusyPlayers}),
 * told when it changes and again now and then while it lasts.
 *
 * @param player  the player's entity id
 * @param busy    a {@link com.vvvlg.fairtrade.content.BusyPlayers.Busy}'s ordinal
 */
public record PlayerBusyPayload(int player, int busy) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PlayerBusyPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("player_busy"));
	public static final StreamCodec<ByteBuf, PlayerBusyPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, PlayerBusyPayload::player,
		ByteBufCodecs.VAR_INT, PlayerBusyPayload::busy,
		PlayerBusyPayload::new
	);

	@Override
	public CustomPacketPayload.Type<PlayerBusyPayload> type() {
		return TYPE;
	}
}
