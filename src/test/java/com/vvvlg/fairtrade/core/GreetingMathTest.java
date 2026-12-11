package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.vvvlg.fairtrade.core.GreetingMath.Gesture;
import com.vvvlg.fairtrade.core.GreetingMath.Look;
import com.vvvlg.fairtrade.core.TrustMath.Step;

import org.junit.jupiter.api.Test;

class GreetingMathTest {
	private static Gesture choose(Step step, boolean friend) {
		return GreetingMath.choose(step, friend, Step.ONE_OF_US, Step.REGULAR);
	}

	@Test
	void theVillageStepPicksTheGesture() {
		assertEquals(Gesture.COLD, choose(Step.OUTCAST, false));
		assertEquals(Gesture.NONE, choose(Step.STRANGER, false));
		assertEquals(Gesture.NONE, choose(Step.ACQUAINTANCE, false));
		assertEquals(Gesture.NOD, choose(Step.REGULAR, false));
		assertEquals(Gesture.BOW, choose(Step.ONE_OF_US, false));
		assertEquals(Gesture.BOW, choose(Step.KEEPER, false));
	}

	@Test
	void onAHolidayEveryoneButAnOutcastIsGreeted() {
		assertEquals(Gesture.COLD, GreetingMath.chooseOnHoliday(Step.OUTCAST, true, Step.ONE_OF_US, Step.REGULAR));
		assertEquals(Gesture.NOD, GreetingMath.chooseOnHoliday(Step.STRANGER, false, Step.ONE_OF_US, Step.REGULAR));
		assertEquals(Gesture.NOD, GreetingMath.chooseOnHoliday(null, false, Step.ONE_OF_US, Step.REGULAR));
		assertEquals(Gesture.NOD, GreetingMath.chooseOnHoliday(Step.ACQUAINTANCE, false, Step.ONE_OF_US, Step.REGULAR));
		assertEquals(Gesture.BOW, GreetingMath.chooseOnHoliday(Step.ONE_OF_US, false, Step.ONE_OF_US, Step.REGULAR));
	}

	@Test
	void aFriendNodsWhateverTheVillageThinks() {
		assertEquals(Gesture.NOD, choose(Step.STRANGER, true));
		assertEquals(Gesture.NOD, choose(null, true));
		assertEquals(Gesture.BOW, choose(Step.KEEPER, true));
		// An outcast is an outcast, friend or not.
		assertEquals(Gesture.COLD, choose(Step.OUTCAST, true));
	}

	@Test
	void withoutTrustOnlyFriendsAreGreeted() {
		assertEquals(Gesture.NONE, choose(null, false));
	}

	@Test
	void theStepsComeFromTheSettings() {
		assertEquals(Gesture.BOW, GreetingMath.choose(Step.REGULAR, false, Step.REGULAR, Step.ACQUAINTANCE));
		assertEquals(Gesture.NOD, GreetingMath.choose(Step.ACQUAINTANCE, false, Step.REGULAR, Step.ACQUAINTANCE));
		// A stranger is never greeted by the step alone, even with the step set that low.
		assertEquals(Gesture.NONE, GreetingMath.choose(Step.STRANGER, false, Step.STRANGER, Step.STRANGER));
	}

	@Test
	void theHeadMovesThroughTheGesture() {
		assertEquals(Look.EYES, GreetingMath.look(Gesture.BOW, 0));
		assertEquals(Look.DOWN, GreetingMath.look(Gesture.BOW, 10));
		assertEquals(Look.EYES, GreetingMath.look(Gesture.BOW, 25));
		assertEquals(Look.DOWN, GreetingMath.look(Gesture.NOD, 7));
		assertEquals(Look.EYES, GreetingMath.look(Gesture.NOD, 12));
		assertEquals(Look.EYES, GreetingMath.look(Gesture.COLD, 5));
		assertEquals(Look.AWAY, GreetingMath.look(Gesture.COLD, 30));
	}
}
