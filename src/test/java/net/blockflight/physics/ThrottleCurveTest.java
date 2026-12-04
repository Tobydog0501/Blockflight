package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ThrottleCurveTest {
	@Test
	void endpointsAndMid() {
		for (double expo : new double[] {0, 0.3, 1.0}) {
			assertEquals(0, ThrottleCurve.curve(0, 0.5, expo), 1e-9);
			assertEquals(1, ThrottleCurve.curve(1, 0.5, expo), 1e-9);
			assertEquals(0.5, ThrottleCurve.curve(0.5, 0.5, expo), 1e-9);
		}
	}

	@Test
	void expoFlattensAroundMid() {
		assertEquals(true, Math.abs(ThrottleCurve.curve(0.6, 0.5, 0.8) - 0.5) < Math.abs(ThrottleCurve.curve(0.6, 0.5, 0) - 0.5));
	}

	@Test
	void idleAndLimit() {
		DroneProfile p = new DroneProfile();
		p.idleThrottle = 0.05;
		p.throttleLimit = 0.8;
		assertEquals(0.05, ThrottleCurve.motorCommand(0, p), 1e-9);
		assertEquals(0.05 + 0.95 * 0.8, ThrottleCurve.motorCommand(1, p), 1e-9);
	}
}
