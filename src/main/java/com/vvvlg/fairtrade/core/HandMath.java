package com.vvvlg.fairtrade.core;

/**
 * Which frame of its hand animation an item shows, by time in milliseconds: the ledger opens, turns a page now and then
 * and closes; the tablet's papers flip up one after another. The numbers are the thresholds in items/ledger.json and
 * items/union_tablet.json.
 */
public final class HandMath {
	/** The ledger opens or closes in this time; the screen waits for it. */
	public static final long OPENING = 320L;
	private static final int OPENING_FRAMES = 3;
	/** The ledger lying open, after its opening frames. */
	public static final int LEDGER_OPEN = OPENING_FRAMES + 1;
	private static final long LEDGER_TURNS = 2600L;
	/** One paper, or one page, goes over in this time, in three frames. */
	private static final long FLIP = 270L;
	private static final int FLIP_FRAMES = 3;
	private static final long TABLET_FLIPS = 1500L;
	public static final int PAPERS = 7;
	/** The paper the tablet shows while nobody reads it: the chart. */
	public static final int FIRST_PAPER = 2;

	private HandMath() {
	}

	/** How far open the ledger is, 0 to 1: it was this far when the reading began or ended, that long ago. */
	public static double opened(double before, boolean reading, long since) {
		double way = Math.max(0L, since) / (double) OPENING;
		return Math.clamp(reading ? before + way : before - way, 0.0, 1.0);
	}

	/** 0 closed, 1 to 3 opening, 4 open, 5 to 7 a page going over. */
	public static int ledgerFrame(double opened, boolean reading, long since) {
		if (opened <= 0.0) {
			return 0;
		}

		if (opened < 1.0) {
			return 1 + Math.min(OPENING_FRAMES - 1, (int) (opened * OPENING_FRAMES));
		}

		long into = Math.floorMod(since - OPENING, LEDGER_TURNS) - (LEDGER_TURNS - FLIP);
		return reading && into >= 0 ? LEDGER_OPEN + 1 + (int) (into * FLIP_FRAMES / FLIP) : LEDGER_OPEN;
	}

	/** A movement that starts and stops softly: 0 to 1 for 0 to 1. */
	public static double smooth(double share) {
		double t = Math.clamp(share, 0.0, 1.0);
		return t * t * (3.0 - 2.0 * t);
	}

	/** The paper on the tablet, 1 to 7: the first when it is taken up, the next one every now and then while it is read. */
	public static int tabletPaper(boolean reading, long since) {
		return reading ? (int) ((FIRST_PAPER - 1 + Math.max(0L, since) / TABLET_FLIPS) % PAPERS) + 1 : FIRST_PAPER;
	}

	/** The paper going over: 0 for none, 1 to 3. One goes each time the paper changes; not read, since one was turned. */
	public static int tabletFlip(boolean reading, long since) {
		long into = !reading ? since : since < TABLET_FLIPS ? -1L : since % TABLET_FLIPS;
		return into >= 0 && into < FLIP ? 1 + (int) (into * FLIP_FRAMES / FLIP) : 0;
	}
}
