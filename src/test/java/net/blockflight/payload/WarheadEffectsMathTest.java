package net.blockflight.payload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The AP shaped charge and the drop predictor (the HE blast is in {@link HighExplosiveTest}, the thermobaric wave in
 * {@link ThermobaricTest}).
 */
class WarheadEffectsMathTest {
	/** A drone flies head-on (+x) into a wall from x = 0 on: the charge goes off 0.15 in front of it. */
	static ApJet.Shot intoWall(BlastSpace world, double power) {
		return ApJet.fire(world, -0.15, 0.5, 0.5, 1, 0, 0, power);
	}

	/** The strongest spall that reaches a block (its box, grown by the spall's hit radius), or 0. */
	static double spallOn(ApJet.Shot shot, int x, int y, int z) {
		double best = 0;
		double g = ApJet.SPALL_HIT_RADIUS;
		for (ApJet.Spall s : shot.spall) {
			double near = 0;
			double far = s.reach();
			double[] o = {s.x(), s.y(), s.z()};
			double[] d = {s.dx(), s.dy(), s.dz()};
			double[] lo = {x - g, y - g, z - g};
			double[] hi = {x + 1 + g, y + 1 + g, z + 1 + g};
			for (int i = 0; i < 3 && near <= far; i++) {
				if (Math.abs(d[i]) < 1e-12) {
					if (o[i] < lo[i] || o[i] > hi[i]) far = -1;
					continue;
				}
				double t0 = (lo[i] - o[i]) / d[i];
				double t1 = (hi[i] - o[i]) / d[i];
				near = Math.max(near, Math.min(t0, t1));
				far = Math.min(far, Math.max(t0, t1));
			}
			if (near <= far) best = Math.max(best, s.strengthAt(near, shot.spallLength));
		}
		return best;
	}

	@Test
	void apTable() {
		System.out.println("AP blocks broken (HE of the same power):");
		for (double power : new double[] {2, 4, 6, 8, 10, 16, 50, 500}) {
			StringBuilder line = new StringBuilder(String.format("  power %3.0f:", power));
			for (float m : new float[] {BlastWorlds.DIRT, BlastWorlds.PLANKS, BlastWorlds.STONE}) {
				ApJet.Shot shot = intoWall(BlastWorlds.wall(m, 0), power);
				ApJet.Shot thin = intoWall(BlastWorlds.wall(m, 3), power);
				line.append(String.format(" %s: endless %d (jet %d channel %d crater %d) (HE %d), 3 thick %d (scab %d spall rays %d);",
					m == BlastWorlds.DIRT ? "dirt" : m == BlastWorlds.PLANKS ? "planks" : "stone", shot.broken().size(), shot.jet.size(), shot.channel.size(),
					shot.crater.size(),
					HighExplosiveTest.atWall(m, power).crater().size(), thin.broken().size(), thin.scab.size(), thin.spall.size()));
			}
			System.out.println(line);
		}
	}

	@Test
	void apHolesAStoneWallAndSpallsBehind() {
		BlastWorlds.World wall = BlastWorlds.wall(BlastWorlds.STONE, 3);
		// Glass behind it: one pane 3.5 blocks on and 16° off the axis, one 60° off.
		wall.set(6, 1, 0, BlastWorlds.GLASS).set(4, 3, 0, BlastWorlds.GLASS);
		ApJet.Shot shot = intoWall(wall, 6);
		for (int x = 0; x < 3; x++) {
			assertTrue(shot.jet.contains(x, 0, 0), "3 TNT holes 3 blocks of stone, block " + x);
		}
		assertTrue(shot.crater.size() >= 4 && shot.crater.size() <= 9, "entry crater " + shot.crater.size());
		assertTrue(shot.scab.size() >= 4, "a scab off the back face " + shot.scab.size());
		int[] inWall = {0};
		shot.broken().forEach((x, y, z) -> {
			if (x >= 0 && x < 3) inWall[0]++;
		});
		int stone = inWall[0];
		int he = HighExplosiveTest.atWall(BlastWorlds.STONE, 6).crater().size();
		assertTrue(stone >= 3 * Math.max(1, he), "AP stone " + stone + " vs HE " + he);
		assertTrue(shot.spalled.contains(6, 1, 0), "spall breaks the glass 16° off the axis");
		assertFalse(shot.broken().contains(4, 3, 0), "nothing outside the 30° cone");
		assertTrue(spallOn(shot, 6, 1, 0) > 0, "spall reaches the pane");
		assertEquals(0, spallOn(shot, 5, 3, 0), "spall stays in the cone");
		// Behind the wall it hurts most on the axis.
		BlastWorlds.World bare = BlastWorlds.wall(BlastWorlds.STONE, 3);
		ApJet.Shot open = intoWall(bare, 6);
		assertTrue(spallOn(open, 5, 0, 0) > spallOn(open, 5, 1, 0) && spallOn(open, 5, 1, 0) > 0, "strongest on the axis");
		assertTrue(spallOn(open, 4, 0, 0) > spallOn(open, 7, 0, 0), "fades with distance");
	}

	@Test
	void apSpallBreaksWeakBlocksOnly() {
		BlastWorlds.World wall = BlastWorlds.wall(BlastWorlds.STONE, 1);
		wall.set(3, 0, 0, BlastWorlds.STONE).set(3, 1, 0, BlastWorlds.DIRT);
		ApJet.Shot shot = intoWall(wall, 6);
		assertTrue(shot.jet.contains(3, 0, 0), "the jet goes through the second block too");
		assertTrue(shot.spalled.contains(3, 1, 0), "spall breaks dirt behind the wall");
		BlastWorlds.World stoneBehind = BlastWorlds.wall(BlastWorlds.STONE, 1);
		stoneBehind.set(3, 1, 0, BlastWorlds.STONE);
		assertFalse(intoWall(stoneBehind, 6).broken().contains(3, 1, 0), "spall doesn't break stone");
	}

	@Test
	void apBeatsHeEverywhere() {
		for (double power = 2; power <= 16; power += 2) {
			for (float m : new float[] {BlastWorlds.DIRT, BlastWorlds.PLANKS, BlastWorlds.STONE}) {
				int ap = intoWall(BlastWorlds.wall(m, 0), power).broken().size();
				int he = HighExplosiveTest.atWall(m, power).crater().size();
				assertTrue(ap > he, "power " + power + " resistance " + m + ": AP " + ap + " vs HE " + he);
				// Straight down into the ground as well.
				int apDown = ApJet.fire(BlastWorlds.ground(m), 0.5, 0.15, 0.5, 0, -1, 0, power).broken().size();
				int heDown = HighExplosiveTest.onGround(m, power).crater().size();
				assertTrue(apDown > heDown, "down, power " + power + " resistance " + m + ": AP " + apDown + " vs HE " + heDown);
			}
		}
	}

	@Test
	void apObsidianAndOpenAir() {
		assertEquals(0, intoWall(BlastWorlds.wall(BlastWorlds.OBSIDIAN, 0), 16).broken().size(), "obsidian holds");
		// An obsidian face doesn't let the crater eat the stone behind it.
		BlastWorlds.World faced = BlastWorlds.wall(BlastWorlds.STONE, 0);
		for (int y = -5; y <= 5; y++) {
			for (int z = -5; z <= 5; z++) {
				faced.set(0, y, z, BlastWorlds.OBSIDIAN);
			}
		}
		assertEquals(0, intoWall(faced, 16).broken().size(), "nothing behind obsidian");
		ApJet.Shot air = intoWall(new BlastWorlds.World((x, y, z) -> false, 0), 6);
		assertEquals(-1, air.entry);
		assertTrue(air.broken().isEmpty() && air.spall.isEmpty(), "in the open: no crater, no spall");
		assertEquals(ApJet.REACH_PAST_EXIT, air.end, 1e-9);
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
