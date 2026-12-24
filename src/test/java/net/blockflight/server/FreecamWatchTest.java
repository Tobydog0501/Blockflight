package net.blockflight.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.blockflight.server.FreecamWatch.State;
import org.junit.jupiter.api.Test;

class FreecamWatchTest {
	private long next = 1000;
	private final FreecamWatch watch = new FreecamWatch(() -> ++next);

	/** Lets this many ticks pass. How many questions that were. */
	private int pass(int ticks) {
		int asked = 0;
		for (int i = 0; i < ticks; i++) {
			if (watch.tick()) asked++;
		}
		return asked;
	}

	@Test
	void asksAtOnceAndThenEveryTenSeconds() {
		assertTrue(watch.tick());
		long first = watch.question();
		assertEquals(0, pass(FreecamWatch.ASK_TICKS - 1));
		assertEquals(first, watch.question());
		assertTrue(watch.tick());
		assertNotEquals(first, watch.question(), "a new number each time");
		assertEquals(3, pass(3 * FreecamWatch.ASK_TICKS));
	}

	@Test
	void theAnswerDecides() {
		pass(1);
		assertEquals(State.WAITING, watch.state());
		assertFalse(watch.state().fails(), "not before it could answer");
		assertTrue(watch.answer(watch.question(), true));
		assertEquals(State.OFF, watch.state());
		// It was switched on: the game answers the same question again.
		assertTrue(watch.answer(watch.question(), false));
		assertEquals(State.ON, watch.state());
		assertTrue(watch.state().fails());
		assertTrue(watch.answer(watch.question(), true));
		assertFalse(watch.state().fails());
	}

	@Test
	void onlyTheRightNumberCounts() {
		assertFalse(watch.answer(0, true), "nothing was asked yet");
		pass(1);
		long first = watch.question();
		assertFalse(watch.answer(first + 1, true));
		assertEquals(State.WAITING, watch.state());
		pass(FreecamWatch.ASK_TICKS);
		assertFalse(watch.answer(first, true), "the number of the question before");
		assertTrue(watch.answer(watch.question(), true));
	}

	@Test
	void silenceFailsAfterHalfAMinute() {
		pass(FreecamWatch.SILENT_TICKS - 1);
		assertEquals(State.WAITING, watch.state());
		watch.answer(-1, true); // made up
		pass(1);
		assertEquals(State.SILENT, watch.state());
		assertTrue(watch.state().fails());
		assertTrue(watch.answer(watch.question(), true), "it can still come round");
		assertEquals(State.OFF, watch.state());
		pass(FreecamWatch.SILENT_TICKS - 1);
		assertEquals(State.OFF, watch.state(), "the last answer holds while the next ones may still come");
		pass(1);
		assertEquals(State.SILENT, watch.state());
	}

	@Test
	void restartForgetsAndAsksAgain() {
		pass(1);
		long old = watch.question();
		watch.answer(old, false);
		watch.restart();
		assertEquals(State.WAITING, watch.state());
		assertFalse(watch.answer(old, false), "an answer that was still under way");
		assertTrue(watch.tick());
		assertNotEquals(old, watch.question());
		pass(FreecamWatch.SILENT_TICKS - 2);
		assertEquals(State.WAITING, watch.state(), "the time to answer starts again too");
	}
}
