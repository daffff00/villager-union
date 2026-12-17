package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.HolidayMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.speech.SpeechLines;

import java.time.MonthDay;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.jspecify.annotations.Nullable;

/**
 * A holiday, from a datapack file data/&lt;namespace&gt;/fairtrade/holidays/&lt;name&gt;.json: its days by the real date,
 * the discount at every villager, what villagers say to greet a player, and the noon fireworks.
 *
 * @param name       translation key of its name; its greetings are {@code <name>.greeting.1} and on
 * @param from       its first day, "12-20"
 * @param to         its last day, "01-07" (before {@code from}: it runs over the new year)
 * @param discount   off every villager's prices, 0.1 is 10% (the price floor still holds)
 * @param greetings  how many greeting lines it has; 0 for the usual ones
 * @param fireworks  the village bells ring at noon and fireworks go up over them
 * @param colors     the fireworks' colors, "#RRGGBB"
 * @param hat        the item villagers wear on their heads (drawn by the client only), "" for none
 * @param gifts      the loot table of the village's gift, by trust step ("acquaintance", "regular", "one_of_us",
 *                   "keeper"); a step without one gets the next step's below it, once a holiday a player
 * @param fair       what the traders of the holiday's fair sell, one offer each (see {@link HolidayFair})
 * @param garland    the item that hangs over the shops (drawn by the client only), "" for none (see {@link HolidayGarlands})
 * @param snowyGreetings greeting lines about the cold ({@code <name>.snowy_greeting.1} and on), said only by villagers
 *                   of snowy and taiga villages, besides the others
 * @param wares      what wandering traders now and then sell besides their own wares on the holiday (see {@link HolidayWares})
 * @param villageFir a rich village puts up its huge fir by the bell, dressed, while the holiday lasts (see {@link VillageFir})
 */
public record Holiday(String name, MonthDay from, MonthDay to, double discount, int greetings, boolean fireworks, List<Integer> colors, String hat,
	Map<TrustMath.Step, Identifier> gifts, List<HolidayFair.Offer> fair, String garland, int snowyGreetings, HolidayWares.Wares wares,
	boolean villageFir) {
	/** Red, green, gold and white. */
	public static final List<Integer> FESTIVE = List.of(0xB3312C, 0x3B511A, 0xDECF2A, 0xF0F0F0);

	private static final Codec<MonthDay> DAY = Codec.STRING.comapFlatMap(text -> {
		MonthDay day = HolidayMath.parse(text);
		return day != null ? DataResult.success(day) : DataResult.error(() -> "Not a day like 12-24: " + text);
	}, HolidayMath::format);

	private static final Codec<TrustMath.Step> STEP = Codec.STRING.comapFlatMap(text -> {
		for (TrustMath.Step step : TrustMath.Step.values()) {
			if (step != TrustMath.Step.OUTCAST && step.key().equals(text)) {
				return DataResult.success(step);
			}
		}

		return DataResult.error(() -> "Not a trust step like acquaintance: " + text);
	}, TrustMath.Step::key);

	private static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(text -> {
		Integer color = HolidayMath.color(text);
		return color != null ? DataResult.success(color) : DataResult.error(() -> "Not a color like #B3312C: " + text);
	}, color -> String.format("#%06X", color));

	public static final Codec<Holiday> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("name").forGetter(Holiday::name),
		DAY.fieldOf("from").forGetter(Holiday::from),
		DAY.fieldOf("to").forGetter(Holiday::to),
		Codec.doubleRange(0.0, 0.9).optionalFieldOf("discount", 0.0).forGetter(Holiday::discount),
		Codec.intRange(0, 64).optionalFieldOf("greetings", 0).forGetter(Holiday::greetings),
		Codec.BOOL.optionalFieldOf("fireworks", true).forGetter(Holiday::fireworks),
		COLOR.listOf(1, 8).optionalFieldOf("colors", FESTIVE).forGetter(Holiday::colors),
		Codec.STRING.optionalFieldOf("hat", "").forGetter(Holiday::hat),
		Codec.unboundedMap(STEP, Identifier.CODEC).optionalFieldOf("gifts", Map.of()).forGetter(Holiday::gifts),
		HolidayFair.Offer.CODEC.listOf().optionalFieldOf("fair", List.of()).forGetter(Holiday::fair),
		Codec.STRING.optionalFieldOf("garland", "").forGetter(Holiday::garland),
		Codec.intRange(0, 64).optionalFieldOf("snowy_greetings", 0).forGetter(Holiday::snowyGreetings),
		HolidayWares.Wares.CODEC.optionalFieldOf("wares", HolidayWares.Wares.NONE).forGetter(Holiday::wares),
		Codec.BOOL.optionalFieldOf("village_fir", false).forGetter(Holiday::villageFir)
	).apply(i, Holiday::new));

	public HolidayMath.Window window() {
		return new HolidayMath.Window(this.from, this.to);
	}

	/** What the price is multiplied by: 0.9 for 10% off. */
	public double priceMultiplier() {
		return HolidayMath.priceMultiplier(this.discount);
	}

	/** Its greeting lines, or null to greet with the usual ones. */
	public SpeechLines.@Nullable Family greetingLines() {
		return this.greetings > 0 ? new SpeechLines.Family(this.name + ".greeting.", this.greetings) : null;
	}

	/** Its greeting lines for a villager: in a snowy or taiga village the lines about the cold may come up as well. */
	public SpeechLines.@Nullable Family greetingLines(boolean snowy, RandomSource random) {
		if (snowy && this.snowyGreetings > 0 && random.nextInt(this.greetings + this.snowyGreetings) >= this.greetings) {
			return new SpeechLines.Family(this.name + ".snowy_greeting.", this.snowyGreetings);
		}

		return this.greetingLines();
	}
}
