package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player did on a repair's form (closing it sends nothing).
 *
 * @param villager   the master's entity id
 * @param id         the repair's number, from the ticket; 0 when handing the item over
 * @param action     {@link #HAND_OVER}, {@link #RECEIVE} or {@link #CALL_OFF}
 * @param signature  the signature on the line signed, see {@link Signature}; empty to call off
 */
public record RepairAnswerPayload(int villager, int id, int action, List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RepairAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("repair_answer"));
	/** Signed the master's price: the item and the emeralds go to it. */
	public static final int HAND_OVER = 0;
	/** Signed for the repaired item. */
	public static final int RECEIVE = 1;
	/** Called the repair off: the item and the emeralds come back. */
	public static final int CALL_OFF = 2;

	public static final StreamCodec<RegistryFriendlyByteBuf, RepairAnswerPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, RepairAnswerPayload::villager,
		ByteBufCodecs.VAR_INT, RepairAnswerPayload::id,
		ByteBufCodecs.VAR_INT, RepairAnswerPayload::action,
		Signature.CODEC, RepairAnswerPayload::signature,
		RepairAnswerPayload::new
	);

	@Override
	public CustomPacketPayload.Type<RepairAnswerPayload> type() {
		return TYPE;
	}
}
