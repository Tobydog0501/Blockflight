package net.blockflight.radar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A radar that's carried around: what it has plotted stays where it was. */
class MovingRadarTest {
	@Test
	void plotsStayWhereTheDroneWas() {
		RadarTracks tracks = new RadarTracks();
		UUID drone = new UUID(1, 2);
		// The drone hangs at 30, 10; whoever carries the radar walks past below it from -20 to 80.
		int seen = 0;
		for (int t = 0; t < 400; t++) {
			double x = -20 + t * 0.25;
			tracks.update(t, List.of(new RadarTracks.Echo(drone, 30, 8, 10, false)), 3, 20, x, 0);
			for (RadarTracks.Contact c : tracks.contacts()) {
				assertEquals(30, c.dx(), 1e-4);
				assertEquals(10, c.dz(), 1e-4);
				seen++;
			}
		}
		assertTrue(seen > 340, "plotted from the first turn after a second on: " + seen);
		assertTrue(tracks.hostile());
	}

	/** The beam turns around the radar where that is now, not around where it was taken out. */
	@Test
	void theBeamTurnsAroundWhoeverCarriesIt() {
		RadarTracks tracks = new RadarTracks();
		UUID drone = new UUID(1, 2);
		// It's north of the point everything counts from, and east of the radar: the beam is there a quarter of a turn after north.
		int first = -1;
		for (int t = 40; t < 80 && first < 0; t++) {
			tracks.update(t, List.of(new RadarTracks.Echo(drone, 0, 8, -40, true)), 3, 0, -50, -40);
			if (!tracks.contacts().isEmpty()) first = t % RadarTracks.SWEEP_TICKS;
		}
		assertEquals(5, first);
		assertTrue(!tracks.hostile());
	}
}
