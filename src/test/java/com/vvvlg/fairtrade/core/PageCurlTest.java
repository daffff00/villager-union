package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PageCurlTest {
	private static final double LENGTH = 11.0;

	@Test
	void aSheetNotTurnedLiesFlat() {
		PageCurl curl = new PageCurl(0.0, LENGTH);
		assertEquals(LENGTH, curl.flat(), 1e-9);
		assertEquals(5.0, curl.at(5.0)[0], 1e-9);
		assertEquals(0.0, curl.at(LENGTH)[1], 1e-9);
	}

	@Test
	void itsEndComesOverToTheClip() {
		double[] end = new PageCurl(0.4, LENGTH).at(LENGTH);
		assertTrue(end[0] < LENGTH - 2.0, "the end is still at " + end[0]);
		assertEquals(1.1, end[1], 1e-9);
		assertEquals(Math.PI, end[2], 1e-9);
	}

	/** Turned over, it stays under the clip, thrown back over it and round the edge onto the board's back. */
	@Test
	void turnedOverItHangsBehindTheBoard() {
		PageCurl curl = new PageCurl(1.0, LENGTH);
		assertEquals(0.0, curl.at(0.4)[1], 1e-9);
		double[] end = curl.at(LENGTH);
		assertEquals(-0.9, end[1], 1e-9);
		assertEquals(2.0 * Math.PI, end[2], 1e-9);
		assertTrue(end[0] > -1.0 && end[0] < LENGTH, "the end is at " + end[0]);
		for (double along = 0.0; along <= LENGTH; along += 0.05) {
			double[] at = curl.at(along);
			// Nothing of it over the page past the clip.
			assertTrue(at[1] <= 1e-9 || at[0] <= 1.05 + 1e-9, along + " lies over the page: " + at[0] + ", " + at[1]);
		}
	}

	/** Nowhere torn: neighbouring points stay as near as they are on the sheet. */
	@Test
	void itStaysWhole() {
		for (double progress = 0.0; progress <= 1.0; progress += 0.05) {
			PageCurl curl = new PageCurl(progress, LENGTH);
			for (double along = 0.0; along < LENGTH; along += 0.05) {
				double[] a = curl.at(along);
				double[] b = curl.at(along + 0.05);
				assertTrue(Math.hypot(a[0] - b[0], a[1] - b[1]) <= 0.0501, "torn at " + along + " of " + progress);
			}
		}
	}
}
