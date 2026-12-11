package net.blockflight.ai;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.blockflight.ai.Ballistics.Model;
import net.blockflight.ai.Ballistics.Shot;
import org.junit.jupiter.api.Test;

class BallisticsTest {
	/**
	 * Flies the shot in 3D the way vanilla moves the projectile and returns how close it gets to the target (which
	 * moves at a constant velocity), checking a few sub-steps per tick like vanilla's swept hit test.
	 */
	private static double closestApproach(Model m, Shot s, double tx, double ty, double tz, double vx, double vy, double vz) {
		double len = Math.sqrt(s.x() * s.x() + s.y() * s.y() + s.z() * s.z());
		double[] p = {0, 0, 0};
		double[] v = {s.x() / len * m.speed(), s.y() / len * m.speed(), s.z() / len * m.speed()};
		double best = Double.MAX_VALUE;
		for (int tick = 0; tick < Ballistics.MAX_TICKS; tick++) {
			double[] before = p.clone();
			if (m.moveFirst()) {
				for (int i = 0; i < 3; i++) p[i] += v[i];
			} else {
				v[1] -= m.gravity();
			}
			double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
			for (int i = 0; i < 3; i++) v[i] = (v[i] + v[i] / l * m.acceleration()) * m.drag();
			if (m.moveFirst()) {
				v[1] -= m.gravity();
			} else {
				for (int i = 0; i < 3; i++) p[i] += v[i];
			}
			// Fine enough that a fast bullet moves under 0.1 block between samples.
			int steps = (int) Math.max(10, Math.ceil(m.speed() * 10));
			for (int k = 0; k <= steps; k++) {
				double f = k / (double) steps;
				double t = tick + f;
				double dx = before[0] + (p[0] - before[0]) * f - (tx + vx * t);
				double dy = before[1] + (p[1] - before[1]) * f - (ty + vy * t);
				double dz = before[2] + (p[2] - before[2]) * f - (tz + vz * t);
				best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz));
			}
		}
		return best;
	}

	@Test
	void arrowsHitAStillTargetAtAnyDistanceAndHeight() {
		Model arrow = Model.arrow(1.6);
		for (double dist = 5; dist <= 30; dist += 5) {
			for (double height = -10; height <= 10; height += 5) {
				double tx = dist * 0.6;
				double tz = -dist * 0.8;
				Shot s = Ballistics.aim(arrow, 0, 0, 0, tx, height, tz, 0, 0, 0);
				assertNotNull(s, "reachable at " + dist + "/" + height);
				double miss = closestApproach(arrow, s, tx, height, tz, 0, 0, 0);
				assertTrue(miss < 0.15, "missed by " + miss + " at " + dist + "/" + height);
				assertTrue(s.y() / Math.hypot(s.x(), s.z()) > height / dist - 1e-9, "aims above the line to make up for the drop");
			}
		}
	}

	@Test
	void leadsAMovingTarget() {
		Model arrow = Model.arrow(1.6);
		double[][] cases = {{15, 5, 0, 0, 0, 1}, {20, 8, 5, -0.3, 0.2, -0.6}, {10, -3, -8, -0.8, 0, 0.4}};
		for (double[] c : cases) {
			Shot s = Ballistics.aim(arrow, 0, 0, 0, c[0], c[1], c[2], c[3], c[4], c[5]);
			assertNotNull(s);
			double miss = closestApproach(arrow, s, c[0], c[1], c[2], c[3], c[4], c[5]);
			assertTrue(miss < 0.3, "missed a moving target by " + miss + " in case " + java.util.Arrays.toString(c) + " t=" + s.ticks());
			double still = closestApproach(arrow, Ballistics.aim(arrow, 0, 0, 0, c[0], c[1], c[2], 0, 0, 0), c[0], c[1], c[2], c[3], c[4], c[5]);
			assertTrue(still > 1, "without lead it would have missed: " + still);
		}
	}

	@Test
	void gunBulletsHitAMovingTarget() {
		// A rifle (fast, no drop), a slow heavy round with drop and drag, TaCZ's defaults.
		Model[] guns = {Model.bullet(20, 0, 0.01), Model.bullet(4, 0.05, 0.05), Model.bullet(5 / 20.0 * 20, 0, 0.01)};
		double[][] cases = {{30, 8, 4, 0.6, 0.1, -0.4}, {45, -5, -10, -0.8, 0, 0.5}, {12, 3, 0, 0, 0, 1.2}};
		for (Model gun : guns) {
			for (double[] c : cases) {
				Shot s = Ballistics.aim(gun, 0, 0, 0, c[0], c[1], c[2], c[3], c[4], c[5]);
				assertNotNull(s, gun + " should reach case " + java.util.Arrays.toString(c));
				double miss = closestApproach(gun, s, c[0], c[1], c[2], c[3], c[4], c[5]);
				assertTrue(miss < 0.2, gun + " missed by " + miss + " in case " + java.util.Arrays.toString(c));
			}
		}
	}

	@Test
	void potionsAndFireballsAndWindCharges() {
		Model potion = Model.thrown(0.75, 0.05);
		Shot p = Ballistics.aim(potion, 0, 0, 0, 6, 1, 3, 0, 0, 0);
		assertNotNull(p);
		assertTrue(closestApproach(potion, p, 6, 1, 3, 0, 0, 0) < 0.15);

		Model fireball = Model.hurting(0.1, 0.95);
		Shot f = Ballistics.aim(fireball, 0, 0, 0, 30, 10, -20, 0.5, 0, 0.3);
		assertNotNull(f);
		assertTrue(closestApproach(fireball, f, 30, 10, -20, 0.5, 0, 0.3) < 0.3);

		Model wind = Model.straight(0.7);
		Shot w = Ballistics.aim(wind, 0, 0, 0, 10, -4, 3, 0, 0.2, 0);
		assertNotNull(w);
		assertTrue(closestApproach(wind, w, 10, -4, 3, 0, 0.2, 0) < 0.3);
	}

	@Test
	void outOfReachIsNull() {
		assertNull(Ballistics.aim(Model.thrown(0.75, 0.05), 0, 0, 0, 60, 0, 0, 0, 0, 0), "a potion can't be thrown 60 blocks");
		assertNull(Ballistics.aim(Model.arrow(1.6), 0, 0, 0, 10, 40, 0, 0, 0, 0), "an arrow can't climb 40 blocks over 10");
	}
}
