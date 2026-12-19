package net.blockflight.payload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The AP jet and the drop predictor (the thermobaric wave is in {@link ThermobaricTest}). */
class WarheadEffectsMathTest {
	@Test
	void apJetDepth() {
		// 3 TNT: through 3 stone blocks, not 4.
		ApJet jet = new ApJet(6);
		assertTrue(jet.pierce(6));
		assertTrue(jet.pierce(6));
		assertTrue(jet.pierce(6));
		assertFalse(jet.pierce(6));
		assertEquals(0, jet.left(), 1e-9);
		// Obsidian stops even a big one.
		ApJet big = new ApJet(16);
		assertFalse(big.pierce(1200));
		assertFalse(big.pierce(0.5), "a stopped jet stays stopped");
		// Dirt is cheap.
		ApJet dirt = new ApJet(2);
		int n = 0;
		while (dirt.pierce(0.5)) n++;
		assertEquals(3, n);
		assertEquals(ApJet.MAX_DEPTH, ApJet.depth(500), 1e-9);
	}

	@Test
	void dropPredictorMatchesAStepByStepThrow() {
		// Flat ground at y = 0, dropped from 20 blocks at 10 m/s forward.
		DropPredictor.Ground flat = (x0, y0, z0, x1, y1, z1) -> {
			if (y1 > 0) return null;
			double t = y0 / (y0 - y1);
			return new double[] {x0 + (x1 - x0) * t, 0, z0 + (z1 - z0) * t};
		};
		double[] hit = DropPredictor.predict(0, 20, 0, 0.5, 0, 0, flat);
		assertNotNull(hit);
		// The same motion, stepped here.
		double x = 0, y = 20, vx = 0.5, vy = 0;
		int ticks = 0;
		while (y > 0) {
			vy -= 0.03;
			vx *= 0.99;
			vy *= 0.99;
			x += vx;
			y += vy;
			ticks++;
		}
		assertEquals(ticks, (int) hit[3]);
		assertTrue(Math.abs(hit[0] - x) < 0.6, hit[0] + " vs " + x);
		assertEquals(0, hit[1], 1e-9);
		// Over the void: no landing.
		assertNull(DropPredictor.predict(0, 20, 0, 0, 0, 0, (a, b, c, d, e, f) -> null));
	}
}
