package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.speech.SpeechVoice;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: how the player chose villagers speak to them, sent when they join and when they change it. Only a
 * choice of two, so a client can't send anything else.
 *
 * @param words  villagers say their lines; else they make sounds, and a neutral line goes over the hotbar
 */
public record VoicePayload(boolean words) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<VoicePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("voice"));

	public static final StreamCodec<RegistryFriendlyByteBuf, VoicePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, VoicePayload::words,
		VoicePayload::new
	);

	public static VoicePayload of(SpeechVoice voice) {
		return new VoicePayload(voice == SpeechVoice.NORMAL);
	}

	public SpeechVoice voice() {
		return this.words ? SpeechVoice.NORMAL : SpeechVoice.IMMERSIVE;
	}

	@Override
	public CustomPacketPayload.Type<VoicePayload> type() {
		return TYPE;
	}
}
