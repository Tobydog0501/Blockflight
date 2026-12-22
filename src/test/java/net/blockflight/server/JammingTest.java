package net.blockflight.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JammingTest {
	@Test
	void jammerBlockIsFullInsideHalfItsRadiusAndFadesOut() {
		assertEquals(1, Jamming.blockStrength(0, 48), 1e-9);
		assertEquals(1, Jamming.blockStrength(24, 48), 1e-9);
		double mid = Jamming.blockStrength(36, 48);
		assertTrue(mid > 0.3 && mid < 0.7, "halfway through the fade: " + mid);
		assertEquals(0, Jamming.blockStrength(48, 48), 1e-9);
		assertEquals(0, Jamming.blockStrength(100, 48), 1e-9);
	}

	@Test
	void blocksInTheWayShortenAJammersReach() {
		// Stone between x = 5 and 15, a block of iron at x = 20..21 above y = 10, the jammer at x = 0.
		net.blockflight.physics.SignalPaths.Field field = (x, y, z, vtx) -> x >= 5 && x < 15 ? vtx.blockLoss(0.035, 0)
			: x == 20 && y >= 10 ? vtx.blockLoss(0, 1) : 0;
		assertEquals(1, Jamming.reach(field, 0.5, 0.5, 0.5, 4.5, 0.5, 0.5), 1e-9, "nothing in the way");
		double behindStone = Jamming.reach(field, 0.5, 0.5, 0.5, 19.5, 0.5, 0.5);
		assertEquals(0.65, behindStone, 1e-9, "ten blocks of stone take 35 %");
		assertEquals(0, Jamming.reach(field, 0.5, 12.5, 0.5, 30.5, 12.5, 0.5), 1e-9, "metal takes all of it");
		// 19 blocks away: fully jammed in the open, only partly behind the stone.
		assertEquals(1, Jamming.blockStrength(19, 48), 1e-9);
		double jam = Jamming.blockStrength(19, 48 * behindStone);
		assertTrue(jam > 0.5 && jam < 0.99, "behind the stone: " + jam);
		assertEquals(0, Jamming.blockStrength(32, 48 * behindStone), 1e-9, "and nothing past 31 blocks");
		assertEquals(0, Jamming.blockStrength(0, 0), 1e-9, "no reach, no jamming, however close");
		assertEquals(0, Jamming.handheldStrength(0, 0, 0, 20), 1e-9);
	}

	@Test
	void handheldJamsAConeInFront() {
		assertEquals(1, Jamming.handheldStrength(10, 64, 0, 20), 1e-9);
		assertEquals(1, Jamming.handheldStrength(38, 64, 10, 20), 1e-9);
		assertEquals(0, Jamming.handheldStrength(10, 64, 25, 20), 1e-9);
		assertEquals(0, Jamming.handheldStrength(64, 64, 0, 20), 1e-9);
		double edge = Jamming.handheldStrength(10, 64, 15, 20);
		assertTrue(edge > 0 && edge < 1, "fades towards the edge of the cone: " + edge);
		// Further away or further off-axis never jams harder.
		double last = 1;
		for (double d = 0; d <= 64; d += 4) {
			double j = Jamming.handheldStrength(d, 64, 5, 20);
			assertTrue(j <= last + 1e-12);
			last = j;
		}
	}
}
