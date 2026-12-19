package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * A fair at a village's bell: a holiday's, or a town's own from a datapack file
 * data/&lt;namespace&gt;/fairtrade/fairs/&lt;name&gt;.json (a village rank names it, {@link TownFairs}).
 *
 * @param name       translation key of its name
 * @param traders    how many traders come, each with another offer
 * @param hat        the item they wear on their heads, "" for none
 * @param fireworks  the bell rings at noon of its day and fireworks go up
 * @param colors     the fireworks' colors, "#RRGGBB"
 * @param opened     translation key of the line players near read when it comes, with its name as %s
 * @param offers     what they sell besides a wandering trader's wares, one offer each
 */
public record Fair(String name, int traders, String hat, boolean fireworks, List<Integer> colors, String opened,
	List<HolidayFair.Offer> offers) {
	public static final Codec<Fair> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("name").forGetter(Fair::name),
		Codec.intRange(1, 8).optionalFieldOf("traders", 2).forGetter(Fair::traders),
		Codec.STRING.optionalFieldOf("hat", "").forGetter(Fair::hat),
		Codec.BOOL.optionalFieldOf("fireworks", true).forGetter(Fair::fireworks),
		Holiday.COLOR.listOf(1, 8).optionalFieldOf("colors", Holiday.FESTIVE).forGetter(Fair::colors),
		Codec.STRING.optionalFieldOf("opened", "fairtrade.fair.opened").forGetter(Fair::opened),
		HolidayFair.Offer.CODEC.listOf().fieldOf("offers").forGetter(Fair::offers)
	).apply(i, Fair::new));

	/** The holiday's own fair, with this many traders. */
	public static Fair of(Holiday holiday, int traders) {
		return new Fair(holiday.name(), traders, holiday.hat(), holiday.fireworks(), holiday.colors(), "fairtrade.holiday.fair.opened", holiday.fair());
	}
}
