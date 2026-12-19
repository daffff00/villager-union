package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The ranks of villages, without the game: what a rank asks for, which one a village has earned, and how it rises and
 * falls. The ranks go up one by one: a village holds a rank once it has all that this one and those below ask for; the
 * lowest one it has anyway. It rises at once and falls only after a few days in a row below, one rank at a time. Nothing
 * is taken from anybody for a lower rank: what a rank gives is all there is to it.
 */
public final class RankMath {
	/** Any number of prisoners. */
	public static final int ANY = -1;
	/** Days without a rally of a village that has never rallied. */
	public static final long NEVER = 1_000_000L;

	private RankMath() {
	}

	/** Shops of this level or a better one a rank asks for (1 stall, 2 shop, 3 store). */
	public record Shops(int tier, int count) {
		public static final Codec<Shops> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(1, 3).fieldOf("tier").forGetter(Shops::tier),
			Codec.intRange(1, 256).fieldOf("count").forGetter(Shops::count)
		).apply(i, Shops::new));
	}

	/**
	 * What a village of the rank gets.
	 *
	 * @param traderChance  the chance of a wandering trader on a market day is multiplied by this
	 * @param traderEvery   on every this many market days a trader comes for sure, 0 for none
	 * @param villageFir    the village puts up its huge fir on a holiday that has one, as a rich village does
	 * @param fair          the fair at its bell on the last day of the month ("fairtrade:town", a file of fairtrade/fairs), "" for none
	 */
	public record Perks(double traderChance, int traderEvery, boolean villageFir, String fair) {
		public static final Perks NONE = new Perks(1.0, 0, false, "");
		public static final Codec<Perks> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.doubleRange(0.0, 100.0).optionalFieldOf("trader_chance", 1.0).forGetter(Perks::traderChance),
			Codec.intRange(0, 1000).optionalFieldOf("trader_every", 0).forGetter(Perks::traderEvery),
			Codec.BOOL.optionalFieldOf("village_fir", false).forGetter(Perks::villageFir),
			Codec.STRING.optionalFieldOf("fair", "").forGetter(Perks::fair)
		).apply(i, Perks::new));
	}

	/**
	 * A rank, a file of fairtrade/village_ranks.
	 *
	 * @param order                its place among the ranks, the lowest first
	 * @param name                 the language key of its name
	 * @param adults               grown-up villagers
	 * @param professions          different professions with a shop of {@code professionTier} or better
	 * @param requiredProfessions  professions that have to be among them
	 * @param shops                how many shops of which level
	 * @param laws                 the village has laws at its bell
	 * @param board                a market board by the bell
	 * @param maxPrisoners         villagers locked up or in a boat at most, {@link #ANY} for no limit
	 * @param quietDays            days since the last rally; asked for to rise, not to stay
	 * @param advancement          for the village's own near it when it rises to this rank, "" for none
	 * @param fallAdvancement      for them when it falls from this rank, "" for none
	 */
	public record Rank(int order, String name, int adults, int professions, int professionTier, List<String> requiredProfessions, List<Shops> shops,
		boolean laws, boolean board, int maxPrisoners, int quietDays, Perks perks, String advancement, String fallAdvancement) {
		public static final Codec<Rank> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("order").forGetter(Rank::order),
			Codec.STRING.fieldOf("name").forGetter(Rank::name),
			Codec.intRange(0, 1000).optionalFieldOf("adults", 0).forGetter(Rank::adults),
			Codec.intRange(0, 100).optionalFieldOf("professions", 0).forGetter(Rank::professions),
			Codec.intRange(1, 3).optionalFieldOf("profession_tier", 1).forGetter(Rank::professionTier),
			Codec.STRING.listOf().optionalFieldOf("required_professions", List.of()).forGetter(Rank::requiredProfessions),
			Shops.CODEC.listOf().optionalFieldOf("shops", List.of()).forGetter(Rank::shops),
			Codec.BOOL.optionalFieldOf("laws", false).forGetter(Rank::laws),
			Codec.BOOL.optionalFieldOf("board", false).forGetter(Rank::board),
			Codec.intRange(ANY, 1000).optionalFieldOf("max_prisoners", ANY).forGetter(Rank::maxPrisoners),
			Codec.intRange(0, 1000).optionalFieldOf("quiet_days", 0).forGetter(Rank::quietDays),
			Perks.CODEC.optionalFieldOf("perks", Perks.NONE).forGetter(Rank::perks),
			Codec.STRING.optionalFieldOf("advancement", "").forGetter(Rank::advancement),
			Codec.STRING.optionalFieldOf("fall_advancement", "").forGetter(Rank::fallAdvancement)
		).apply(i, Rank::new));
	}

	/** A villager's shop: whose trade and how good (1 stall, 2 shop, 3 store). */
	public record Shop(String profession, int tier) {
	}

	/**
	 * A village as it was counted.
	 *
	 * @param laws       it has laws, or this server has none to have
	 * @param board      it has a market board, or this server has none
	 * @param quietDays  days since its last rally, {@link #NEVER} without one
	 */
	public record Facts(int adults, List<Shop> shops, boolean laws, boolean board, int prisoners, long quietDays) {
		/** How many different professions have a shop of this level or better. */
		int professions(int tier) {
			Set<String> found = new HashSet<>();
			for (Shop shop : this.shops) {
				if (shop.tier() >= tier) {
					found.add(shop.profession());
				}
			}

			return found.size();
		}

		boolean hasShop(String profession, int tier) {
			return this.shops.stream().anyMatch(shop -> shop.tier() >= tier && shop.profession().equals(profession));
		}

		int shops(int tier) {
			return (int) this.shops.stream().filter(shop -> shop.tier() >= tier).count();
		}
	}

	/** What a rank can ask for, in the order a player reads it. */
	public enum Kind {
		ADULTS, PROFESSIONS, PROFESSION, SHOPS, LAWS, BOARD, PRISONERS, QUIET_DAYS
	}

	/**
	 * One thing a rank asks for, and how far the village is.
	 *
	 * @param have        how many there are, never more than asked for (prisoners: how many there are)
	 * @param want        how many are asked for (prisoners: how many may be)
	 * @param tier        the level of the shops it is about, 0 for none
	 * @param profession  the profession it is about, "" for none
	 */
	public record Need(Kind kind, long have, long want, int tier, String profession, boolean met) {
		private static Need count(Kind kind, long have, long want, int tier) {
			return new Need(kind, Math.min(have, want), want, tier, "", have >= want);
		}
	}

	/** All that a rank asks for, what the village has already too. */
	public static List<Need> needs(Rank rank, Facts facts) {
		List<Need> needs = new ArrayList<>();
		if (rank.adults() > 0) {
			needs.add(Need.count(Kind.ADULTS, facts.adults(), rank.adults(), 0));
		}

		if (rank.professions() > 0) {
			needs.add(Need.count(Kind.PROFESSIONS, facts.professions(rank.professionTier()), rank.professions(), rank.professionTier()));
		}

		for (String profession : rank.requiredProfessions()) {
			boolean has = facts.hasShop(profession, rank.professionTier());
			needs.add(new Need(Kind.PROFESSION, has ? 1 : 0, 1, rank.professionTier(), profession, has));
		}

		for (Shops shops : rank.shops()) {
			needs.add(Need.count(Kind.SHOPS, facts.shops(shops.tier()), shops.count(), shops.tier()));
		}

		if (rank.laws()) {
			needs.add(Need.count(Kind.LAWS, facts.laws() ? 1 : 0, 1, 0));
		}

		if (rank.board()) {
			needs.add(Need.count(Kind.BOARD, facts.board() ? 1 : 0, 1, 0));
		}

		if (rank.maxPrisoners() != ANY) {
			needs.add(new Need(Kind.PRISONERS, facts.prisoners(), rank.maxPrisoners(), 0, "", facts.prisoners() <= rank.maxPrisoners()));
		}

		if (rank.quietDays() > 0) {
			needs.add(Need.count(Kind.QUIET_DAYS, facts.quietDays(), rank.quietDays(), 0));
		}

		return needs;
	}

	/**
	 * The things a village misses for a rank: of this rank and of those below it.
	 *
	 * @param held  the rank the village has, -1 for none: to stay there it may rally
	 */
	public static List<Need> missing(List<Rank> ranks, int rank, int held, Facts facts) {
		List<Need> missing = new ArrayList<>();
		for (int i = 1; i <= rank; i++) {
			for (Need need : needs(ranks.get(i), facts)) {
				if (!need.met() && !(i <= held && need.kind() == Kind.QUIET_DAYS)) {
					// Asked for by a lower rank too, with a smaller number: the higher one is what counts.
					missing.removeIf(other -> other.kind() == need.kind() && other.tier() == need.tier() && other.profession().equals(need.profession()));
					missing.add(need);
				}
			}
		}

		return missing;
	}

	/**
	 * The rank a village has earned, as its place in the list; the lowest one it always has. -1 for no ranks at all.
	 *
	 * @param held  the rank it has, -1 for none
	 */
	public static int reached(List<Rank> ranks, int held, Facts facts) {
		int reached = ranks.isEmpty() ? -1 : 0;
		while (reached + 1 < ranks.size() && missing(ranks, reached + 1, held, facts).isEmpty()) {
			reached++;
		}

		return reached;
	}

	/**
	 * The rank a village has, as it is kept with it.
	 *
	 * @param rank     the id of the rank, "" before the first count
	 * @param since    the day it got it
	 * @param below    how many days in a row it was counted below it, 0 for none
	 * @param counted  the day it was last counted, -1 for never
	 * @param rallied  the day of its last rally, -1 for none
	 * @param fell     the rank it had before it fell to this one, "" if it rose to it
	 */
	public record Standing(String rank, long since, int below, long counted, long rallied, String fell) {
		public static final Standing NONE = new Standing("", -1L, 0, -1L, -1L, "");
		public static final Codec<Standing> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.<Standing>field(),
			Codec.STRING.optionalFieldOf("id", "").forGetter(Standing::rank),
			Codec.LONG.optionalFieldOf("since", -1L).forGetter(Standing::since),
			Codec.INT.optionalFieldOf("below", 0).forGetter(Standing::below),
			Codec.LONG.optionalFieldOf("counted", -1L).forGetter(Standing::counted),
			Codec.LONG.optionalFieldOf("rallied", -1L).forGetter(Standing::rallied),
			Codec.STRING.optionalFieldOf("fell", "").forGetter(Standing::fell)
		).apply(i, (format, rank, since, below, counted, rallied, fell) -> new Standing(rank, since, below, counted, rallied, fell)));

		public Standing ralliedOn(long day) {
			return day == this.rallied ? this : new Standing(this.rank, this.since, this.below, this.counted, day, this.fell);
		}

		/** Days without a rally; a rally on a day still to come (the clock was set back) counts as one today. */
		public long quietDays(long today) {
			return this.rallied < 0L ? NEVER : Math.max(0L, today - this.rallied);
		}

		/** A rank given by hand, as if the village had just risen to it. */
		public Standing given(String rank, long today) {
			return new Standing(rank, today, 0, today, this.rallied, "");
		}
	}

	/**
	 * A village's rank after it was counted. It rises to what it has earned at once, but not while it rallies or boycotts
	 * somebody. Below its rank it has {@code fallDays} days to put that right, days nobody counted it are not among them;
	 * then it goes down by one rank, and has as many days again for the next.
	 *
	 * @param ids       the ids of the ranks, the lowest first
	 * @param reached   the rank it has earned, {@link #reached}
	 * @param unrest    a rally or a boycott is on
	 */
	public static Standing counted(List<String> ids, Standing now, int reached, boolean unrest, long today, int fallDays) {
		int held = ids.indexOf(now.rank());
		if (held < 0) {
			// Counted for the first time, or a data pack took its rank away.
			return new Standing(ids.get(reached), today, 0, today, now.rallied(), "");
		}

		if (reached > held && !unrest) {
			return new Standing(ids.get(reached), today, 0, today, now.rallied(), "");
		}

		if (reached >= held) {
			return new Standing(now.rank(), now.since(), 0, today, now.rallied(), now.fell());
		}

		int below = now.below() == 0 ? 1 : now.counted() == today ? now.below() : now.below() + 1;
		return below > fallDays ? new Standing(ids.get(held - 1), today, reached < held - 1 ? 1 : 0, today, now.rallied(), now.rank())
			: new Standing(now.rank(), now.since(), below, today, now.rallied(), now.fell());
	}

	/** How many days a village below its rank has left to put it right, today among them. */
	public static int daysLeft(Standing standing, int fallDays) {
		return Math.max(0, fallDays - standing.below() + 1);
	}

	/**
	 * Two villages become one: the higher rank stays (if the new village hasn't earned it, it has its days), the last rally
	 * of either counts.
	 */
	public static Standing merge(List<String> ids, Standing there, Standing brought) {
		Standing higher = ids.indexOf(brought.rank()) > ids.indexOf(there.rank()) ? brought : there;
		return higher.ralliedOn(Math.max(there.rallied(), brought.rallied()));
	}

	/** The place of the rank in the list; empty if there is no such rank (any more). */
	public static Optional<Integer> place(List<String> ids, Standing standing) {
		int place = ids.indexOf(standing.rank());
		return place < 0 ? Optional.empty() : Optional.of(place);
	}
}
