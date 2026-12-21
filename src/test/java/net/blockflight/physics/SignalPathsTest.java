package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@link SignalPaths}: the straight line through blocks, bent paths around them, and no cap. */
class SignalPathsTest {
	/** Pilot's eye and a drone 12 blocks north at ground level (like the vtx gametest). */
	private static final double PX = 0.5, PY = 1.62, PZ = 0.5, DX = 0.5, DY = 0.06, DZ = -11.5;

	/** Blocks by position: a material each, plus water. */
	private static final class World implements SignalPaths.Field {
		final Map<Long, RfMaterial> blocks = new HashMap<>();
		double water = -1;

		static long key(int x, int y, int z) {
			return ((long) (x & 0x1FFFFF) << 42) | ((long) (y & 0x1FFFFF) << 21) | (z & 0x1FFFFF);
		}

		World box(int x0, int y0, int z0, int x1, int y1, int z1, RfMaterial m) {
			for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
				for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
					for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
						if (m == RfMaterial.NONE) blocks.remove(key(x, y, z));
						else blocks.put(key(x, y, z), m);
					}
				}
			}
			return this;
		}

		/** A hollow box, walls one block thick. */
		World shell(int x0, int y0, int z0, int x1, int y1, int z1, RfMaterial m) {
			box(x0, y0, z0, x1, y1, z1, m);
			return box(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, RfMaterial.NONE);
		}

		@Override
		public double loss(int x, int y, int z, Vtx vtx) {
			RfMaterial m = blocks.get(key(x, y, z));
			if (m == null) return 0;
			return m.conductor ? vtx.blockLoss(0, m.loss) : vtx.blockLoss(m.loss, 0);
		}
	}

	private static double full(World w, Vtx vtx) {
		return SignalPaths.fullLoss(w, vtx, PX, PY, PZ, DX, DY, DZ, 10);
	}

	private static double straight(World w, Vtx vtx) {
		return SignalPaths.straight(w, vtx, PX, PY, PZ, DX, DY, DZ, 10);
	}

	@Test
	void openSkyCostsNothing() {
		World w = new World();
		for (Vtx v : Vtx.values()) {
			assertEquals(0, full(w, v), 1e-12);
			assertEquals(0, SignalPaths.loss(w, v, PX, PY, PZ, DX, DY, DZ, new SignalPaths.Search(), 10), 1e-12);
		}
	}

	@Test
	void aWideWallCostsItsThicknessInStone() {
		// 6 blocks of stone across the whole view: no way around it, so the straight line is the answer.
		World w = new World().box(-40, -40, -9, 40, 40, -4, RfMaterial.STONE);
		double s = straight(w, Vtx.MW400);
		assertEquals(6 * RfMaterial.STONE.loss, s, 0.003, "6 blocks of stone, a slightly slanted line");
		assertEquals(s, full(w, Vtx.MW400), 1e-12);
		assertEquals(s / 4, full(w, Vtx.GHZ1_3), 1e-9, "the 1.3 GHz loses a quarter of that");
	}

	@Test
	void theSignalGoesAroundASmallWallAtTheCostOfTheBend() {
		// A 3x3 metal plate halfway: straight through is the whole picture, around it costs a bend.
		World w = new World().box(-1, 0, -6, 1, 2, -6, RfMaterial.METAL);
		assertTrue(straight(w, Vtx.MW400) >= 1, "straight through metal");
		double stock = full(w, Vtx.MW400);
		double ghz = full(w, Vtx.GHZ1_3);
		assertTrue(stock < 0.6 && stock > 0.05, "around the plate with some static: " + stock);
		assertTrue(ghz < stock / 2, "1.3 GHz bends better: " + ghz + " vs " + stock);
	}

	@Test
	void aSealedMetalBoxIsAFaradayCage() {
		World w = new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL);
		for (Vtx v : Vtx.values()) {
			assertTrue(full(w, v) >= 1, v + " in a sealed box: " + full(w, v));
		}
		// A window facing the pilot: a clear line again.
		w.box(0, 0, -9, 0, 0, -9, RfMaterial.NONE);
		assertEquals(0, full(w, Vtx.MW400), 1e-12, "the straight line goes out of the window");
	}

	@Test
	void aWindowOnTheSideLetsSomeSignalOut() {
		// The window is on the drone's east side, so the signal has to turn ~90 degrees to reach the pilot.
		World w = new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL).box(3, 0, -12, 3, 0, -11, RfMaterial.NONE);
		double side = full(w, Vtx.MW400);
		assertTrue(side < 1 && side > 0.3, "out of the side window and round the box: " + side);
	}

	@Test
	void deepUndergroundLosesThePicture() {
		// A drone 40 blocks down in solid rock: every path has to come up through it.
		World w = new World().box(-30, -45, -40, 30, -1, 20, RfMaterial.STONE).box(0, -42, -12, 0, -40, -11, RfMaterial.NONE);
		double px = PX, py = PY, pz = PZ;
		for (Vtx v : new Vtx[] {Vtx.MW25, Vtx.MW400}) {
			double loss = SignalPaths.fullLoss(w, v, px, py, pz, 0.5, -40.9, -11.5, 10);
			assertTrue(loss >= 1, v + " 40 blocks down: " + loss);
		}
		double ghz = SignalPaths.fullLoss(w, Vtx.GHZ1_3, px, py, pz, 0.5, -40.9, -11.5, 10);
		assertTrue(ghz < 0.5, "the 1.3 GHz still gets through 40 blocks of rock: " + ghz);
	}

	/** A 9x9x5 metal house 40 blocks out with the drone inside and one 1x2 window (or none). */
	private static World house(String window) {
		World w = new World().shell(-4, -1, -44, 4, 4, -36, RfMaterial.METAL);
		switch (window) {
			case "front" -> w.box(0, 1, -36, 0, 2, -36, RfMaterial.NONE);
			case "side" -> w.box(4, 1, -40, 4, 2, -40, RfMaterial.NONE);
			case "back" -> w.box(0, 1, -44, 0, 2, -44, RfMaterial.NONE);
			default -> {
			}
		}
		return w;
	}

	private static double houseLoss(World w, Vtx v, SignalPaths.Search search) {
		return SignalPaths.loss(w, v, PX, PY, PZ, 0.5, 1.5, -39.5, search, 10);
	}

	@Test
	void aSmallWindowLetsSomeSignalOut() {
		for (String window : new String[] {"front", "side"}) {
			World w = house(window);
			double full = SignalPaths.fullLoss(w, Vtx.MW400, PX, PY, PZ, 0.5, 1.5, -39.5, 10);
			SignalPaths.Search search = new SignalPaths.Search();
			double found = 10;
			for (int t = 0; t < 2 * SignalPaths.TICKS_PER_PASS; t++) {
				found = houseLoss(w, Vtx.MW400, search);
			}
			System.out.println("metal house, window " + window + ": full search " + full + ", after two passes " + found);
			assertTrue(full < 1, "the signal gets out of the " + window + " window: " + full);
			assertTrue(found < 1, "the search finds the " + window + " window within two passes: " + found);
		}
		assertTrue(SignalPaths.fullLoss(house("none"), Vtx.MW400, PX, PY, PZ, 0.5, 1.5, -39.5, 10) >= 1, "no window, no picture");
		// The farther round the signal has to bend, the less of it is left.
		double front = SignalPaths.fullLoss(house("front"), Vtx.MW400, PX, PY, PZ, 0.5, 1.5, -39.5, 10);
		double side = SignalPaths.fullLoss(house("side"), Vtx.MW400, PX, PY, PZ, 0.5, 1.5, -39.5, 10);
		double back = SignalPaths.fullLoss(house("back"), Vtx.MW400, PX, PY, PZ, 0.5, 1.5, -39.5, 10);
		assertTrue(front < side && side < back, "front " + front + " < side " + side + " < back " + back);
		// Out of the back and round the house is two bends; one alone (nearly 180 degrees) costs the stock VTX 0.8.
		assertTrue(back >= 0.8, "a window facing away hardly helps: " + back);
	}

	@Test
	void theSearchGetsCloseToTheFullSearchAndKeepsWhatItFound() {
		World[] scenes = {
			new World().box(-1, 0, -6, 1, 2, -6, RfMaterial.METAL),
			new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL).box(3, 0, -12, 3, 0, -11, RfMaterial.NONE),
			new World().box(-6, -3, -7, 6, 4, -5, RfMaterial.STONE),
			house("side"),
		};
		for (World w : scenes) {
			for (Vtx v : Vtx.values()) {
				double full = full(w, v);
				double straight = Math.min(10, straight(w, v));
				SignalPaths.Search search = new SignalPaths.Search();
				double last = 10;
				for (int t = 0; t < 3 * SignalPaths.TICKS_PER_PASS; t++) {
					double now = SignalPaths.loss(w, v, PX, PY, PZ, DX, DY, DZ, search, 10);
					assertTrue(now <= straight + 1e-12, v + ": never worse than the straight line");
					if (t > 0) assertTrue(now <= last + 1e-12, v + ": a path once found is kept (" + now + " after " + last + ")");
					last = now;
				}
				assertEquals(full, last, 0.05, v + " after three passes");
			}
		}
	}

	/**
	 * A 7x7 iron tunnel with a 3x3 hole (walls two thick), 24 long with a dead end, its mouth facing the pilot at
	 * z = -9: blocks x -3..3, y 0..6, z -33..-10, the hole x -1..1, y 2..4, z -31..-10.
	 */
	private static World tunnel() {
		return new World().box(-3, 0, -33, 3, 6, -10, RfMaterial.METAL).box(-1, 2, -31, 1, 4, -10, RfMaterial.NONE);
	}

	/**
	 * In the middle of a metal tunnel the only way out is the mouth, which stays where it is when the drone moves: the
	 * search must follow the drone up and down the hole smoothly, close to the full search, with no sudden jumps (it
	 * used to carry its bend point along with the drone, lose it on the rim and start over).
	 */
	@Test
	void theSignalStaysSteadyAsTheDroneMovesInAMetalTunnel() {
		World w = tunnel();
		// Beside the mouth, off to one side; and in front of it but below the floor, so low heights graze its edge.
		double[][] pilots = {{6.5, 1.62, -6.5}, {0.5, 1.62, -2.5}};
		for (double[] eye : pilots) {
			for (Vtx v : new Vtx[] {Vtx.MW400, Vtx.W1}) {
				SignalPaths.Search search = new SignalPaths.Search();
				for (int t = 0; t < 2 * SignalPaths.TICKS_PER_PASS; t++) {
					SignalPaths.loss(w, v, eye[0], eye[1], eye[2], 0.5, 3.5, -20.5, search, 10);
				}
				double prev = Double.NaN;
				double maxJump = 0;
				double maxError = 0;
				double below = 0;
				double above = 0;
				int lookups = 0;
				for (int t = 0; t < 240; t++) {
					double dy = 3.5 + 1.2 * Math.sin(2 * Math.PI * t / 120.0);
					double dx = 0.5 + 0.1 * Math.sin(0.7 * t);
					int[] count = {0};
					SignalPaths.Field counted = (x, y, z, vtx) -> {
						count[0]++;
						return w.loss(x, y, z, vtx);
					};
					double now = SignalPaths.loss(counted, v, eye[0], eye[1], eye[2], dx, dy, -20.5, search, 10);
					lookups = Math.max(lookups, count[0]);
					if (!Double.isNaN(prev)) maxJump = Math.max(maxJump, Math.abs(now - prev));
					prev = now;
					if (t % 6 == 0) {
						double full = SignalPaths.fullLoss(w, v, eye[0], eye[1], eye[2], dx, dy, -20.5, 10);
						maxError = Math.max(maxError, Math.abs(now - full));
						below = Math.min(below, now - full);
						above = Math.max(above, now - full);
					}
				}
				System.out.printf(java.util.Locale.ROOT, "tunnel, pilot %s, %s: largest jump %.3f, search minus full search %.3f..%.3f, "
					+ "most lookups %d%n", java.util.Arrays.toString(eye), v, maxJump, below, above, lookups);
				assertTrue(maxJump < 0.05, v + " from " + java.util.Arrays.toString(eye) + ": the loss jumped by " + maxJump);
				assertTrue(maxError < 0.05, v + " from " + java.util.Arrays.toString(eye) + ": " + maxError + " off the full search");
			}
		}
	}

	@Test
	void theCapLimitsTheLoss() {
		World w = new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL);
		assertEquals(1, SignalPaths.loss(w, Vtx.MW400, PX, PY, PZ, DX, DY, DZ, new SignalPaths.Search(), 1), 1e-12);
	}
}
