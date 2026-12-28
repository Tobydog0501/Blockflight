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

	/** As in Betaflight 2025.12's rc.c, which looks for the place on the curve that belongs to a stick position. */
	private static double betaflight(double x, double mid, double hover, double expo) {
		double cp1y = hover * 0.5 * (1 + expo);
		double cp2y = 1 + (hover - 1) * 0.5 * (1 + expo);
		return x <= mid ? bezier(x, 0, mid * 0.5, mid, 0, cp1y, hover) : bezier(x, mid, (1 + mid) * 0.5, 1, hover, cp2y, 1);
	}

	private static double bezier(double x, double x0, double x1, double x2, double y0, double y1, double y2) {
		double lo = 0;
		double hi = 1;
		for (int i = 0; i < 60; i++) {
			double t = (lo + hi) / 2;
			if ((1 - t) * (1 - t) * x0 + 2 * (1 - t) * t * x1 + t * t * x2 < x) lo = t;
			else hi = t;
		}
		return (1 - lo) * (1 - lo) * y0 + 2 * (1 - lo) * lo * y1 + lo * lo * y2;
	}

	@Test
	void hoverCurveIsBetaflights() {
		for (double mid : new double[] {0.05, 0.4, 0.5, 0.95}) {
			for (double hover : new double[] {0, 0.2, 0.5, 1}) {
				for (double expo : new double[] {0, 0.3, 1}) {
					double before = -1;
					for (double x = 0; x <= 1.0001; x += 0.02) {
						double y = ThrottleCurve.hoverCurve(x, mid, hover, expo);
						assertEquals(betaflight(Math.min(1, x), mid, hover, expo), y, 1e-6);
						assertEquals(true, y >= before - 1e-9, "more stick is never less throttle");
						before = y;
					}
					assertEquals(hover, ThrottleCurve.hoverCurve(mid, mid, hover, expo), 1e-9);
				}
			}
		}
	}

	@Test
	void onlyWithAHoverPoint() {
		DroneProfile p = new DroneProfile();
		p.throttleExpo = 0.5;
		assertEquals(ThrottleCurve.curve(0.3, 0.5, 0.5), ThrottleCurve.shaped(0.3, p), 0);
		p.throttleHover = 0.3;
		assertEquals(0.3, ThrottleCurve.shaped(0.5, p), 1e-9);
		assertEquals(0.3, p.copy().throttleHover, 0);
		p.throttleHover = Double.NaN;
		assertEquals(-1, p.sanitize().throttleHover, 0);
	}
}
