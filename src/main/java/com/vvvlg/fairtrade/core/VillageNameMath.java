package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/**
 * The names of villages, without the game: which list a village's name comes from, which number of it, who may rename it
 * and which name stays when two villages become one.
 */
public final class VillageNameMath {
	/** The list for a village of a type nobody wrote names for. */
	public static final String DEFAULT_TYPE = "plains";

	private VillageNameMath() {
	}

	/**
	 * A village's name: a number in a list of made-up ones, which every player reads in their own language
	 * (fairtrade.village.name.&lt;type&gt;.&lt;index&gt;, from 1), or a player's own words, the same for everybody. The number is
	 * kept under the player's words, to go back to.
	 *
	 * @param type   the list, "" if the village never got a number
	 * @param index  the number in it, from 1
	 * @param text   a player's words, "" for none
	 */
	public record Name(String type, int index, String text) {
		public static final Codec<Name> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("type", "").forGetter(Name::type),
			Codec.INT.optionalFieldOf("index", 0).forGetter(Name::index),
			Codec.STRING.optionalFieldOf("text", "").forGetter(Name::text)
		).apply(instance, Name::new));

		public static Name made(String type, int index) {
			return new Name(type, index, "");
		}

		/** A player chose it. */
		public boolean given() {
			return !this.text.isEmpty();
		}

		public boolean hasNumber() {
			return !this.type.isEmpty() && this.index > 0;
		}

		public Name withText(String words) {
			return new Name(this.type, this.index, words);
		}

		public String key() {
			return "fairtrade.village.name." + this.type + "." + this.index;
		}
	}

	/**
	 * What is kept of a village besides its trust and its union.
	 *
	 * @param id        tells villages apart: far ones may have the same made-up name
	 * @param namedBy   the player who named it, "" for a made-up name
	 * @param namedDay  the day they did, -1 for a made-up name
	 * @param goneDay   the day its bell was first missed, -1 while it stands
	 * @param rank      its rank ({@link RankMath})
	 */
	public record Village(long id, Name name, String namedBy, long namedDay, long goneDay, RankMath.Standing rank) {
		public static final Codec<Village> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			DataFormat.<Village>field(),
			Codec.LONG.optionalFieldOf("id", 0L).forGetter(Village::id),
			Name.CODEC.fieldOf("name").forGetter(Village::name),
			Codec.STRING.optionalFieldOf("named_by", "").forGetter(Village::namedBy),
			Codec.LONG.optionalFieldOf("named_day", -1L).forGetter(Village::namedDay),
			Codec.LONG.optionalFieldOf("gone_day", -1L).forGetter(Village::goneDay),
			RankMath.Standing.CODEC.optionalFieldOf("rank", RankMath.Standing.NONE).forGetter(Village::rank)
		).apply(instance, (format, id, name, namedBy, namedDay, goneDay, rank) -> new Village(id, name, namedBy, namedDay, goneDay, rank)));

		public static Village made(long id, Name name) {
			return new Village(id, name, "", -1L, -1L, RankMath.Standing.NONE);
		}

		public Village goneSince(long day) {
			return day == this.goneDay ? this : new Village(this.id, this.name, this.namedBy, this.namedDay, day, this.rank);
		}

		/** The same village under another name. */
		public Village named(Name name, String by, long day) {
			return new Village(this.id, name, by, day, this.goneDay, this.rank);
		}

		public Village ranked(RankMath.Standing rank) {
			return rank.equals(this.rank) ? this : new Village(this.id, this.name, this.namedBy, this.namedDay, this.goneDay, rank);
		}
	}

	/** Who may rename a village with a name tag at its bell (config villages.rename). */
	public enum RenameRight {
		/** The bell's owner. */
		OWNER,
		/** The owner and the council. */
		COUNCIL,
		OPERATORS,
		NOBODY;

		/** Whether somebody with this standing at the bell may; operators always, unless nobody does. */
		public boolean allows(boolean owner, boolean council, boolean operator) {
			return switch (this) {
				case OWNER -> owner || operator;
				case COUNCIL -> owner || council || operator;
				case OPERATORS -> operator;
				case NOBODY -> false;
			};
		}
	}

	/**
	 * The list a village's name comes from: the type most of its villagers are of, of the types with names; one nobody
	 * wrote names for counts as {@link #DEFAULT_TYPE}. Of two equally many the first by the alphabet. "" with no villagers
	 * or no names.
	 */
	public static String type(Collection<String> villagers, Set<String> known) {
		Map<String, Integer> counts = new TreeMap<>();
		for (String villager : villagers) {
			String type = known.contains(villager) ? villager : DEFAULT_TYPE;
			if (known.contains(type)) {
				counts.merge(type, 1, Integer::sum);
			}
		}

		String most = "";
		for (Map.Entry<String, Integer> entry : counts.entrySet()) {
			if (most.isEmpty() || entry.getValue() > counts.get(most)) {
				most = entry.getKey();
			}
		}

		return most;
	}

	/**
	 * A number from 1 to count that no neighbour has; any number once they have them all.
	 *
	 * @param roll  a random number, not negative
	 */
	public static int pick(int count, Set<Integer> taken, int roll) {
		int free = 0;
		for (int i = 1; i <= count; i++) {
			free += taken.contains(i) ? 0 : 1;
		}

		if (free == 0) {
			return roll % count + 1;
		}

		int left = roll % free;
		for (int i = 1; i <= count; i++) {
			if (!taken.contains(i) && left-- == 0) {
				return i;
			}
		}

		return 1;
	}

	/** A player's words as a name: no formatting or control characters, single spaces. */
	public static String clean(String words) {
		return words.replaceAll("\u00A7.?", "").replaceAll("\\p{Cf}", "").replaceAll("[\\p{Cntrl}\\s\\p{Z}]+", " ").strip();
	}

	/** How many days are left until a village named on that day may be renamed. */
	public static long daysLeft(long namedDay, long today, int days) {
		// A day still to come: the clock was set back since, don't hold the village to it.
		return namedDay < 0L || namedDay > today ? 0L : Math.max(0L, namedDay + days - today);
	}

	/**
	 * The villagers of a bell that is gone came to another: whose name stays. A player's goes before a made-up one, else the
	 * bigger village's; of two as big, the name a player gave the new place, but the made-up name the villagers brought
	 * (the new place most likely just got its own).
	 */
	public static Village merge(@Nullable Village there, Village brought, int adultsThere, int adultsBrought) {
		if (there == null) {
			return brought.goneSince(-1L);
		}

		boolean keep;
		if (there.name().given() != brought.name().given()) {
			keep = there.name().given();
		} else if (adultsThere != adultsBrought) {
			keep = adultsThere > adultsBrought;
		} else {
			keep = there.name().given();
		}

		return (keep ? there : brought).goneSince(-1L);
	}
}
