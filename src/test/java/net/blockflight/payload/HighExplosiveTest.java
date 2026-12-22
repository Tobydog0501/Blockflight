package net.blockflight.payload;

import static net.blockflight.payload.BlastWorlds.DIRT;
import static net.blockflight.payload.BlastWorlds.GLASS;
import static net.blockflight.payload.BlastWorlds.OBSIDIAN;
import static net.blockflight.payload.BlastWorlds.PLANKS;
import static net.blockflight.payload.BlastWorlds.STONE;
import static net.blockflight.payload.BlastWorlds.WATER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The HE warhead's crater and fragments ({@link HighExplosive}). */
class HighExplosiveTest {
	/** A drone hits the ground nose-first: the blast point is 0.15 above it. */
	static HighExplosive.Result onGround(float material, double power) {
		return HighExplosive.blast(BlastWorlds.ground(material), 0.5, 0.15, 0.5, power, 1);
	}

	/** ... or a wall (x = 0 on) head-on: 0.15 in front of it. */
	static HighExplosive.Result atWall(float material, double power) {
		return HighExplosive.blast(BlastWorlds.wall(material, 0), -0.15, 0.5, 0.5, power, 1);
	}

	static int vanillaOnGround(float material, double power) {
		return BlastWorlds.vanilla(BlastWorlds.ground(material), 0.5, 0.15, 0.5, power);
	}

	static int vanillaAtWall(float material, double power) {
		return BlastWorlds.vanilla(BlastWorlds.wall(material, 0), -0.15, 0.5, 0.5, power);
	}

	/** How far down (blocks) the crater goes under the blast. */
	static int depth(HighExplosive.Result r) {
		int d = 0;
		while (r.crater().contains(0, -1 - d, 0)) d++;
		return d;
	}

	/** How far out (blocks) the crater goes along the surface. */
	static int width(HighExplosive.Result r) {
		int d = 0;
		while (r.crater().contains(1 + d, -1, 0)) d++;
		return d;
	}

	@Test
	void table() {
		System.out.println("HE blocks broken, ours (vanilla TNT of the same power):");
		for (double power : new double[] {2, 4, 6, 10, 16, 50, 500}) {
			StringBuilder line = new StringBuilder(String.format("  power %3.0f:", power));
			for (float m : new float[] {DIRT, PLANKS, STONE}) {
				java.util.Set<Long> v = BlastWorlds.vanillaSet(BlastWorlds.ground(m), 0.5, 0.15, 0.5, power);
				int vw = 0;
				while (v.contains(BlastWorlds.World.key(1 + vw, -1, 0))) vw++;
				int vd = 0;
				while (v.contains(BlastWorlds.World.key(0, -1 - vd, 0))) vd++;
				String name = m == DIRT ? "dirt" : m == PLANKS ? "planks" : "stone";
				HighExplosive.Result g = onGround(m, power);
				line.append(String.format(" %s ground %d (%d) r%d(%d) d%d(%d), wall %d (%d);", name, g.crater().size(), v.size(), width(g), vw, depth(g), vd,
					atWall(m, power).crater().size(), vanillaAtWall(m, power)));
			}
			System.out.println(line);
		}
	}

	@Test
	void lessThanTnt() {
		for (double power = 2; power <= 16; power += 2) {
			for (float m : new float[] {DIRT, PLANKS, STONE}) {
				int ours = onGround(m, power).crater().size();
				int tnt = vanillaOnGround(m, power);
				// At 1 TNT both are tiny; from 2 TNT on ours is much smaller.
				assertTrue(power <= 2 ? ours <= Math.max(1, tnt) : ours * 2 < tnt, "power " + power + " resistance " + m + ": " + ours + " vs TNT " + tnt);
				int oursWall = atWall(m, power).crater().size();
				int tntWall = vanillaAtWall(m, power);
				assertTrue(power <= 2 ? oursWall <= Math.max(1, tntWall) : oursWall * 2 < tntWall,
					"wall, power " + power + " resistance " + m + ": " + oursWall + " vs TNT " + tntWall);
			}
		}
	}

	@Test
	void smallCraterInDirt() {
		// 3 TNT: about half TNT's crater (vanilla: 5 out, 4 down).
		HighExplosive.Result r = onGround(DIRT, 6);
		assertTrue(width(r) == 2, "3 TNT crater radius in dirt " + width(r));
		assertTrue(depth(r) >= 1 && depth(r) <= 2, "3 TNT crater depth in dirt " + depth(r));
		assertTrue(HighExplosive.craterRadius(6, DIRT) > 2.5 && HighExplosive.craterRadius(6, DIRT) < 4, "estimate " + HighExplosive.craterRadius(6, DIRT));
	}

	@Test
	void stoneOnlyCracksWhereItTouches() {
		int three = atWall(STONE, 6).crater().size();
		assertTrue(three >= 1 && three <= 2, "3 TNT against stone breaks " + three);
		assertTrue(atWall(STONE, 2).crater().size() <= 1, "1 TNT against stone");
		assertTrue(onGround(STONE, 6).crater().size() >= 1, "3 TNT on a stone pad must break the block under it");
	}

	@Test
	void growsWithTheCubeRootOfTheCharge() {
		// 8 TNT is 8 times the charge: twice as wide (a little less, for what the ground soaks up).
		double one = HighExplosive.craterRadius(2, DIRT);
		double eight = HighExplosive.craterRadius(16, DIRT);
		assertEquals(2, eight / one, 0.4);
		assertTrue(width(onGround(DIRT, 16)) >= 2 * width(onGround(DIRT, 2)), "8 TNT at least twice as wide as 1 TNT");
		assertTrue(width(onGround(DIRT, 16)) <= 4, "8 TNT radius " + width(onGround(DIRT, 16)));
	}

	@Test
	void obsidianWaterAndCoverHold() {
		assertEquals(0, atWall(OBSIDIAN, 16).crater().size());
		assertEquals(0, onGround(WATER, 16).all().size(), "under water nothing breaks");
		// A stone block between the blast and dirt protects the dirt behind it.
		BlastWorlds.World w = BlastWorlds.wall(DIRT, 0);
		for (int y = -3; y <= 3; y++) {
			for (int z = -3; z <= 3; z++) {
				w.set(-1, y, z, STONE);
			}
		}
		HighExplosive.Result r = HighExplosive.blast(w, -1.65, 0.5, 0.5, 6, 1);
		assertTrue(r.crater().size() <= 1, "behind a stone layer " + r.crater().size());
		assertTrue(!r.crater().contains(0, 0, 0), "the dirt behind the stone stays");
	}

	@Test
	void plantsBreakButDontShield() {
		BlastWorlds.World w = BlastWorlds.ground(DIRT);
		w.plant(1, 0, 0).plant(2, 0, 0).plant(8, 0, 0);
		HighExplosive.Result r = HighExplosive.blast(w, 0.5, 0.15, 0.5, 6, 1);
		assertTrue(r.crater().contains(1, 0, 0) && r.crater().contains(2, 0, 0), "flowers next to the blast go");
		assertTrue(!r.crater().contains(8, 0, 0), "flowers further away stay (TNT of the same power reaches 8)");
		assertTrue(r.crater().contains(1, -1, 0), "the ground under a flower still breaks");
	}

	@Test
	void fragmentsShatterGlass() {
		// A glass wall facing the blast at different distances: close in it's shredded, far away a few panes.
		int[] distances = {3, 6, 10, 14};
		double[] share = new double[distances.length];
		for (int i = 0; i < distances.length; i++) {
			int d = distances[i];
			BlastWorlds.World w = new BlastWorlds.World((x, y, z) -> false, 0);
			int panes = 0;
			for (int y = -3; y <= 3; y++) {
				for (int z = -3; z <= 3; z++) {
					w.set(d, y, z, GLASS);
					panes++;
				}
			}
			share[i] = (double) HighExplosive.blast(w, 0.5, 0.5, 0.5, 6, 7).shattered().size() / panes;
		}
		System.out.printf("glass shattered by 3 TNT at 3/6/10/14 blocks: %.2f %.2f %.2f %.2f%n", share[0], share[1], share[2], share[3]);
		assertTrue(share[0] > 0.6, "close glass mostly shatters");
		assertTrue(share[3] < share[1] && share[3] > 0, "far glass gets a few holes");
		// Stone doesn't care about fragments.
		BlastWorlds.World stone = new BlastWorlds.World((x, y, z) -> x == 5, STONE);
		assertEquals(0, HighExplosive.blast(stone, 0.5, 0.5, 0.5, 6, 7).all().size());
		// Glass behind a stone wall is safe.
		BlastWorlds.World hidden = new BlastWorlds.World((x, y, z) -> x == 6 && Math.abs(y) <= 1 && Math.abs(z) <= 1, GLASS);
		for (int y = -6; y <= 6; y++) {
			for (int z = -6; z <= 6; z++) {
				hidden.set(4, y, z, STONE);
			}
		}
		assertEquals(0, HighExplosive.blast(hidden, 0.5, 0.5, 0.5, 6, 7).shattered().size());
	}

	@Test
	void fragmentsFlyOnThroughGlass() {
		// Rows of full glass walls: fragments get through MAX_PANES of them and break the next one; stone stops them.
		BlastWorlds.World rows = new BlastWorlds.World((x, y, z) -> x >= 5 && x <= 19 && x % 2 == 1, GLASS);
		int[] broken = new int[20];
		HighExplosive.blast(rows, 0.5, 0.5, 0.5, 16, 7).shattered().forEach((x, y, z) -> broken[x]++);
		for (int i = 0; i <= HighExplosive.MAX_PANES; i++) {
			assertTrue(broken[5 + 2 * i] > 0, "glass wall " + (i + 1) + " is hit");
		}
		assertEquals(0, broken[5 + 2 * (HighExplosive.MAX_PANES + 1)], "the next one isn't");
		BlastWorlds.World stoneFirst = new BlastWorlds.World((x, y, z) -> x == 7, GLASS);
		for (int y = -12; y <= 12; y++) {
			for (int z = -12; z <= 12; z++) {
				stoneFirst.set(5, y, z, STONE);
			}
		}
		int[] behind = {0};
		HighExplosive.blast(stoneFirst, 0.5, 0.5, 0.5, 6, 7).shattered().forEach((x, y, z) -> {
			if (Math.abs(y) <= 12 && Math.abs(z) <= 12) behind[0]++;
		});
		assertEquals(0, behind[0], "glass behind stone is safe");
	}

	@Test
	void glassIsHardlyCover() {
		assertEquals(1, HighExplosive.pastPanes(0), 1e-9);
		assertEquals(0.85, HighExplosive.pastPanes(1), 1e-9);
		assertTrue(HighExplosive.pastPanes(HighExplosive.MAX_PANES) > 0.5);
		assertEquals(0, HighExplosive.pastPanes(HighExplosive.MAX_PANES + 1), 1e-9);
	}

	@Test
	void aBigChargeIsQuick() {
		long t0 = BlastWorlds.cpuNanos();
		HighExplosive.Result r = onGround(DIRT, 500);
		long ms = (BlastWorlds.cpuNanos() - t0) / 1_000_000;
		System.out.println("power 500 in dirt: crater " + r.crater().size() + ", shattered " + r.shattered().size() + " in " + ms + " ms");
		assertTrue(ms < 1000, ms + " ms");
	}

	// ------------------------------------------------------------------ people

	/** Blast plus fragments on someone in the open, in plain sight. */
	static double inTheOpen(double power, double distance) {
		return HighExplosive.blastDamage(power, distance, 1) + HighExplosive.fragmentDamage(power, distance);
	}

	@Test
	void threeTntKillsWithinFourAndAHalfBlocks() {
		assertEquals(4.5, HighExplosive.lethalRadius(6), 1e-9);
		assertEquals(20, inTheOpen(6, 4.5), 1e-6, "a player's health, right at the lethal radius");
		assertTrue(inTheOpen(6, 4.4) > 20 && inTheOpen(6, 4.6) < 20);
		// Before 0.7.0 (vanilla blast power 6 plus fragments) it killed out to about 8.8 blocks.
		assertTrue(inTheOpen(6, 8.8) < 5, "survivable where it used to kill: " + inTheOpen(6, 8.8));
	}

	@Test
	void reachGrowsWithTheCubeRootOfTheCharge() {
		assertEquals(3.12, HighExplosive.lethalRadius(2), 0.01);
		assertEquals(6.24, HighExplosive.lethalRadius(16), 0.01);
		assertEquals(19.7, HighExplosive.lethalRadius(500), 0.1);
		assertEquals(20, inTheOpen(16, HighExplosive.lethalRadius(16)), 1e-6);
		// Out at the edge it barely scratches, and past it nothing.
		double edge = HighExplosive.hurtRadius(6);
		assertEquals(11.25, edge, 1e-9);
		assertTrue(inTheOpen(6, edge - 0.01) < 2.5, "about a point at the edge: " + inTheOpen(6, edge - 0.01));
		assertEquals(0, inTheOpen(6, edge + 0.01), 1e-9);
		assertEquals(49.1, HighExplosive.hurtRadius(500), 0.1, "creative 500 hurts out to ~49 blocks");
	}

	@Test
	void damageFallsWithDistanceAndCoverProtects() {
		double last = Double.MAX_VALUE;
		for (double d = 0.5; d < 12; d += 0.25) {
			double now = inTheOpen(6, d);
			assertTrue(now <= last, "at " + d);
			last = now;
		}
		// Fully behind cover: no fragments, and the blast sees none of the victim.
		assertEquals(0, HighExplosive.blastDamage(6, 3, 0), 1e-9);
		// Half seen: half the blast.
		assertEquals(HighExplosive.blastDamage(6, 3, 1) / 2, HighExplosive.blastDamage(6, 3, 0.5), 1e-9);
		assertEquals(0, inTheOpen(0, 1), 1e-9);
	}

	@Test
	void knockbackIsCappedAndFallsOff() {
		assertEquals(HighExplosive.MAX_KNOCKBACK, HighExplosive.knockback(6, 0.5, 1), 1e-9);
		assertEquals(0.6, HighExplosive.knockback(6, 4.5, 1), 1e-9);
		assertTrue(HighExplosive.knockback(6, 9, 1) < 0.2);
		assertEquals(0, HighExplosive.knockback(6, 4.5, 0), 1e-9);
		assertEquals(0, HighExplosive.knockback(6, 12, 1), 1e-9);
	}
}
