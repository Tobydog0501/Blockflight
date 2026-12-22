package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LightBeamTest {
	private static final double NOTHING = Double.POSITIVE_INFINITY;

	@Test
	void theSpotSitsOnTheSurface() {
		for (double hit = 0.5; hit <= LightBeam.RANGE; hit += 0.5) {
			LightBeam.Light spot = LightBeam.light(0, hit, 15);
			assertNotNull(spot);
			assertEquals(hit - 0.5, spot.distance(), 1e-9);
			assertTrue(spot.level() >= 13 && spot.level() <= 15);
		}
		// Smaller up close, so it lights up less behind the drone; full from 4 blocks on.
		assertEquals(13, LightBeam.light(0, 1, 15).level());
		assertEquals(15, LightBeam.light(0, 4, 15).level());
		assertEquals(0, LightBeam.light(0, 0.1, 15).distance(), 1e-9, "never behind the drone");
	}

	@Test
	void theTrailLeadsUpToIt() {
		assertNull(LightBeam.light(1, 6, 15), "a wall 6 blocks away: just the spot");
		assertNotNull(LightBeam.light(1, 12, 15));
		assertNull(LightBeam.light(2, 12, 15));
		double last = 0;
		int lastLevel = 0;
		for (int i : new int[] {1, 2, 0}) {
			LightBeam.Light light = LightBeam.light(i, NOTHING, 15);
			assertNotNull(light);
			assertTrue(light.distance() > last && light.distance() <= LightBeam.RANGE, "further out");
			assertTrue(light.level() > lastLevel, "and brighter");
			// Hardly anything reaches back to the drone (light loses one level per block).
			assertTrue(light.level() - light.distance() <= 2, "light " + i);
			last = light.distance();
			lastLevel = light.level();
		}
	}

	@Test
	void theServerSetsTheBrightness() {
		for (int i = 0; i < LightBeam.LIGHTS; i++) {
			assertNull(LightBeam.light(i, NOTHING, 0), "0 = off");
			int before = 0;
			for (int b = 1; b <= 15; b++) {
				int level = LightBeam.light(i, NOTHING, b).level();
				assertTrue(level >= Math.max(1, before) && level <= b, "light " + i + " brightness " + b + ": " + level);
				before = level;
			}
		}
		assertNull(LightBeam.light(LightBeam.LIGHTS, NOTHING, 15));
	}
}
