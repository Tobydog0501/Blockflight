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

		/** The highest solid block of each column, made by {@link #enclosure}. */
		private final java.util.Map<Long, Integer> tops = new java.util.HashMap<>();

		/** Above every block of its column (like a heightmap). */
		@Override
		public boolean sky(int x, int y, int z) {
			Integer top = tops.get(key(x, 0, z));
			return top == null || y > top;
		}

		/** The enclosure of a blast in block (x, y, z) with this much power. */
		double enclosure(int x, int y, int z, double power) {
			tops.clear();
			for (long k : solid) {
				int ky = (int) (k << 22 >> 43); // the 21-bit y field, sign-extended
				tops.merge(k & ~(0x1FFFFFL << 21), ky, Math::max);
			}
			return Thermobaric.enclosure(this, Thermobaric.reach(this, x, y, z, Thermobaric.radius(power)));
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

	/** A room with an inside of 5×3×5 (x 0..4, y 0..2, z 0..4), walls and roof one block thick, no openings. */
	private static World sealedRoom() {
		World w = ground();
		w.box(-1, -1, -1, 5, 3, 5);
		for (int x = 0; x <= 4; x++)
			for (int y = 0; y <= 2; y++)
				for (int z = 0; z <= 4; z++)
					w.clear(x, y, z);
		return w;
	}

	/** {@link #sealedRoom} with a 1×2 window in the x = 5 wall at z = 2, y = 1..2. */
	private static World roomWithWindow() {
		World w = sealedRoom();
		w.clear(5, 1, 2);
		w.clear(5, 2, 2);
		return w;
	}

	@Test
	void openGroundIsNotEnclosed() {
		World w = ground();
		double e = w.enclosure(0, 0, 0, 6);
		assertTrue(e < 0.05, "open ground: " + e);
		assertEquals(0, w.enclosure(0, 4, 0, 6), 1e-9, "in the air");
	}

	@Test
	void outdoorsOnlyTheNearbyBlocksCount() {
		World wall = ground();
		wall.box(1, 0, -20, 1, 6, 20);
		double e = wall.enclosure(0, 0, 0, 6);
		assertTrue(e > 0.05 && e < 0.35, "beside a wall: " + e);
		// A trench 3 wide and 3 deep: the cloud spills out over the top.
		World trench = new World();
		trench.box(-20, -4, -20, 20, -1, 20);
		for (int x = -20; x <= 20; x++)
			for (int y = -3; y <= -1; y++)
				for (int z = -1; z <= 1; z++)
					trench.clear(x, y, z);
		e = trench.enclosure(0, -3, 0, 6);
		assertTrue(e < 0.35, "trench: " + e);
		// Four walls without a roof: open to the sky.
		World yard = sealedRoom();
		for (int x = -1; x <= 5; x++)
			for (int z = -1; z <= 5; z++)
				yard.clear(x, 3, z);
		e = yard.enclosure(2, 1, 2, 6);
		assertTrue(e < 0.2, "roofless walls: " + e);
	}

	@Test
	void aRoomStaysEnclosedThroughItsWindowOrDoor() {
		// The cloud spills out of the window, but indoors the window is only a vent: what's outside doesn't count.
		World w = roomWithWindow();
		for (double power : new double[] {2, 6, 16}) {
			double e = w.enclosure(2, 1, 2, power);
			assertTrue(e >= 0.9, "room with a window, power " + power + ": " + e);
		}
		World door = sealedRoom();
		for (int y = 0; y <= 1; y++)
			for (int z = 1; z <= 3; z++)
				door.clear(5, y, z);
		double e = door.enclosure(2, 1, 2, 6);
		assertTrue(e >= 0.85, "room with a 3x2 door: " + e);
		assertEquals(1, sealedRoom().enclosure(2, 1, 2, 6), 1e-9, "sealed room");
		// A 3x3 tunnel, open at both ends far away: the cloud runs out of reach inside it.
		World tunnel = new World();
		tunnel.box(-20, -1, -2, 20, 3, 2);
		for (int x = -20; x <= 20; x++)
			for (int y = 0; y <= 2; y++)
				for (int z = -1; z <= 1; z++)
					tunnel.clear(x, y, z);
		e = tunnel.enclosure(0, 1, 0, 6);
		assertTrue(e >= 0.7, "tunnel: " + e);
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
