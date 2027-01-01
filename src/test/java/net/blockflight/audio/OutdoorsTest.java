package net.blockflight.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** How a drone's sound gets to somebody: by distance, from behind, and from behind a wall. */
class OutdoorsTest {
	private static Outdoors at(double distance, double ahead, double covered) {
		Outdoors o = new Outdoors();
		o.tick(distance, ahead, covered);
		return o;
	}

	private static double db(double factor) {
		return 20 * Math.log10(factor);
	}

	@Test
	void fallsOffFastEnoughToTellNearFromFar() {
		assertEquals(0, db(at(0, 1, 0).loud()), 1e-9, "as loud as ever up close");
		assertTrue(db(at(2, 1, 0).loud()) > -1.1);
		// A 5" is silent at 64 blocks: that used to be all there was.
		double near = db(at(5, 1, 0).loud() * (1 - 5 / 64.0));
		double far = db(at(30, 1, 0).loud() * (1 - 30 / 64.0));
		assertEquals(-14.7, far, 0.1);
		assertTrue(near - far > 11, "30 blocks away against 5: " + (near - far) + " dB");
		double last = 1;
		for (int d = 1; d < 120; d++) {
			double now = at(d, 1, 0).loud();
			assertTrue(now < last);
			last = now;
		}
	}

	@Test
	void dullerFromBehind() {
		Outdoors front = at(10, 1, 0);
		Outdoors side = at(10, 0, 0);
		Outdoors back = at(10, -1, 0);
		assertEquals(1, front.treble(), 1e-9);
		assertTrue(side.treble() < 0.6 && side.treble() > 0.5, "to the side: " + side.treble());
		assertTrue(db(back.treble()) < -20, "behind: " + db(back.treble()) + " dB");
		assertEquals(-1.9, db(back.loud() / front.loud()), 0.1, "and a little quieter");
		assertTrue(at(10, Math.cos(Math.toRadians(40)), 0).treble() > 0.95, "looking past it by 40 degrees changes next to nothing");
	}

	@Test
	void quieterAndDullerBehindAWall() {
		Outdoors open = at(10, 1, 0);
		Outdoors edge = at(10, 1, 0.4);
		Outdoors wall = at(10, 1, 1);
		assertTrue(db(wall.loud() / open.loud()) < -5 && db(wall.treble()) < -18);
		assertTrue(edge.loud() < open.loud() && edge.loud() > wall.loud() && edge.treble() > wall.treble());
	}

	@Test
	void neverJumps() {
		Outdoors o = at(20, 1, 0);
		double loud = o.loud();
		double treble = o.treble();
		for (int i = 0; i < 20; i++) {
			o.tick(20, -1, 1);
			assertTrue(Math.abs(o.treble() - treble) < 0.35 && Math.abs(db(o.loud() / loud)) < 2, "tick " + i);
			loud = o.loud();
			treble = o.treble();
		}
		assertEquals(at(20, -1, 1).loud(), loud, 1e-3);
		assertEquals(at(20, -1, 1).treble(), treble, 1e-3);
	}

	@Test
	void earsKnowWhatsAhead() {
		Ears north = new Ears(0, 0, 0, 1, 0, 0);
		assertEquals(1, north.ahead(0, 0, -10), 1e-9);
		assertEquals(-1, north.ahead(0, 0, 10), 1e-9);
		assertEquals(0, north.ahead(10, 0, 0), 1e-9);
		assertEquals(0, north.ahead(0, 10, 0), 1e-9);
		assertEquals(1, north.side(10, 0, 0), 1e-9);
		// Looking straight up at it.
		assertEquals(1, new Ears(0, 0, 0, 1, 0, 0, 0, 1, 0).ahead(0, 10, 0), 1e-9);
	}
}
