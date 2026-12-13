package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HandMathTest {
	private static double opened(double before, boolean reading, long since) {
		return HandMath.opened(before, reading, since, HandMath.OPENING);
	}

	private static int ledger(boolean reading, long since) {
		return HandMath.ledgerFrame(opened(reading ? 0.0 : 1.0, reading, since), reading, since);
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
		double half = opened(0.0, true, HandMath.OPENING / 2);
		assertEquals(0.5, half, 1e-9);
		assertEquals(0.25, opened(half, false, HandMath.OPENING / 4), 1e-9);
	}

	@Test
	void aMovementStartsAndStopsSoftly() {
		assertEquals(0.0, HandMath.smooth(-1.0));
		assertEquals(0.5, HandMath.smooth(0.5));
		assertEquals(1.0, HandMath.smooth(2.0));
	}

	@Test
	void aPaperTurnedOverGoesOnce() {
		assertEquals(0, HandMath.tabletFlip(-1));
		assertEquals(1, HandMath.tabletFlip(0));
		assertEquals(3, HandMath.tabletFlip(250));
		assertEquals(0, HandMath.tabletFlip(270));
		assertEquals(0, HandMath.tabletFlip(5000));
	}
}
