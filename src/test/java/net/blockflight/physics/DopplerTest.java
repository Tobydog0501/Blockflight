package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DopplerTest {
	@Test
	void higherComingLowerGoing() {
		assertEquals(1, Doppler.pitch(0), 1e-12);
		double coming = Doppler.pitch(-30);
		double going = Doppler.pitch(30);
		double semitones = 12 * Math.log(coming / going) / Math.log(2);
		assertEquals(3.0, semitones, 0.05, "a fly-by at 30 m/s drops about 3 semitones");
	}

	@Test
	void aFlyBy() {
		// Past the listener at 25 m/s, 3 blocks to the side.
		Doppler d = new Doppler();
		double first = 0;
		double last = 0;
		for (int t = -60; t <= 60; t++) {
			double pitch = d.tick(Math.hypot(t / 20.0 * 25, 3));
			if (t == -40) first = pitch;
			last = pitch;
		}
		assertEquals(Doppler.pitch(-25), first, 0.002, "coming");
		assertEquals(Doppler.pitch(25), last, 0.002, "going");
	}

	@Test
	void flyingAlongOrJumpingChangesNothing() {
		Doppler d = new Doppler();
		for (int i = 0; i < 50; i++) assertEquals(1, d.tick(0.07), 1e-12, "the pilot's ears are on the drone");
		assertEquals(1, d.tick(80), 1e-12, "a reset or another view isn't flying");
		assertEquals(1, d.tick(80), 1e-12);
		// A small jump settles again.
		d.tick(78);
		double pitch = 0;
		for (int i = 0; i < 20; i++) pitch = d.tick(78);
		assertTrue(Math.abs(pitch - 1) < 1e-5, "back to normal: " + pitch);
	}
}
