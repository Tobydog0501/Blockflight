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
