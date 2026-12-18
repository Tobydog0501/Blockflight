package net.blockflight.payload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WarheadEffectsMathTest {
	/** A little voxel world: solid blocks in a set, everything else open. */
	private static final class World implements Thermobaric.Space {
		final Set<Long> solid = new HashSet<>();

		void set(int x, int y, int z) {
			solid.add(key(x, y, z));
		}

		void box(int x0, int y0, int z0, int x1, int y1, int z1) {
			for (int x = x0; x <= x1; x++)
				for (int y = y0; y <= y1; y++)
					for (int z = z0; z <= z1; z++)
						set(x, y, z);
		}

		void clear(int x, int y, int z) {
			solid.remove(key(x, y, z));
		}

		boolean solid(int x, int y, int z) {
			return solid.contains(key(x, y, z));
		}

		@Override
		public boolean open(int x, int y, int z) {
			return !solid(x, y, z);
		}

		/** Ray hits within r: marches in small steps. */
		int hits(double cx, double cy, double cz, double r) {
			int hits = 0;
			for (double[] d : Thermobaric.directions()) {
				for (double t = 0; t <= r; t += 0.05) {
					if (solid((int) Math.floor(cx + d[0] * t), (int) Math.floor(cy + d[1] * t), (int) Math.floor(cz + d[2] * t))) {
						hits++;
						break;
					}
				}
			}
			return hits;
		}

		private static long key(int x, int y, int z) {
			return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
		}
	}

	/** A floor from -20..20 at y = -1. */
	private static World ground() {
		World w = new World();
		w.box(-20, -1, -20, 20, -1, 20);
		return w;
	}

	/**
	 * A room with an inside of 5×3×5 (x 0..4, y 0..2, z 0..4), walls one block thick, and a 1×2 window in the
	 * x = 5 wall at z = 2, y = 1..2.
	 */
	private static World roomWithWindow() {
		World w = ground();
		w.box(-1, -1, -1, 5, 3, 5);
		for (int x = 0; x <= 4; x++)
			for (int y = 0; y <= 2; y++)
				for (int z = 0; z <= 4; z++)
					w.clear(x, y, z);
		w.clear(5, 1, 2);
		w.clear(5, 2, 2);
		return w;
	}

	@Test
	void openGroundIsNotEnclosed() {
		World w = ground();
		double r = Thermobaric.radius(6);
		double e = Thermobaric.enclosure(w.hits(0.5, 0.3, 0.5, r), Thermobaric.RAYS);
		assertTrue(e < 0.05, "open ground: " + e);
	}

	@Test
	void roomWithAWindowIsNearlyEnclosed() {
		World w = roomWithWindow();
		double r = Thermobaric.radius(6);
		double e = Thermobaric.enclosure(w.hits(2.5, 1.5, 2.5, r), Thermobaric.RAYS);
		assertTrue(e >= 0.75, "room with a window: " + e);
		// Next to one wall under the open sky: in between.
		World wall = ground();
		wall.box(1, 0, -20, 1, 6, 20);
		double half = Thermobaric.enclosure(wall.hits(0.5, 0.5, 0.5, r), Thermobaric.RAYS);
		assertTrue(half > 0.2 && half < 0.7, "beside a wall: " + half);
	}

	@Test
	void fillGoesAroundAPillarButNotThroughAWall() {
		World w = roomWithWindow();
		// A pillar between the blast and the far corner.
		w.box(2, 0, 3, 2, 2, 3);
		Thermobaric.Reach reach = Thermobaric.reach(w, 2, 1, 1, Thermobaric.radius(6));
		double behindPillar = reach.distance(2, 1, 4);
		assertTrue(Double.isFinite(behindPillar), "behind the pillar is reached");
		assertTrue(behindPillar > 3, "around the pillar is further than straight through: " + behindPillar);
		// Just outside the window is reached, but further than inside.
		double outside = reach.distance(6, 1, 2);
		assertTrue(Double.isFinite(outside) && outside > reach.distance(4, 1, 2));
		// Outside the wall opposite the window (x = -2) isn't, at least not through the wall: it's further round than
		// the radius allows.
		double through = reach.distance(-2, 1, 2);
		assertTrue(through > 7, "no shortcut through the wall: " + through);
		// Never inside a block.
		assertFalse(Double.isFinite(reach.distance(2, 1, 3)));
	}

	@Test
	void damageFadesWithDistanceAndGrowsWithEnclosure() {
		double r = Thermobaric.radius(6);
		assertEquals(9, r, 1e-9);
		assertEquals(9, Thermobaric.damage(6, 0, 0, r), 1e-9);
		assertEquals(6 * (1.5 + 3.5), Thermobaric.damage(6, 1, 0, r), 1e-9);
		assertEquals(0, Thermobaric.damage(6, 1, r, r), 1e-9);
		assertTrue(Thermobaric.damage(6, 0.9, 1, r) > 2.5 * Thermobaric.damage(6, 0, 1, r));
		assertEquals(40, Thermobaric.fireTicks(0));
		assertEquals(160, Thermobaric.fireTicks(1));
		assertEquals(16, Thermobaric.radius(500), 1e-9);
	}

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
