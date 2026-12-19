package com.vvvlg.fairtrade.holiday;

import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.village.Ranks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import org.jspecify.annotations.Nullable;

/**
 * The fair a town holds at its bell on the last day of the month of its calendar ({@link Fair}): the village's rank names
 * it ({@code perks.fair}), and the laws at its bell have to keep the calendar. {@link HolidayFair} opens it as it opens a
 * holiday's, which goes first on the same day.
 */
public final class TownFairs {
	private TownFairs() {
	}

	/** Whether any town may hold its fair today: a quick look before a bell is asked. */
	static boolean anyToday(ServerLevel level) {
		return ConfigManager.get().ranks.fair && ConfigManager.get().calendar.math().lastOfMonth(Days.today(level));
	}

	/** The fair the village of this bell may hold each month; null if its rank gives none. */
	public static @Nullable Fair of(ServerLevel level, BlockPos bell) {
		if (!ConfigManager.get().ranks.fair) {
			return null;
		}

		String id = Ranks.perks(level, bell).fair();
		return id.isEmpty() ? null : FairManager.INSTANCE.byId(id);
	}

	/** The bell's laws keep the calendar: without one no day is the month's last. */
	public static boolean keepsCalendar(ServerLevel level, BlockPos bell) {
		VillageLaws laws = ConfigManager.get().laws.enabled && ConfigManager.get().calendar.enabled ? Laws.villageLaws(level, bell) : null;
		return laws != null && laws.calendar();
	}

	/** The fair the village of this bell holds today; null if it holds none. */
	public static @Nullable Fair today(ServerLevel level, BlockPos bell) {
		return on(level, bell, Days.today(level));
	}

	/** The fair the village of this bell holds on that day of the calendar; null if it holds none. */
	public static @Nullable Fair on(ServerLevel level, BlockPos bell, long day) {
		return ConfigManager.get().calendar.math().lastOfMonth(day) && keepsCalendar(level, bell) ? of(level, bell) : null;
	}
}
