package com.vvvlg.fairtrade.core;

import org.jspecify.annotations.Nullable;

/**
 * How a villager meets a player who comes near: by what the village thinks of the player and what this villager
 * thinks of them. No words, only a gesture (see {@code Greetings}).
 */
public final class GreetingMath {
	private GreetingMath() {
	}

	public enum Gesture {
		/** Nothing: a stranger or an acquaintance is met as in vanilla. */
		NONE,
		/** A short nod: a regular of the village, or this villager's friend. */
		NOD,
		/** A bow: one of the village's own, or the keeper of its bell. */
		BOW,
		/** A head shake, and the villager turns away: an outcast. */
		COLD;

		/** How long the gesture takes, in ticks. */
		public int ticks() {
			return switch (this) {
				case NONE -> 0;
				case NOD -> 16;
				case BOW -> 30;
				case COLD -> 40;
			};
		}
	}

	/** Where the villager's head is during a gesture: at the player's eyes, bent down, or turned away. */
	public enum Look {
		EYES,
		DOWN,
		AWAY
	}

	/**
	 * @param step    the player's step with the village, or null if trust is off or there is no village
	 * @param friend  whether this villager is the player's friend
	 */
	public static Gesture choose(TrustMath.@Nullable Step step, boolean friend, TrustMath.Step bowFrom, TrustMath.Step nodFrom) {
		if (step == TrustMath.Step.OUTCAST) {
			return Gesture.COLD;
		}

		if (step != null && step != TrustMath.Step.STRANGER && step.ordinal() >= bowFrom.ordinal()) {
			return Gesture.BOW;
		}

		if (friend || step != null && step != TrustMath.Step.STRANGER && step.ordinal() >= nodFrom.ordinal()) {
			return Gesture.NOD;
		}

		return Gesture.NONE;
	}

	/**
	 * On a holiday a villager greets everybody but an outcast: a bow from the bow step on, as on any day, and a nod for
	 * everyone else, a stranger too.
	 */
	public static Gesture chooseOnHoliday(TrustMath.@Nullable Step step, boolean friend, TrustMath.Step bowFrom, TrustMath.Step nodFrom) {
		Gesture usual = choose(step, friend, bowFrom, nodFrom);
		return usual == Gesture.NONE ? Gesture.NOD : usual;
	}

	/** Where the head is this many ticks into the gesture. */
	public static Look look(Gesture gesture, int tick) {
		return switch (gesture) {
			// Looks up, dips the head once, looks up again.
			case NOD -> tick >= 5 && tick < 10 ? Look.DOWN : Look.EYES;
			// Looks up, bends the head low and holds it, then looks up.
			case BOW -> tick >= 6 && tick < 20 ? Look.DOWN : Look.EYES;
			// Shakes its head while looking, then turns away.
			case COLD -> tick < 15 ? Look.EYES : Look.AWAY;
			case NONE -> Look.EYES;
		};
	}
}
