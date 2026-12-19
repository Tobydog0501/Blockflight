package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Video transmitters ({@link Vtx}): how much signal walls and distance cost each one. */
class VtxTest {
	@Test
	void theStockVtxIsTheOldSignalModel() {
		// Before 0.7.0: 0.035 per solid sample up to 0.6, and a fade over the last 25 % of the range.
		for (int n = 0; n < 40; n++) {
			assertEquals(Math.min(0.6, n * 0.035), Vtx.MW400.obstructionLoss(n), 1e-9);
		}
		assertEquals(0, Vtx.MW400.edgeLoss(120, 160), 1e-9);
		assertEquals(0.5, Vtx.MW400.edgeLoss(140, 160), 1e-9);
		assertEquals(1, Vtx.MW400.edgeLoss(160, 160), 1e-9);
	}

	@Test
	void aBetterVtxLosesLessToTheSameWall() {
		for (int n = 1; n < 40; n++) {
			for (int i = 1; i < Vtx.values().length; i++) {
				Vtx worse = Vtx.values()[i - 1];
				Vtx better = Vtx.values()[i];
				assertTrue(better.obstructionLoss(n) < worse.obstructionLoss(n), better + " vs " + worse + " at " + n);
				assertTrue(better.edgeLoss(150, 160) < worse.edgeLoss(150, 160), better + " near the edge");
				assertTrue(better.betterThan(worse) && !worse.betterThan(better));
			}
		}
		// A building's worth of wall (20 samples): the stock VTX hits its cap, the 1.3 GHz loses a sixth of that.
		assertEquals(0.6, Vtx.MW400.obstructionLoss(20), 1e-9);
		assertEquals(0.175, Vtx.GHZ1_3.obstructionLoss(20), 1e-9);
		for (Vtx v : Vtx.values()) {
			assertEquals(v.wallCap, v.obstructionLoss(10_000), 1e-9, v + " cap");
			assertEquals(0, v.edgeLoss(160 * v.fadeStart, 160), 1e-9, v + " fade start");
		}
		assertEquals(0, Vtx.GHZ1_3.edgeLoss(140, 160), 1e-9, "a clean picture where the stock VTX is half static");
	}

	@Test
	void idsRoundTrip() {
		for (Vtx v : Vtx.values()) {
			assertSame(v, Vtx.byId(v.id, null));
			assertSame(v, Vtx.byOrdinal(v.ordinal()));
		}
		assertNull(Vtx.byId("2w", null));
		assertSame(Vtx.MW400, Vtx.byId(null, Vtx.MW400));
		assertNull(Vtx.byOrdinal(-1));
	}

	@Test
	void framesComeWithTheirOwn() {
		assertSame(Vtx.MW25, Frame.THREE.defaultVtx);
		assertSame(Vtx.MW400, Frame.FIVE.defaultVtx);
		assertSame(Vtx.W1, Frame.SEVEN.defaultVtx);
		assertSame(Vtx.W1, Frame.TEN.defaultVtx);
		for (Frame f : Frame.values()) {
			assertSame(f.defaultVtx, f.vtx());
		}
	}
}
