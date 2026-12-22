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
			for (float m : new float[] {BlastWorlds.DIRT, BlastWorlds.PLANKS, BlastWorlds.STONE, BlastWorlds.IRON}) {
				ApJet.Shot shot = intoWall(BlastWorlds.wall(m, 0), power);
				ApJet.Shot thin = intoWall(BlastWorlds.wall(m, 3), power);
				line.append(String.format(" %s: endless %d (jet %d channel %d crater %d) (HE %d), 3 thick %d (scab %d spall rays %d);",
					m == BlastWorlds.DIRT ? "dirt" : m == BlastWorlds.PLANKS ? "planks" : m == BlastWorlds.STONE ? "stone" : "iron", shot.broken().size(), shot.jet.size(), shot.channel.size(),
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
	}

	/** How many blocks deep the jet goes into an endless wall. */
	static int deep(float toughness, double power) {
		return intoWall(BlastWorlds.wall(toughness, 0), power).jet.size();
	}

	/** How many blocks of the wall's x-th layer a charge breaks. */
	static int layer(ApJet.Shot shot, int layer) {
		int[] n = {0};
		shot.broken().forEach((x, y, z) -> {
			if (x == layer) n[0]++;
		});
		return n[0];
	}

	@Test
	void apToughness() {
		assertEquals(6, ApJet.toughness(6, 1.5F), 1e-6, "stone");
		assertEquals(20, ApJet.toughness(6, 5), 1e-4, "iron");
		assertEquals(12, ApJet.toughness(6, 3), 1e-4, "deepslate");
		assertEquals(0.5, ApJet.toughness(0.5F, 0.5F), 1e-6, "soft blocks are as tough as their blast resistance");
		assertEquals(0.3, ApJet.toughness(0.3F, 0.3F), 1e-6, "glass");
		assertTrue(ApJet.stops(ApJet.toughness(1200, 50)), "obsidian");
	}

	@Test
	void apIronHoldsBetterThanStone() {
		// 1, 3 and 8 TNT, and the strongest creative warhead: blocks of stone, of iron.
		double[] powers = {2, 6, 16, 500};
		int[] stone = {1, 3, 7, 48};
		int[] iron = {0, 1, 3, 22};
		for (int i = 0; i < powers.length; i++) {
			assertEquals(stone[i], deep(BlastWorlds.STONE, powers[i]), "stone at " + powers[i]);
			assertEquals(iron[i], deep(BlastWorlds.IRON, powers[i]), "iron at " + powers[i]);
			int s = intoWall(BlastWorlds.wall(BlastWorlds.STONE, 0), powers[i]).broken().size();
			int f = intoWall(BlastWorlds.wall(BlastWorlds.IRON, 0), powers[i]).broken().size();
			assertTrue(s >= 3 * f, "power " + powers[i] + " breaks " + s + " stone, " + f + " iron");
		}
		assertEquals(0, intoWall(BlastWorlds.wall(BlastWorlds.IRON, 0), 2).broken().size(), "1 TNT doesn't get through iron");
	}

	@Test
	void apBigChargesDigBigHoles() {
		for (double p = 0.5; p < 500; p += 0.5) {
			assertTrue(ApJet.depth(p + 0.5) > ApJet.depth(p) && ApJet.depth(p + 0.5) - ApJet.depth(p) < 0.4, "depth at " + p);
			assertTrue(ApJet.craterRadius(p + 0.5) > ApJet.craterRadius(p) && ApJet.craterRadius(p + 0.5) - ApJet.craterRadius(p) < 0.5,
				"crater at " + p);
			assertTrue(ApJet.channelRadius(p + 0.5) >= ApJet.channelRadius(p), "hole at " + p);
		}
		ApJet.Shot shot = intoWall(BlastWorlds.wall(BlastWorlds.STONE, 0), 500);
		int width = 0;
		while (shot.broken().contains(20, 0, width + 1)) width++;
		assertTrue(width >= 3, "20 blocks into stone the hole is still " + (2 * width + 1) + " wide");
		assertTrue(layer(shot, 0) > 100, "crater " + layer(shot, 0));
		assertTrue(layer(shot, 40) > 20, "hole 40 blocks in " + layer(shot, 40));
	}

	@Test
	void apHoleStaysInTheWall() {
		// A wall on a stone floor: the charge doesn't dig up the floor far in front of the wall, or the one behind it.
		BlastWorlds.World w = new BlastWorlds.World((x, y, z) -> y < -4 || x >= 0 && x < 3, BlastWorlds.STONE);
		int[] far = {0};
		intoWall(w, 500).channel.forEach((x, y, z) -> {
			if (x < -1 || x > 3) far[0]++;
		});
		assertEquals(0, far[0]);
	}

	@Test
	void apObsidianShieldsWhatIsBehindIt() {
		// Stone, with an obsidian layer 2 blocks beside the jet: what's behind the layer stays.
		BlastWorlds.World w = new BlastWorlds.World((x, y, z) -> x >= 0, BlastWorlds.STONE);
		for (int x = -1; x < 60; x++) {
			for (int z = -12; z <= 12; z++) {
				w.set(x, 2, z, BlastWorlds.OBSIDIAN);
			}
		}
		ApJet.Shot shot = intoWall(w, 500);
		int[] sides = {0, 0};
		shot.broken().forEach((x, y, z) -> {
			if (y >= 2) sides[0]++;
			if (y <= -2) sides[1]++;
		});
		assertEquals(0, sides[0], "nothing from the obsidian on");
		assertTrue(sides[1] > 100, "the other side goes: " + sides[1]);
	}

	@Test
	void apSpallGoesThroughGlass() {
		BlastWorlds.World w = BlastWorlds.wall(BlastWorlds.STONE, 1);
		double open = spallOn(intoWall(w, 6), 4, 1, 0);
		for (int y = -4; y <= 4; y++) {
			for (int z = -4; z <= 4; z++) {
				w.set(2, y, z, BlastWorlds.GLASS);
			}
		}
		ApJet.Shot shot = intoWall(w, 6);
		double behindGlass = spallOn(shot, 4, 1, 0);
		assertTrue(shot.spalled.contains(2, 1, 0), "the glass breaks");
		assertTrue(behindGlass > 0.7 * open && behindGlass < open, "behind glass " + behindGlass + ", in the open " + open);
	}

	@Test
	void apBigChargeIsQuick() {
		long t0 = BlastWorlds.cpuNanos();
		ApJet.Shot shot = intoWall(BlastWorlds.wall(BlastWorlds.DIRT, 0), 500);
		long ms = (BlastWorlds.cpuNanos() - t0) / 1_000_000;
		System.out.println("AP power 500 in dirt: " + shot.broken().size() + " blocks in " + ms + " ms");
		assertTrue(ms < 1000, ms + " ms");
	}

	@Test
	void dropPredictorMatchesAStepByStepThrow() {
		// Flat ground at y = 0, dropped from 20 blocks at 10 m/s forward.
		DropPredictor.Ground flat = (x0, y0, z0, x1, y1, z1) -> {
			if (y1 > 0) return null;
			double t = y0 / (y0 - y1);
			return new double[] {x0 + (x1 - x0) * t, 0, z0 + (z1 - z0) * t};
		};
		// Minecraft 1.21.2 and up: fall, slow down, move. Before: move, slow down, fall.
		double[] landed = new double[2];
		for (boolean moveFirst : new boolean[] {false, true}) {
			double[] hit = DropPredictor.predict(0, 20, 0, 0.5, 0, 0, -64, flat, moveFirst);
			assertNotNull(hit);
			// The same motion, stepped here.
			double x = 0, y = 20, px = 0, py = 20, vx = 0.5, vy = 0;
			int ticks = 0;
			while (y > 0) {
				px = x;
				py = y;
				if (moveFirst) {
					x += vx;
					y += vy;
					vx *= 0.99;
					vy = vy * 0.99 - 0.03;
				} else {
					vy = (vy - 0.03) * 0.99;
					vx *= 0.99;
					x += vx;
					y += vy;
				}
				ticks++;
			}
			assertEquals(ticks, (int) hit[3]);
			assertEquals(px + (x - px) * py / (py - y), hit[0], 1e-9);
			assertEquals(0, hit[1], 1e-9);
			landed[moveFirst ? 1 : 0] = hit[0];
		}
		assertTrue(landed[1] - landed[0] > 0.3, "moving first carries it further: " + landed[1] + " vs " + landed[0]);
		// Over the void: no landing, and no looking further than the bottom of the world.
		int[] looks = {0};
		assertNull(DropPredictor.predict(0, 20, 0, 0, 0, 0, -10, (a, b, c, d, e, f) -> {
			looks[0]++;
			return null;
		}));
		assertTrue(looks[0] < 60, "stops below the world: " + looks[0] + " looks");
	}
}
