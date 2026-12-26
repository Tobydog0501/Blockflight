package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SectionWalkTest {
	private record Section(int x, int y, int z) {
	}

	private static final int DOWN = 0;
	private static final int UP = 1;
	private static final int WEST = 4;
	private static final int EAST = 5;

	/** A world of empty sections, 0..7 high and 10 to each side of the middle, where some are solid and some only lead certain ways. */
	private static final class Little implements SectionWalk.World<Section> {
		final Map<Section, Set<Integer>> ways = new HashMap<>();
		final Set<Section> hidden = new HashSet<>();
		int asked;

		Little solid(int x, int y, int z) {
			ways.put(new Section(x, y, z), Set.of());
			return this;
		}

		/** Only lets you see between these two sides. */
		Little only(int x, int y, int z, int a, int b) {
			ways.put(new Section(x, y, z), Set.of(a * 6 + b, b * 6 + a));
			return this;
		}

		@Override
		public Section section(int x, int y, int z) {
			asked++;
			return Math.abs(x) <= 10 && Math.abs(z) <= 10 && y >= 0 && y <= 7 ? new Section(x, y, z) : null;
		}

		@Override
		public boolean seeThrough(Section s, int from, int to) {
			Set<Integer> w = ways.get(s);
			return w == null || w.contains(from * 6 + to);
		}

		@Override
		public boolean inPicture(Section s) {
			return !hidden.contains(s);
		}
	}

	private static List<Section> walk(Little world, int x, int y, int z) {
		List<Section> out = new ArrayList<>();
		new SectionWalk<Section>().find(world, x, y, z, 10, 0, 7, out);
		assertEquals(out.size(), new HashSet<>(out).size(), "every section once");
		return out;
	}

	@Test
	void anEmptyWorldIsAllInSight() {
		List<Section> out = walk(new Little(), 0, 3, 0);
		assertEquals(21 * 21 * 8, out.size());
		assertEquals(new Section(0, 3, 0), out.get(0));
		int steps = 0;
		for (Section s : out) {
			int n = Math.abs(s.x) + Math.abs(s.y - 3) + Math.abs(s.z);
			assertTrue(n >= steps, "the nearest first");
			steps = n;
		}
	}

	@Test
	void solidGroundHidesWhatIsUnderIt() {
		Little world = new Little();
		for (int x = -10; x <= 10; x++) {
			for (int z = -10; z <= 10; z++) world.solid(x, 2, z);
		}
		List<Section> out = walk(world, 0, 5, 0);
		assertTrue(out.contains(new Section(4, 2, -7)), "the ground itself is drawn");
		assertFalse(out.stream().anyMatch(s -> s.y < 2), "what's under it isn't");

		// A shaft straight down opens the part below it, but nothing leads up again from there.
		world.only(3, 2, 3, UP, DOWN);
		out = walk(world, 0, 5, 0);
		assertTrue(out.contains(new Section(3, 1, 3)) && out.contains(new Section(9, 0, 3)));
	}

	@Test
	void neverBackTowardsTheCamera() {
		// Beside the camera a wall; the only way behind it is round its far end and back.
		Little world = new Little();
		for (int y = 0; y <= 7; y++) {
			for (int z = -10; z <= 4; z++) world.solid(2, y, z);
		}
		List<Section> out = walk(world, 0, 3, 0);
		assertTrue(out.contains(new Section(2, 3, 0)), "the wall is drawn");
		assertTrue(out.contains(new Section(5, 3, 6)), "so is what's past its end");
		assertFalse(out.contains(new Section(5, 3, 0)), "but you can't look round a corner and back");
	}

	@Test
	void everyWayInCounts() {
		// A section that leads on to the east only if you come in from above. The walk reaches it from the side and from above in the same step.
		Little world = new Little();
		for (int y = 0; y <= 7; y++) {
			for (int z = -10; z <= 10; z++) {
				if (y != 2 || z != 0) world.solid(2, y, z);
			}
		}
		world.only(1, 2, 0, UP, EAST).only(2, 2, 0, WEST, EAST);
		List<Section> out = walk(world, 0, 3, 0);
		assertTrue(out.contains(new Section(3, 2, 0)));
	}

	@Test
	void stopsAtTheEdgeOfThePicture() {
		Little world = new Little();
		for (int y = 0; y <= 7; y++) {
			for (int z = -10; z <= 10; z++) world.hidden.add(new Section(-1, y, z));
		}
		List<Section> out = walk(world, 0, 3, 0);
		assertFalse(out.stream().anyMatch(s -> s.x < 0));
		assertEquals(11 * 21 * 8, out.size());
	}

	@Test
	void fromAboveTheWorld() {
		Little world = new Little();
		for (int x = -10; x <= 10; x++) {
			for (int z = -10; z <= 10; z++) world.solid(x, 3, z);
		}
		List<Section> out = walk(world, 2, 12, -1);
		assertEquals(new Section(2, 7, -1), out.get(0), "right below the camera first");
		assertTrue(out.contains(new Section(-8, 3, 9)));
		assertFalse(out.stream().anyMatch(s -> s.y < 3));
		assertFalse(walk(new Little(), 2, -4, -1).isEmpty(), "and from below it");
	}

	@Test
	void fromBesideTheWorld() {
		// The camera stands 5 sections west of the world's edge: it sees the world from there, not what's behind a wall in it.
		Little world = new Little();
		for (int y = 0; y <= 7; y++) {
			for (int z = -10; z <= 10; z++) world.solid(-9, y, z);
		}
		List<Section> out = walk(world, -15, 3, 0);
		assertEquals(new Section(-10, 3, 0), out.get(0));
		assertTrue(out.contains(new Section(-9, 5, 2)));
		assertFalse(out.stream().anyMatch(s -> s.x > -9));
	}

	@Test
	void canBeUsedAgain() {
		SectionWalk<Section> walk = new SectionWalk<>();
		List<Section> first = new ArrayList<>();
		walk.find(new Little(), 0, 3, 0, 10, 0, 7, first);
		List<Section> small = new ArrayList<>();
		walk.find(new Little(), 4, 3, 0, 2, 0, 7, small);
		assertEquals(5 * 5 * 8, small.size());
		List<Section> again = new ArrayList<>();
		walk.find(new Little(), 0, 3, 0, 10, 0, 7, again);
		assertEquals(first, again);
	}

	/** A render distance of 32 with hilly ground: this runs up to 120 times a second beside the game. */
	@Test
	void isQuick() {
		record Cell(int x, int y, int z) {
		}
		Cell[][][] cells = new Cell[65][24][65];
		for (int x = 0; x < 65; x++) for (int y = 0; y < 24; y++) for (int z = 0; z < 65; z++) cells[x][y][z] = new Cell(x, y, z);
		SectionWalk.World<Cell> world = new SectionWalk.World<>() {
			@Override
			public Cell section(int x, int y, int z) {
				return x >= 0 && x < 65 && z >= 0 && z < 65 && y >= 0 && y < 24 ? cells[x][y][z] : null;
			}

			@Override
			public boolean seeThrough(Cell s, int from, int to) {
				return s.y > 8 + 2 * Math.sin(s.x * 0.3) * Math.cos(s.z * 0.4);
			}

			@Override
			public boolean inPicture(Cell s) {
				return s.x >= 32 && Math.abs(s.z - 32) <= s.x - 31;
			}
		};
		SectionWalk<Cell> walk = new SectionWalk<>();
		List<Cell> out = new ArrayList<>();
		var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
		long best = Long.MAX_VALUE;
		for (int k = 0; k < 60; k++) {
			out.clear();
			long t = cpu.getCurrentThreadCpuTime();
			walk.find(world, 32, 11, 32, 32, 0, 23, out);
			best = Math.min(best, cpu.getCurrentThreadCpuTime() - t);
		}
		System.out.printf("SectionWalk: %d sections in %.2f ms%n", out.size(), best / 1e6);
		assertTrue(out.size() > 5000 && best < 10_000_000, out.size() + " sections took " + best / 1e6 + " ms");
	}
}
