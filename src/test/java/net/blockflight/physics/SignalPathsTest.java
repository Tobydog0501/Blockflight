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

	@Test
	void theSearchSettlesOnTheBestPathWithinAFewTicks() {
		World[] scenes = {
			new World().box(-1, 0, -6, 1, 2, -6, RfMaterial.METAL),
			new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL).box(3, 0, -12, 3, 0, -11, RfMaterial.NONE),
			new World().box(-6, -3, -7, 6, 4, -5, RfMaterial.STONE),
		};
		int ticks = (SignalPaths.COUNT + SignalPaths.SLICE - 1) / SignalPaths.SLICE;
		for (World w : scenes) {
			for (Vtx v : Vtx.values()) {
				SignalPaths.Search search = new SignalPaths.Search();
				double last = Double.NaN;
				for (int t = 0; t < ticks; t++) {
					last = SignalPaths.loss(w, v, PX, PY, PZ, DX, DY, DZ, search, 10);
				}
				assertEquals(full(w, v), last, 1e-12, v + " after " + ticks + " ticks");
				// And it keeps it: the last best path is re-checked every tick.
				assertEquals(last, SignalPaths.loss(w, v, PX, PY, PZ, DX, DY, DZ, search, 10), 1e-12);
			}
		}
	}

	@Test
	void theCapLimitsTheLoss() {
		World w = new World().shell(-2, -2, -14, 3, 3, -9, RfMaterial.METAL);
		assertEquals(1, SignalPaths.loss(w, Vtx.MW400, PX, PY, PZ, DX, DY, DZ, new SignalPaths.Search(), 1), 1e-12);
	}
}
