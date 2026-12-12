package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.HolidayMath.Window;

import java.time.MonthDay;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class HolidayMathTest {
	private static final Window NEW_YEAR = new Window(MonthDay.of(12, 20), MonthDay.of(1, 7));
	private static final Window HALLOWEEN = new Window(MonthDay.of(10, 25), MonthDay.of(11, 1));

	@Test
	void aWindowOverTheNewYearHoldsBothEnds() {
		assertTrue(NEW_YEAR.contains(MonthDay.of(12, 20)));
		assertTrue(NEW_YEAR.contains(MonthDay.of(12, 31)));
		assertTrue(NEW_YEAR.contains(MonthDay.of(1, 1)));
		assertTrue(NEW_YEAR.contains(MonthDay.of(1, 7)));
		assertFalse(NEW_YEAR.contains(MonthDay.of(12, 19)));
		assertFalse(NEW_YEAR.contains(MonthDay.of(1, 8)));
		assertFalse(NEW_YEAR.contains(MonthDay.of(6, 15)));
	}

	@Test
	void aWindowInsideTheYear() {
		assertTrue(HALLOWEEN.contains(MonthDay.of(10, 25)));
		assertTrue(HALLOWEEN.contains(MonthDay.of(10, 31)));
		assertTrue(HALLOWEEN.contains(MonthDay.of(11, 1)));
		assertFalse(HALLOWEEN.contains(MonthDay.of(11, 2)));
		assertFalse(HALLOWEEN.contains(MonthDay.of(12, 24)));
		assertTrue(new Window(MonthDay.of(3, 1), MonthDay.of(3, 1)).contains(MonthDay.of(3, 1)));
	}

	@Test
	void theFirstHolidayThatHoldsTheDayIsOn() {
		List<Window> both = List.of(HALLOWEEN, NEW_YEAR);
		assertEquals(1, HolidayMath.active(both, MonthDay.of(12, 24), false));
		assertEquals(0, HolidayMath.active(both, MonthDay.of(10, 31), false));
		assertEquals(-1, HolidayMath.active(both, MonthDay.of(6, 15), false));
		assertEquals(0, HolidayMath.active(both, MonthDay.of(6, 15), true));
		assertEquals(-1, HolidayMath.active(List.of(), MonthDay.of(12, 24), true));
	}

	@Test
	void daysAndColorsAreRead() {
		assertEquals(MonthDay.of(12, 24), HolidayMath.parse("12-24"));
		assertEquals(MonthDay.of(1, 7), HolidayMath.parse("1-7"));
		assertEquals(MonthDay.of(2, 29), HolidayMath.parse("02-29"));
		assertNull(HolidayMath.parse("13-01"));
		assertNull(HolidayMath.parse("12-32"));
		assertNull(HolidayMath.parse("christmas"));
		assertNull(HolidayMath.parse(""));
		assertEquals("01-07", HolidayMath.format(MonthDay.of(1, 7)));
		assertEquals(0xB3312C, HolidayMath.color("#B3312C"));
		assertNull(HolidayMath.color("B3312C"));
		assertNull(HolidayMath.color("#-12345"));
		assertNull(HolidayMath.color("#GGGGGG"));
	}

	@Test
	void noonIsTheHourAfterSixThousandTicks() {
		assertFalse(HolidayMath.noonHour(5999));
		assertTrue(HolidayMath.noonHour(6000));
		assertTrue(HolidayMath.noonHour(6999));
		assertFalse(HolidayMath.noonHour(7000));
		assertTrue(HolidayMath.noonHour(24000L * 5 + 6500));
	}

	@Test
	void theDiscountIsKeptSensible() {
		assertEquals(0.9, HolidayMath.priceMultiplier(0.1), 1e-9);
		assertEquals(1.0, HolidayMath.priceMultiplier(-0.5), 1e-9);
		assertEquals(0.1, HolidayMath.priceMultiplier(2.0), 1e-9);
	}

	@Test
	void aHolidayOverTheNewYearIsOneSeason() {
		assertEquals(2026, NEW_YEAR.season(MonthDay.of(12, 24), 2026));
		assertEquals(2026, NEW_YEAR.season(MonthDay.of(1, 3), 2027));
		assertEquals(2027, NEW_YEAR.season(MonthDay.of(12, 20), 2027));
		assertEquals(2026, HALLOWEEN.season(MonthDay.of(10, 31), 2026));
	}

	@Test
	void aGiftIsTheStepsOrTheNearestBelow() {
		Map<TrustMath.Step, String> gifts = Map.of(TrustMath.Step.ACQUAINTANCE, "a", TrustMath.Step.ONE_OF_US, "c");
		assertNull(HolidayMath.gift(gifts, null));
		assertNull(HolidayMath.gift(gifts, TrustMath.Step.OUTCAST));
		assertNull(HolidayMath.gift(gifts, TrustMath.Step.STRANGER));
		assertEquals("a", HolidayMath.gift(gifts, TrustMath.Step.ACQUAINTANCE));
		assertEquals("a", HolidayMath.gift(gifts, TrustMath.Step.REGULAR));
		assertEquals("c", HolidayMath.gift(gifts, TrustMath.Step.KEEPER));
		// An outcast gets nothing, even from a file that gives strangers a gift.
		assertNull(HolidayMath.gift(Map.of(TrustMath.Step.STRANGER, "s"), TrustMath.Step.OUTCAST));
	}
}
