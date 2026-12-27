package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Video transmitters ({@link Vtx}) and materials ({@link RfMaterial}): how much signal blocks, bends and distance cost. */
class VtxTest {
	@Test
	void theStockVtxIsTheReference() {
		// Material losses are what the 400 mW VTX loses per block; it fades over the last 25 % of the range.
		assertEquals(RfMaterial.STONE.loss, Vtx.MW400.blockLoss(RfMaterial.STONE.loss, 0), 1e-12);
		assertEquals(Vtx.BEND_LOSS_PER_RIGHT_ANGLE, Vtx.MW400.bendLoss(Math.PI / 2), 1e-12);
		assertEquals(0, Vtx.MW400.bendLoss(0), 1e-12);
		assertEquals(0, Vtx.MW400.edgeLoss(120, 160), 1e-9);
		assertEquals(0.5, Vtx.MW400.edgeLoss(140, 160), 1e-9);
		assertEquals(1, Vtx.MW400.edgeLoss(160, 160), 1e-9);
	}

	@Test
	void aBetterVtxLosesLessToWallsAndBendsButNotToMetal() {
		for (int i = 1; i < Vtx.radios().size(); i++) {
			Vtx worse = Vtx.radios().get(i - 1);
			Vtx better = Vtx.radios().get(i);
			assertTrue(better.blockLoss(RfMaterial.STONE.loss, 0) < worse.blockLoss(RfMaterial.STONE.loss, 0), better + " vs " + worse);
			assertTrue(better.bendLoss(1) < worse.bendLoss(1), better + " bends better than " + worse);
			assertEquals(worse.blockLoss(0, RfMaterial.METAL.loss), better.blockLoss(0, RfMaterial.METAL.loss), 1e-12,
				"metal costs every VTX the same");
			assertTrue(better.edgeLoss(150, 160) < worse.edgeLoss(150, 160), better + " near the edge");
			assertTrue(better.betterThan(worse) && !worse.betterThan(better));
		}
		// A building's worth of stone (20 blocks): no cap any more; the 1.3 GHz loses a quarter of what the stock one does.
		assertEquals(0.7, 20 * Vtx.MW400.blockLoss(RfMaterial.STONE.loss, 0), 1e-9);
		assertEquals(0.175, 20 * Vtx.GHZ1_3.blockLoss(RfMaterial.STONE.loss, 0), 1e-9);
		for (Vtx v : Vtx.radios()) {
			assertEquals(0, v.edgeLoss(160 * v.fadeStart, 160), 1e-9, v + " fade start");
			assertTrue(v.blockLoss(0, RfMaterial.METAL.loss) >= 1, v + ": one block of metal takes the whole picture");
		}
		assertEquals(0, Vtx.GHZ1_3.edgeLoss(140, 160), 1e-9, "a clean picture where the stock VTX is half static");
	}

	@Test
	void nothingWeakensAFiber() {
		assertEquals(0, Vtx.FIBER.blockLoss(RfMaterial.STONE.loss, RfMaterial.METAL.loss));
		assertEquals(0, Vtx.FIBER.bendLoss(Math.PI));
		assertEquals(0, Vtx.FIBER.edgeLoss(159, 160));
		assertEquals(1, Vtx.FIBER.edgeLoss(160, 160), "it ends where the loaded world ends");
		assertEquals(0, Vtx.FIBER.extraWatts);
		for (Vtx v : Vtx.radios()) assertTrue(Vtx.FIBER.betterThan(v));
		assertSame(Vtx.MW400, FrameSpecs.parse("{\"5in\": {\"vtx\": \"fiber\"}}").get("5in").vtx(), "a frame can't come with one");
	}

	@Test
	void materialsFromMostToLeastBlocking() {
		RfMaterial[] order = {RfMaterial.METAL, RfMaterial.STONE, RfMaterial.SOIL, RfMaterial.WOOD, RfMaterial.PLANT,
			RfMaterial.GLASS, RfMaterial.NONE};
		for (int i = 1; i < order.length; i++) {
			assertTrue(order[i - 1].loss > order[i].loss, order[i - 1] + " blocks more than " + order[i]);
		}
		assertTrue(RfMaterial.METAL.conductor && !RfMaterial.STONE.conductor);
		assertEquals(0.5, RfMaterial.DEFAULT_WATER_LOSS_PERCENT / 100.0, 1e-12, "two blocks of water end the stock picture");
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
