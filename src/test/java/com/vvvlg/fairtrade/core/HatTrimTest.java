package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HatTrimTest {
	private final boolean[] painted = new boolean[64 * 64];

	private void paint(int fromX, int fromY, int toX, int toY) {
		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				this.painted[y * 64 + x] = true;
			}
		}
	}

	private boolean gone(int x, int y) {
		return HatTrim.gone(this.painted, 1)[y * 64 + x];
	}

	@Test
	void aHoodOnTopGoesWithWhatHangsFromIt() {
		paint(8, 0, 16, 8);
		paint(0, 8, 32, 11);
		paint(2, 11, 4, 16);
		assertTrue(gone(12, 4));
		assertTrue(gone(12, 9));
		assertTrue(gone(3, 15));
	}

	@Test
	void aMaskAGlassesAndACollarStay() {
		paint(8, 9, 16, 12);
		paint(40, 15, 48, 16);
		paint(32, 16, 64, 18);
		assertFalse(gone(12, 10));
		assertFalse(gone(41, 15));
		assertFalse(gone(33, 17));
	}

	@Test
	void aBandUnderAHatOnTheHeadGoes() {
		paint(8, 0, 16, 8);
		paint(0, 8, 32, 12);
		paint(32, 11, 64, 13);
		assertTrue(gone(33, 12));
	}

	@Test
	void theBrimGoesAlways() {
		paint(30, 47, 64, 64);
		assertTrue(gone(40, 50));
	}
}
