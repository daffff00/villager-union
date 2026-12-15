package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.client.version.Gfx;

/** On 1.21.1 the ledger is not held in 3D: its screen is the flat book, as before, and no page is seen going over. */
final class LedgerBookLift {
	static final long FADE = 120L;
	static final long TURN = 260L;

	private LedgerBookLift() {
	}

	static boolean raised() {
		return false;
	}

	static void dim(Gfx graphics, int width, int height, float shown) {
	}

	static void paper(Gfx graphics, float shown) {
	}

	static void leaf(Gfx graphics, long since, boolean back) {
	}
}
