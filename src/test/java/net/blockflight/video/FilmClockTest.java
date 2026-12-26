package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FilmClockTest {
	/** Somewhere in the middle: System.nanoTime() can start anywhere, below zero too. */
	private static final long T0 = -5_000_000_000L;

	private static long at(double seconds) {
		return T0 + Math.round(seconds * 1e9);
	}

	@Test
	void countsTheFrames() {
		FilmClock clock = new FilmClock(30, T0);
		assertEquals(0, clock.slot(T0));
		for (int k = 1; k <= 600; k++) {
			assertEquals(k / 2, clock.slot(at((k + 0.01) / 60)));
			assertEquals((k + 0.01) / 60, clock.seconds(at((k + 0.01) / 60)), 1e-6);
		}
	}

	@Test
	void aShortFreezeCountsInFull() {
		FilmClock clock = new FilmClock(60, T0);
		clock.slot(at(1));
		assertEquals(2.9, clock.seconds(at(2.9)), 1e-6);
	}

	@Test
	void ofALongOneOnlyTwoSecondsCount() {
		FilmClock clock = new FilmClock(60, T0);
		clock.slot(at(1));
		assertEquals(180, clock.slot(at(101)), "100 seconds frozen, 1 s before it");
		assertEquals(3, clock.seconds(at(101)), 1e-6, "whoever asks in the same frame gets the same time");
		assertEquals(3.5, clock.seconds(at(101.5)), 1e-6, "and it goes on from there");
		assertEquals(5.5, clock.seconds(at(200)), 1e-6, "every time");
	}

	@Test
	void neverRunsBackwards() {
		FilmClock clock = new FilmClock(60, T0);
		java.util.Random random = new java.util.Random(7);
		double t = 0;
		long last = 0;
		for (int k = 0; k < 5000; k++) {
			t += random.nextInt(50) == 0 ? random.nextDouble() * 30 : random.nextDouble() / 30;
			long slot = clock.slot(at(t));
			assertTrue(slot >= last && slot <= last + 121, "from " + last + " to " + slot);
			last = slot;
		}
	}
}
