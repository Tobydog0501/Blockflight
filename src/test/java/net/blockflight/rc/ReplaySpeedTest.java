package net.blockflight.rc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReplaySpeedTest {
	@Test
	void endsAndCenter() {
		assertEquals(0, ReplaySpeed.step(0));
		assertEquals(0.1, ReplaySpeed.speed(ReplaySpeed.step(0)), 1e-9);
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(0.5));
		assertEquals(1.0, ReplaySpeed.speed(ReplaySpeed.step(0.5)), 1e-9);
		assertEquals(ReplaySpeed.MAX_STEP, ReplaySpeed.step(1));
		assertEquals(7.75, ReplaySpeed.speed(ReplaySpeed.step(1)), 1e-9);
	}

	@Test
	void centerZoneIsOneX() {
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(0.5 - ReplaySpeed.CENTER_ZONE));
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(0.5 + ReplaySpeed.CENTER_ZONE));
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(0.49));
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(0.52));
	}

	@Test
	void lowerHalfSlowsDownUpperHalfSpeedsUp() {
		assertTrue(ReplaySpeed.speed(ReplaySpeed.step(0.25)) < 1);
		assertEquals(0.5, ReplaySpeed.speed(ReplaySpeed.step(0.25)), 0.11);
		assertTrue(ReplaySpeed.speed(ReplaySpeed.step(0.75)) > 1);
	}

	@Test
	void monotonicOverTheWholeTravel() {
		int prev = ReplaySpeed.step(0);
		for (int i = 1; i <= 1000; i++) {
			int s = ReplaySpeed.step(i / 1000.0);
			assertTrue(s >= prev, "step went down at " + i / 1000.0);
			assertTrue(s >= 0 && s <= ReplaySpeed.MAX_STEP);
			prev = s;
		}
	}

	@Test
	void reachesEveryStep() {
		boolean[] seen = new boolean[ReplaySpeed.MAX_STEP + 1];
		for (int i = 0; i <= 1000; i++) {
			seen[ReplaySpeed.step(i / 1000.0)] = true;
		}
		for (int s = 0; s <= ReplaySpeed.MAX_STEP; s++) {
			assertTrue(seen[s], "step " + s + " unreachable");
		}
	}

	@Test
	void speedMatchesReplayModSlider() {
		// GuiReplayOverlay.getSpeedSliderValue: v = step + 1; v <= 9 ? v / 10 : 1 + 0.25 * (v - 10)
		assertEquals(0.1, ReplaySpeed.speed(0), 1e-9);
		assertEquals(0.9, ReplaySpeed.speed(8), 1e-9);
		assertEquals(1.0, ReplaySpeed.speed(9), 1e-9);
		assertEquals(1.25, ReplaySpeed.speed(10), 1e-9);
		assertEquals(7.75, ReplaySpeed.speed(36), 1e-9);
		assertEquals("1x", ReplaySpeed.label(9));
		assertEquals("0.5x", ReplaySpeed.label(4));
		assertEquals("7.75x", ReplaySpeed.label(36));
	}

	@Test
	void garbageInputIsOneX() {
		assertEquals(ReplaySpeed.NORMAL_STEP, ReplaySpeed.step(Double.NaN));
		assertEquals(0, ReplaySpeed.step(-5));
		assertEquals(ReplaySpeed.MAX_STEP, ReplaySpeed.step(5));
	}
}
