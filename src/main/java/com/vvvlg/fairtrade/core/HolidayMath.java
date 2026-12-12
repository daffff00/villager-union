package com.vvvlg.fairtrade.core;

import java.time.MonthDay;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * When a holiday is on: a window of calendar days, by the real date, that may run over the new year (December 20 to
 * January 7). Both ends count.
 */
public final class HolidayMath {
	/** Ticks of a day at noon (the day starts at 6:00). */
	public static final long NOON = 6000L;
	/** The noon hour lasts this long: the bell sounds once in it. */
	public static final long NOON_HOUR = 1000L;
	private static final long DAY = 24000L;

	private HolidayMath() {
	}

	/** A holiday's days: from and to, both included; to before from runs over the new year. */
	public record Window(MonthDay from, MonthDay to) {
		public boolean contains(MonthDay day) {
			if (this.from.isAfter(this.to)) {
				return !day.isBefore(this.from) || !day.isAfter(this.to);
			}

			return !day.isBefore(this.from) && !day.isAfter(this.to);
		}

		/**
		 * The year this time of the holiday began in: the same for all its days, so a gift once a holiday is once a year.
		 * January 3 of a December 20 to January 7 holiday began the year before.
		 */
		public int season(MonthDay day, int year) {
			return this.from.isAfter(this.to) && !day.isAfter(this.to) ? year - 1 : year;
		}
	}

	/**
	 * Which of the windows is on, as an index: the first that holds the day, or with {@code always} the first one at all.
	 * -1 for none.
	 */
	public static int active(List<Window> windows, MonthDay today, boolean always) {
		if (always) {
			return windows.isEmpty() ? -1 : 0;
		}

		for (int i = 0; i < windows.size(); i++) {
			if (windows.get(i).contains(today)) {
				return i;
			}
		}

		return -1;
	}

	/** A day as "12-24"; null if it is not one. */
	public static @Nullable MonthDay parse(String text) {
		String[] parts = text.trim().split("-");
		if (parts.length != 2) {
			return null;
		}

		try {
			return MonthDay.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** A color as "#B3312C"; null if it is not one. */
	public static @Nullable Integer color(String text) {
		String hex = text.trim();
		if (hex.length() != 7 || hex.charAt(0) != '#') {
			return null;
		}

		int color = 0;
		for (int i = 1; i < hex.length(); i++) {
			int digit = Character.digit(hex.charAt(i), 16);
			if (digit < 0) {
				return null;
			}

			color = color * 16 + digit;
		}

		return color;
	}

	/** A day as "12-24". */
	public static String format(MonthDay day) {
		return String.format("%02d-%02d", day.getMonthValue(), day.getDayOfMonth());
	}

	/** The world clock is in the noon hour. */
	public static boolean noonHour(long clockTime) {
		long time = Math.floorMod(clockTime, DAY);
		return time >= NOON && time < NOON + NOON_HOUR;
	}

	/** What the holiday's discount leaves of a price: 0.1 off is 0.9. */
	public static double priceMultiplier(double discount) {
		return 1.0 - Math.clamp(discount, 0.0, 0.9);
	}

	/**
	 * Which of a holiday's gifts a player of this step gets: the one for the step, or else for the nearest step below it
	 * that has one. Never an outcast; null if no step up to this one has a gift.
	 */
	public static <T> @Nullable T gift(Map<TrustMath.Step, T> gifts, TrustMath.@Nullable Step step) {
		if (step == null) {
			return null;
		}

		for (int i = step.ordinal(); i > TrustMath.Step.OUTCAST.ordinal(); i--) {
			T gift = gifts.get(TrustMath.Step.values()[i]);
			if (gift != null) {
				return gift;
			}
		}

		return null;
	}
}
