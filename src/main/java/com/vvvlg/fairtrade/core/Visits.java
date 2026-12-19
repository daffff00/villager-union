package com.vvvlg.fairtrade.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongPredicate;

/**
 * The places (villages) one player is visiting, without the game: coming to one is news once a visit. The visit goes on
 * while the player walks in and out, and is over once they went far away or stayed out for long.
 */
public final class Visits {
	/** When the player was last in each place they are visiting. */
	private final Map<Long, Long> seen = new HashMap<>();
	/** The places the player is in whose news isn't ready yet. */
	private final Map<Long, Wait> waits = new HashMap<>();

	private record Wait(long since, long last) {
	}

	/** The player is in the place now; true if a visit begins with it. */
	public boolean arrive(long place, long now) {
		this.waits.remove(place);
		return this.seen.put(place, now) == null;
	}

	/**
	 * The player is in the place now, but there is nothing to tell of it yet: how long they have been waiting for it.
	 * Who went away and came back waits anew.
	 *
	 * @param gap  how long between two looks at the player it is still the same wait
	 */
	public long waited(long place, long now, long gap) {
		this.waits.values().removeIf(wait -> now - wait.last() > gap);
		Wait wait = this.waits.get(place);
		long since = wait != null ? wait.since() : now;
		this.waits.put(place, new Wait(since, now));
		return now - since;
	}

	/**
	 * Ends the visits that are over.
	 *
	 * @param away  whether the player is so far from the place that the visit is over at once
	 * @param stay  how long they may be out of it before it is
	 */
	public void leave(long now, long stay, LongPredicate away) {
		this.seen.entrySet().removeIf(visit -> now - visit.getValue() > stay || away.test(visit.getKey()));
	}

	public boolean visiting(long place) {
		return this.seen.containsKey(place);
	}
}
