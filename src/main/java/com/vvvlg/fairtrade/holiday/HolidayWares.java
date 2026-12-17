package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * The holiday's wares (its file's {@code wares}): on a holiday a wandering trader, as it lays out its goods, now and
 * then has a few of these as well, at the top of its list. Fair traders too ({@link HolidayFair}), whose last offer is
 * then swapped for the fair's.
 */
public final class HolidayWares {
	/**
	 * @param chance how likely a trader is to have them, 0 to 1
	 * @param count  how many different ones it then has, at most
	 * @param offers what may be among them, emeralds for an item (as the fair's offers)
	 */
	public record Wares(double chance, int count, List<HolidayFair.Offer> offers) {
		public static final Wares NONE = new Wares(0.0, 0, List.of());
		public static final Codec<Wares> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.doubleRange(0.0, 1.0).optionalFieldOf("chance", 0.0).forGetter(Wares::chance),
			Codec.intRange(0, 16).optionalFieldOf("count", 1).forGetter(Wares::count),
			HolidayFair.Offer.CODEC.listOf().optionalFieldOf("offers", List.of()).forGetter(Wares::offers)
		).apply(i, Wares::new));
	}

	private HolidayWares() {
	}

	/** A wandering trader has just made its offers: on a holiday, now and then some of the holiday's wares go first. */
	public static void add(WanderingTrader trader, ServerLevel level, MerchantOffers offers) {
		Holiday holiday = Holidays.active();
		if (holiday == null) {
			return;
		}

		Wares wares = holiday.wares();
		RandomSource random = trader.getRandom();
		if (wares.offers().isEmpty() || wares.count() <= 0 || random.nextDouble() >= wares.chance()) {
			return;
		}

		List<HolidayFair.Offer> pool = new ArrayList<>(wares.offers());
		Collections.shuffle(pool, new java.util.Random(random.nextLong()));
		int added = 0;
		for (HolidayFair.Offer offer : pool) {
			if (added >= wares.count()) {
				break;
			}

			MerchantOffer made = HolidayFair.offer(level, trader.blockPosition(), offer);
			if (made != null) {
				offers.add(added++, made);
			}
		}
	}
}
