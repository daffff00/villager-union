package com.vvvlg.fairtrade.core;

/** What a repair at a master costs and how long it takes (see {@code Repairs}). */
public final class RepairMath {
	/** A villager's working hour, in ticks. */
	public static final int WORK_HOUR = 1000;
	/** The shortest repair: a scratch still takes a while. */
	public static final int MIN_TICKS = 200;

	private RepairMath() {
	}

	/** What the item is made of, for the price. */
	public enum Material {
		/** Wood, leather, stone, gold, copper, and whatever else is cheap: a shield, a turtle shell. */
		CHEAP,
		/** Iron and chainmail, shears. */
		IRON,
		DIAMOND,
		/** Masters don't know this one: refused. */
		NETHERITE
	}

	/** By the item's name, e.g. "diamond_sword"; things the names don't tell are iron's price. */
	public static Material material(String path) {
		if (path.startsWith("netherite_")) {
			return Material.NETHERITE;
		}

		if (path.startsWith("diamond_")) {
			return Material.DIAMOND;
		}

		if (path.startsWith("iron_") || path.startsWith("chainmail_") || path.equals("shears")) {
			return Material.IRON;
		}

		if (path.startsWith("wooden_") || path.startsWith("leather_") || path.startsWith("stone_") || path.startsWith("golden_")
			|| path.startsWith("copper_") || path.equals("shield") || path.equals("turtle_helmet")) {
			return Material.CHEAP;
		}

		return Material.IRON;
	}

	/** How worn the item is, 0 (new) to 1 (about to break). */
	public static double wear(int damage, int maxDamage) {
		return maxDamage <= 0 ? 0.0 : Math.clamp(damage / (double) maxDamage, 0.0, 1.0);
	}

	/**
	 * Emeralds for the repair: the price of a worn-out item of its material by how worn it is, times the player's
	 * discount or surcharge with this villager; never less than one.
	 */
	public static int price(double wear, int fullPrice, double multiplier) {
		return Math.max(1, (int) Math.ceil(wear * fullPrice * multiplier - 1.0E-9));
	}

	/** Ticks of work: the most for a worn-out item, by wear for the rest, never under {@link #MIN_TICKS}. */
	public static int ticks(double wear, int maxHours) {
		int most = Math.max(MIN_TICKS, maxHours * WORK_HOUR);
		return Math.clamp((int) Math.ceil(wear * most), MIN_TICKS, most);
	}

	/** Working hours left, rounded up, at least one. */
	public static int hoursLeft(int ticksLeft) {
		return Math.max(1, (int) Math.ceil(ticksLeft / (double) WORK_HOUR));
	}
}
