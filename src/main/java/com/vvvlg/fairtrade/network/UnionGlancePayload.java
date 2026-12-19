package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, while the player holds the union tablet: what its sheet says at a glance, drawn on the item in the
 * hand. Sent when it changes (see {@link com.vvvlg.fairtrade.union.UnionTablet#serverTick}).
 *
 * @param history  the week's points, today's last; empty with no bell near: the sheet is blank
 * @param murmur   the points from which the villagers grumble
 * @param rally    the points from which they plan a rally
 * @param step     the player's step with the village ({@link com.vvvlg.fairtrade.core.TrustMath.Step#key}); "" without trust
 * @param mood     {@link com.vvvlg.fairtrade.union.TabletWords.Mood#key}
 * @param when     {@link com.vvvlg.fairtrade.union.TabletWords.When#key}
 * @param compass  the bell the tablet's compass points to
 * @param village  which village the sheet is about, or with a blank one the village the compass points to
 */
public record UnionGlancePayload(List<Integer> history, int murmur, int rally, String step, String mood, String when,
	Optional<BlockPos> compass, Component village) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UnionGlancePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("union_glance"));
	public static final UnionGlancePayload BLANK = new UnionGlancePayload(List.of(), 1, 1, "", "", "", Optional.empty(), Component.empty());
	private static final int MAX_NUMBERS = 16;
	private static final int MAX_KEY = 64;

	public static final StreamCodec<RegistryFriendlyByteBuf, UnionGlancePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), UnionGlancePayload::history,
		ByteBufCodecs.VAR_INT, UnionGlancePayload::murmur,
		ByteBufCodecs.VAR_INT, UnionGlancePayload::rally,
		ByteBufCodecs.stringUtf8(MAX_KEY), UnionGlancePayload::step,
		ByteBufCodecs.stringUtf8(MAX_KEY), UnionGlancePayload::mood,
		ByteBufCodecs.stringUtf8(MAX_KEY), UnionGlancePayload::when,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs::optional), UnionGlancePayload::compass,
		ComponentSerialization.TRUSTED_STREAM_CODEC, UnionGlancePayload::village,
		UnionGlancePayload::new
	);

	public UnionGlancePayload {
		history = List.copyOf(history.size() > MAX_NUMBERS ? history.subList(history.size() - MAX_NUMBERS, history.size()) : history);
	}

	/** The same with the bell the tablet's compass points to and its village. */
	public UnionGlancePayload pointing(Optional<BlockPos> bell, Component village) {
		return new UnionGlancePayload(this.history, this.murmur, this.rally, this.step, this.mood, this.when, bell, village);
	}

	public boolean blank() {
		return this.history.isEmpty();
	}

	@Override
	public CustomPacketPayload.Type<UnionGlancePayload> type() {
		return TYPE;
	}
}
