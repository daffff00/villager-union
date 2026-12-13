package com.vvvlg.fairtrade.core;

/**
 * The way a sheet goes when it is turned over on the tablet in the hand, seen from its edge. It lies flat from under the
 * clip to the curl, bends round it, goes back flat over itself, over the board's edge and down behind it. Lengths are in
 * the item model's pixels: along the board from where the sheet begins (negative: past the clip), and up from it.
 */
public final class PageCurl {
	/** How tightly the sheet bends. */
	private static final double RADIUS = 0.55;
	/** The board's edge by the clip. */
	private static final double EDGE = -1.0;
	/** The curl gets this near the beginning of the sheet. */
	private static final double LAST = 0.5;
	/** This much of the time the curl runs to the clip; in the rest the sheet slips away over the edge. */
	private static final double RUN = 0.75;

	private final double flat;
	private final double slip;

	/**
	 * @param progress  how far it has been turned, 0 to 1
	 * @param length    how long the sheet is
	 */
	public PageCurl(double progress, double length) {
		double t = Math.clamp(progress, 0.0, 1.0);
		this.flat = LAST + (length - LAST) * (1.0 - HandMath.smooth(t / RUN));
		double away = Math.max(0.0, (t - RUN) / (1.0 - RUN));
		// All the way to behind the board: the flat end, the bend, back to the edge, round it.
		this.slip = away * (LAST + Math.PI * RADIUS + LAST - EDGE + Math.PI * RADIUS);
	}

	/** Where the curl starts: the sheet is flat up to there. */
	public double flat() {
		return this.flat;
	}

	/**
	 * A point of the sheet, this far along it from under the clip: {along, up, turn}; turn is how far the sheet has bent
	 * there, 0 flat face up, pi flat face down.
	 */
	public double[] at(double along) {
		double way = along + this.slip;
		if (way <= this.flat) {
			return new double[] {way, 0.0, 0.0};
		}

		double bent = (way - this.flat) / RADIUS;
		if (bent < Math.PI) {
			return new double[] {this.flat + Math.sin(bent) * RADIUS, (1.0 - Math.cos(bent)) * RADIUS, bent};
		}

		double back = way - this.flat - Math.PI * RADIUS;
		double toEdge = this.flat - EDGE;
		if (back <= toEdge) {
			return new double[] {this.flat - back, 2.0 * RADIUS, Math.PI};
		}

		double round = (back - toEdge) / (2.0 * RADIUS);
		if (round < Math.PI / 2.0) {
			return new double[] {EDGE - Math.sin(round) * 2.0 * RADIUS, Math.cos(round) * 2.0 * RADIUS, Math.PI + round};
		}

		return new double[] {EDGE - 2.0 * RADIUS, -(back - toEdge - Math.PI * RADIUS), Math.PI * 1.5};
	}
}
