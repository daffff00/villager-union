package com.vvvlg.fairtrade.core;

/**
 * The way a sheet goes when it is turned over on the tablet in the hand, seen from its edge. It stays under the clip: from
 * there it lies flat to the curl, bends round it, goes back flat over itself and over the clip to the board's edge, round
 * that edge and flat along the board's back. Turned all the way it stays so, thrown back over the clip as a page is on a
 * clipboard (it used to slip out from under the clip and be gone behind the board). Sheets turned before lie inside
 * it, each a little tighter round the clip than the next, so the next goes over them and not into them. Lengths are in the item
 * model's pixels: along the board from where the sheet begins (negative: past the clip), and up from the sheet's face.
 */
public final class PageCurl {
	/** How tightly the sheet bends, and how much wider for each sheet turned before it, lying inside. */
	private static final double RADIUS = 0.4;
	private static final double NEST = 0.06;
	/** The board's edge by the clip. */
	private static final double EDGE = -1.0;
	/** The board's back, under the sheet's face, and a little off it. */
	private static final double BACK = -0.9;
	/** The curl gets this near the beginning of the sheet: the rest is under the clip, and it bends up past the clip. */
	private static final double LAST = 0.8;

	private final double flat;
	private final double radius;
	private final double back;

	/**
	 * @param progress  how far it has been turned, 0 to 1
	 * @param length    how long the sheet is
	 * @param before    how many sheets were turned over before it and lie under it
	 */
	public PageCurl(double progress, double length, int before) {
		this.flat = LAST + (length - LAST) * (1.0 - HandMath.smooth(Math.clamp(progress, 0.0, 1.0)));
		this.radius = RADIUS + NEST * Math.max(0, before);
		this.back = BACK - NEST * Math.max(0, before);
	}

	/** Its farthest over the page when turned all the way, from the beginning of the sheet. */
	public static double reach(int before) {
		return LAST + RADIUS + NEST * Math.max(0, before);
	}

	/** Where the curl starts: the sheet is flat up to there. */
	public double flat() {
		return this.flat;
	}

	/**
	 * A point of the sheet, this far along it from under the clip: {along, up, turn}; turn is how far the sheet has bent
	 * there, 0 flat face up, pi flat face down, 2 pi face up again under the board.
	 */
	public double[] at(double along) {
		if (along <= this.flat) {
			return new double[] {along, 0.0, 0.0};
		}

		double bent = (along - this.flat) / this.radius;
		if (bent < Math.PI) {
			return new double[] {this.flat + Math.sin(bent) * this.radius, (1.0 - Math.cos(bent)) * this.radius, bent};
		}

		double back = along - this.flat - Math.PI * this.radius;
		double toEdge = this.flat - EDGE;
		if (back <= toEdge) {
			return new double[] {this.flat - back, 2.0 * this.radius, Math.PI};
		}

		// Half round the board's edge, from over the clip to under the board.
		double rim = (2.0 * this.radius - this.back) / 2.0;
		double middle = (2.0 * this.radius + this.back) / 2.0;
		double round = (back - toEdge) / rim;
		if (round < Math.PI) {
			return new double[] {EDGE - Math.sin(round) * rim, middle + Math.cos(round) * rim, Math.PI + round};
		}

		return new double[] {EDGE + (back - toEdge - Math.PI * rim), this.back, 2.0 * Math.PI};
	}
}
