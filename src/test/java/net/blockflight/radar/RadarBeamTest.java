package net.blockflight.radar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.blockflight.physics.Frame;
import net.blockflight.physics.RfMaterial;
import org.junit.jupiter.api.Test;

/** What a radar gets an echo from ({@link RadarBeam}): distance, drone size, and what's in the way. */
class RadarBeamTest {
	private static final RadarBeam.Field CLEAR = (x, y, z) -> 0;

	/** Something {@code thick} blocks thick across the way, 10 blocks east of the radar. */
	private static RadarBeam.Field wall(RfMaterial m, int thick) {
		return (x, y, z) -> x >= 10 && x < 10 + thick ? RadarBeam.db(m) : 0;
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

	@Test
	void aThinPaneOnlyShortensTheRange() {
		RadarBeam.Field pane = (x, y, z) -> x == 10 ? RadarBeam.db(RfMaterial.GLASS) / 8 : 0;
		int reach = reach(pane, Frame.TEN);
		assertTrue(reach > 60 && reach < 90, "through a pane: " + reach);
		assertEquals(10, reach(wall(RfMaterial.GLASS, 1), Frame.TEN), 1, "a full block of glass is as good as a wall");
	}

	@Test
	void onlyWhatsOnTheLineCounts() {
		RadarBeam.Field beside = (x, y, z) -> z != 0 ? RadarBeam.db(RfMaterial.METAL) : 0;
		assertEquals(160, reach(beside, Frame.TEN));
	}
}
