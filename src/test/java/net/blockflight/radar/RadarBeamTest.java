package net.blockflight.radar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.blockflight.physics.Frame;
import net.blockflight.physics.RfMaterial;
import org.junit.jupiter.api.Test;

/** What a radar gets an echo from ({@link RadarBeam}): distance, drone size, and what's in the way. */
class RadarBeamTest {
	private static final RadarBeam.Field CLEAR = (x, y, z) -> null;

	/** Something {@code thick} blocks thick across the way, 10 blocks east of the radar. */
	private static RadarBeam.Field wall(RfMaterial m, int thick) {
		return (x, y, z) -> x >= 10 && x < 10 + thick ? RadarBeam.Cell.full(RadarBeam.db(m)) : null;
	}

	/** How far east a radar with a range of 160 sees this frame. */
	private static int reach(RadarBeam.Field field, Frame frame) {
		int far = 0;
		for (int d = 1; d <= 200; d++) {
			if (RadarBeam.sees(field, 160, frame, 0.5, 0.8, 0.5, d + 0.5, 0.8, 0.5)) far = d;
		}
		return far;
	}

	@Test
	void biggerDronesAreSeenFarther() {
		assertEquals(87, reach(CLEAR, Frame.THREE));
		assertEquals(113, reach(CLEAR, Frame.FIVE));
		assertEquals(133, reach(CLEAR, Frame.SEVEN));
		assertEquals(160, reach(CLEAR, Frame.TEN));
	}

	@Test
	void rangeIsAStraightLineIncludingHeight() {
		assertTrue(RadarBeam.sees(CLEAR, 100, Frame.TEN, 0, 0, 0, 60, 79, 0));
		assertFalse(RadarBeam.sees(CLEAR, 100, Frame.TEN, 0, 0, 0, 60, 81, 0));
		assertTrue(RadarBeam.sees(CLEAR, 100, Frame.TEN, 0, 0, 0, 0, 0, 0));
	}

	@Test
	void solidBlocksHideADrone() {
		for (RfMaterial m : new RfMaterial[] {RfMaterial.STONE, RfMaterial.SOIL, RfMaterial.WOOD, RfMaterial.METAL}) {
			assertEquals(9, reach(wall(m, 1), Frame.TEN), "one block of " + m + " hides what's behind it");
		}
	}

	@Test
	void leavesOnlyShortenTheRange() {
		int clear = reach(CLEAR, Frame.TEN);
		int tree = reach(wall(RfMaterial.PLANT, 5), Frame.TEN);
		int wood = reach(wall(RfMaterial.PLANT, 15), Frame.TEN);
		assertTrue(wood < tree && tree < clear, clear + " > " + tree + " > " + wood);
		// 5 dB each way: 10^(-5/20) of the range.
		assertEquals(160 * Math.pow(10, -0.25), tree, 1.5);
		assertTrue(wood > 25, "a wood doesn't hide a drone close by: " + wood);
	}

	/** Solid parts in the block at x, y 0, z 0. */
	private static RadarBeam.Field at(int x, double db, double crossing, double... boxes) {
		RadarBeam.Cell cell = new RadarBeam.Cell(db, crossing, boxes, 0, 0);
		return (bx, by, bz) -> bx == x && by == 0 && bz == 0 ? cell : null;
	}

	private static final double METAL = RadarBeam.db(RfMaterial.METAL);
	private static final double STONE = RadarBeam.db(RfMaterial.STONE);
	/** The middle of the antenna in the radar's block, at 0, 0, 0. */
	private static final double ANTENNA = 12.5 / 16;

	/** Whether the radar sees a 5" this far east and this high above its floor. */
	private static boolean seesLow(RadarBeam.Field field, double east, double height) {
		return RadarBeam.sees(field, 160, Frame.FIVE, 0.5, ANTENNA, 0.5, 0.5 + east, height, 0.5);
	}

	@Test
	void theBeamPassesOverWhatsLowerThanTheAntenna() {
		// The Drone Alarm's shape, right beside the radar: base and dome, 11 pixels high.
		RadarBeam.Field alarm = at(1, METAL, 0, 3 / 16.0, 0, 3 / 16.0, 13 / 16.0, 4 / 16.0, 13 / 16.0, 5 / 16.0, 4 / 16.0, 5 / 16.0, 11 / 16.0, 11 / 16.0, 11 / 16.0);
		assertTrue(seesLow(alarm, 15, 3.6), "over the alarm");
		assertTrue(seesLow(alarm, 90, 3.6), "also far out");
		assertTrue(seesLow(at(1, STONE, 0, 0, 0, 0, 1, 0.5, 1), 90, 3.6), "over a bottom slab");
		assertFalse(seesLow(at(1, STONE, 0, 0, 0.5, 0, 1, 1, 1), 40, 4), "not through a top slab");
		RadarBeam.Field block = at(1, STONE, 0, 0, 0, 0, 1, 1, 1);
		assertFalse(seesLow(block, 40, 4), "not through a full block");
		assertTrue(seesLow(CLEAR, 40, 4));
		// The top third of the antenna clears the block at about 8 degrees up, which is enough for a third of the range.
		assertTrue(seesLow(block, 15, 3.6), "over it at a steeper angle, close by");
		assertFalse(seesLow(block, 60, 12), "but not far out");
		assertTrue(seesLow(block, 60, 30), "and all of it clears it higher up");
	}

	@Test
	void theBeamPassesTheGapsOfAFence() {
		// Two rails with a gap between them, running across the way; the beam level with the gap, then with a rail.
		RadarBeam.Field rails = at(3, RadarBeam.db(RfMaterial.WOOD) * 100, 0, 7 / 16.0, 0, 0, 9 / 16.0, 0.2, 1, 7 / 16.0, 0.9, 0, 9 / 16.0, 1, 1);
		assertEquals(1, RadarBeam.ray(rails, 0.5, 0.5, 0.5, 20, 0.5, 0.5), 1e-12);
		assertEquals(0, RadarBeam.ray(rails, 0.5, 0.95, 0.5, 20, 0.95, 0.5), 1e-12);
	}

	@Test
	void levelWithAnEdgeTheRangeIsHalf() {
		// A wall 10 blocks away that covers exactly half of the beam, from the side. The middle rays run along its face.
		RadarBeam.Field half = (x, y, z) -> x == 10 && z < 0 ? RadarBeam.Cell.full(STONE) : null;
		int far = 0;
		for (int d = 12; d <= 160; d++) {
			if (RadarBeam.sees(half, 160, Frame.TEN, 0.5, 0.5, 0, d + 0.5, 0.5, 0)) far = d;
		}
		assertTrue(far > 160 * 0.3 && far < 160 * 0.7, "about half of 160: " + far);
	}

	@Test
	void barsAndGratesLetSomeThrough() {
		RadarBeam.Field bars = (x, y, z) -> x == 10 ? new RadarBeam.Cell(0, RadarBeam.BARS_DB, new double[] {7 / 16.0, 0, 0, 9 / 16.0, 1, 1}, 0, 0) : null;
		assertEquals(160 * 0.55, reach(bars, Frame.TEN), 1.5);
		assertEquals(113 * 0.55, reach(bars, Frame.FIVE), 1.5);
		RadarBeam.Field grate = (x, y, z) -> x == 10 ? new RadarBeam.Cell(0, RadarBeam.GRATE_DB, new double[] {0, 0, 0, 1, 1, 1}, 0, 0) : null;
		assertEquals(160 * 0.09, reach(grate, Frame.TEN), 1.5);
	}

	@Test
	void iceIsNearlyClear() {
		RadarBeam.Field ice = (x, y, z) -> x >= 10 && x < 13 ? RadarBeam.Cell.full(RadarBeam.ICE_DB) : null;
		assertTrue(reach(ice, Frame.TEN) > 130, "through 3 blocks of ice: " + reach(ice, Frame.TEN));
	}

	@Test
	void waterStopsItUpToItsSurface() {
		RadarBeam.Field sea = (x, y, z) -> x >= 3 && x < 10 && y == 0 ? new RadarBeam.Cell(0, 0, new double[0], RadarBeam.WATER_DB, 8 / 9.0) : null;
		assertEquals(0, RadarBeam.ray(sea, 0.5, 0.5, 0.5, 20, 0.5, 0.5), 1e-12);
		assertEquals(1, RadarBeam.ray(sea, 0.5, 0.95, 0.5, 20, 0.95, 0.5), 1e-12);
	}

	@Test
	void anIronDoorStopsItAndAGlassPaneOnlyShortensTheRange() {
		RadarBeam.Field door = (x, y, z) -> x == 10 ? new RadarBeam.Cell(METAL, 0, new double[] {0, 0, 0, 3 / 16.0, 1, 1}, 0, 0) : null;
		assertEquals(10, reach(door, Frame.TEN), 1);
		RadarBeam.Field pane = (x, y, z) -> x == 10 ? new RadarBeam.Cell(RadarBeam.db(RfMaterial.GLASS), 0, new double[] {7 / 16.0, 0, 0, 9 / 16.0, 1, 1}, 0, 0) : null;
		assertEquals(160 * Math.pow(10, -51 / 8.0 / 20), reach(pane, Frame.TEN), 1.5);
		assertEquals(10, reach(wall(RfMaterial.GLASS, 1), Frame.TEN), 1, "a full block of glass is as good as a wall");
	}

	@Test
	void straightUpWorksToo() {
		assertTrue(RadarBeam.sees(CLEAR, 160, Frame.TEN, 0.5, ANTENNA, 0.5, 0.5, 100, 0.5));
		RadarBeam.Field lid = (x, y, z) -> x == 0 && y == 1 && z == 0 ? RadarBeam.Cell.full(STONE) : null;
		assertFalse(RadarBeam.sees(lid, 160, Frame.TEN, 0.5, ANTENNA, 0.5, 0.5, 100, 0.5), "a block on top blinds it");
	}

	@Test
	void onlyWhatsInTheBeamCounts() {
		RadarBeam.Field beside = (x, y, z) -> z != 0 ? RadarBeam.Cell.full(METAL) : null;
		assertEquals(160, reach(beside, Frame.TEN));
	}
}
