package com.vvvlg.fairtrade.ledger;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A village's rank as the ledger's village page shows it (see {@link com.vvvlg.fairtrade.village.Ranks#view}).
 *
 * @param rank     what the village is ("Market village")
 * @param notes    about the rank it has: the days left to put right what it misses, a rank it lost lately
 * @param heading  what the list is for: "To become a Town", "To stay a Town", or that there is nothing above
 * @param needs    what that rank asks for; only what is missing, for a village below its rank
 * @param giving   what the next list is: "A Town also gives"
 * @param gives    what comes with that rank (for the highest one: with the one it has)
 */
public record RankView(Component rank, List<Component> notes, Component heading, List<Line> needs, Component giving, List<Component> gives) {
	public static final StreamCodec<RegistryFriendlyByteBuf, RankView> STREAM_CODEC = StreamCodec.composite(
		ComponentSerialization.STREAM_CODEC, RankView::rank,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), RankView::notes,
		ComponentSerialization.STREAM_CODEC, RankView::heading,
		Line.STREAM_CODEC.apply(ByteBufCodecs.list()), RankView::needs,
		ComponentSerialization.STREAM_CODEC, RankView::giving,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), RankView::gives,
		RankView::new
	);

	/** One thing a rank asks for, done or not. */
	public record Line(boolean met, Component text) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Line> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, Line::met,
			ComponentSerialization.STREAM_CODEC, Line::text,
			Line::new
		);
	}
}
