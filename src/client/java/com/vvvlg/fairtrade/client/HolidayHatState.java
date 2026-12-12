package com.vvvlg.fairtrade.client;

/** A villager's render state (26.x) knows whether the holiday's hat is drawn on its head (see {@link HolidayHats}). */
public interface HolidayHatState {
	boolean fairtrade$holidayHat();

	void fairtrade$setHolidayHat(boolean worn);
}
