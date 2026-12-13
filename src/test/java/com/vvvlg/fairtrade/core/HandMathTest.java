package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HandMathTest {
	private static int ledger(boolean reading, long since) {
		return HandMath.ledgerFrame(HandMath.opened(reading ? 0.0 : 1.0, reading, since), reading, since);
	}

	@Test
	void theLedgerOpensFrameByFrameAndCloses() {
		assertEquals(0, ledger(true, 0));
		assertEquals(1, ledger(true, 50));
		assertEquals(2, ledger(true, 160));
		assertEquals(3, ledger(true, 300));
		assertEquals(4, ledger(true, 330));
		assertEquals(3, ledger(false, 20));
		assertEquals(1, ledger(false, 300));
		assertEquals(0, ledger(false, 400));
	}

	@Test
	void aPageGoesOverNowAndThen() {
		long turn = HandMath.OPENING + 2600 - 270;
		assertEquals(4, ledger(true, turn - 1));
		assertEquals(5, ledger(true, turn));
		assertEquals(6, ledger(true, turn + 100));
		assertEquals(7, ledger(true, turn + 269));
		assertEquals(4, ledger(true, turn + 270));
	}

	@Test
	void aLedgerClosedHalfwayClosesFromThere() {
		double half = HandMath.opened(0.0, true, HandMath.OPENING / 2);
		assertEquals(0.5, half, 1e-9);
		assertEquals(0.25, HandMath.opened(half, false, HandMath.OPENING / 4), 1e-9);
	}

	@Test
	void theTabletGoesThroughItsPapersAndBack() {
		assertEquals(2, HandMath.tabletPaper(true, 0));
		assertEquals(3, HandMath.tabletPaper(true, 1500));
		assertEquals(7, HandMath.tabletPaper(true, 7500));
		assertEquals(1, HandMath.tabletPaper(true, 9000));
		assertEquals(2, HandMath.tabletPaper(true, 10500));
		assertEquals(0.0, HandMath.smooth(-1.0));
		assertEquals(0.5, HandMath.smooth(0.5));
		assertEquals(1.0, HandMath.smooth(2.0));
		assertEquals(2, HandMath.tabletPaper(false, 9000));
		assertEquals(0, HandMath.tabletFlip(true, 100));
		assertEquals(1, HandMath.tabletFlip(true, 1500));
		assertEquals(0, HandMath.tabletFlip(true, 1800));
		assertEquals(3, HandMath.tabletFlip(false, 250));
		assertEquals(0, HandMath.tabletFlip(false, 5000));
	}
}
