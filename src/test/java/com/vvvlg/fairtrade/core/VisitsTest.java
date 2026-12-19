package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VisitsTest {
	private static final long STAY = 100L;

	@Test
	void comingIsNewsOnceAVisit() {
		Visits visits = new Visits();
		assertTrue(visits.arrive(1L, 0L));
		assertFalse(visits.arrive(1L, 20L));
		// Out for a moment and back.
		visits.leave(60L, STAY, place -> false);
		assertFalse(visits.arrive(1L, 80L));
		// Another village on the way is another visit, and the first one goes on.
		assertTrue(visits.arrive(2L, 90L));
		assertFalse(visits.arrive(1L, 95L));
	}

	@Test
	void farAwayTheVisitIsOver() {
		Visits visits = new Visits();
		visits.arrive(1L, 0L);
		visits.arrive(2L, 0L);
		visits.leave(10L, STAY, place -> place == 1L);
		assertFalse(visits.visiting(1L));
		assertTrue(visits.visiting(2L));
		assertTrue(visits.arrive(1L, 20L));
	}

	@Test
	void outForLongItIsOverToo() {
		Visits visits = new Visits();
		visits.arrive(1L, 0L);
		// Staying in the village keeps the visit going, however long.
		for (long now = 50L; now <= 1000L; now += 50L) {
			visits.leave(now, STAY, place -> false);
			assertFalse(visits.arrive(1L, now));
		}

		visits.leave(1000L + STAY, STAY, place -> false);
		assertTrue(visits.visiting(1L));
		visits.leave(1001L + STAY, STAY, place -> false);
		assertFalse(visits.visiting(1L));
		assertTrue(visits.arrive(1L, 1300L));
	}

	@Test
	void whoComesBackWaitsAnew() {
		Visits visits = new Visits();
		assertEquals(0L, visits.waited(1L, 100L, 40L));
		assertEquals(40L, visits.waited(1L, 140L, 40L));
		// A look at another place in between is no going away.
		assertEquals(0L, visits.waited(2L, 160L, 40L));
		assertEquals(80L, visits.waited(1L, 180L, 40L));
		// Gone for half a minute.
		assertEquals(0L, visits.waited(1L, 780L, 40L));
		assertEquals(20L, visits.waited(1L, 800L, 40L));
		// The visit began: the next wait is another one.
		assertTrue(visits.arrive(1L, 820L));
		assertEquals(0L, visits.waited(1L, 830L, 40L));
	}
}
