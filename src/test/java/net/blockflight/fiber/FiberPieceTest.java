package net.blockflight.fiber;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import net.blockflight.fiber.FiberPiece.Near;
import net.blockflight.fiber.FiberPiece.Point;
import org.junit.jupiter.api.Test;

class FiberPieceTest {
	/** Eight blocks up, over ground at 0, along x, a point every two blocks and every five ticks. */
	private static FiberPiece high() {
		return new FiberPiece(List.of(new Point(0, 8, 0, 0, 0), new Point(2, 8, 0, 0, 5), new Point(4, 8, 0, 0, 10), new Point(6, 8, 0, 0, 15)));
	}

	/** Lies on the ground since long ago. */
	private static double[] lying() {
		return high().now(1e6);
	}

	@Test
	void itSinksToTheGroundAndStaysThere() {
		FiberPiece p = high();
		assertEquals(8, p.now(0)[1], 1e-9);
		// 1.1 blocks a second.
		assertEquals(8 - 1.1, p.now(20)[1], 1e-9);
		assertEquals(8 - 1.1 * 0.75, p.now(20)[4], 1e-9, "the next point was laid a quarter of a second later");
		assertFalse(p.settled(100));
		assertFalse(p.settled(8 / FiberPiece.SINKING + 14));
		assertTrue(p.settled(8 / FiberPiece.SINKING + 15.01));
		for (int i = 0; i < 4; i++) assertEquals(0, lying()[3 * i + 1], 1e-9);
		// A roof holds it up.
		assertEquals(5, new Point(0, 8, 0, 5, 0).height(1e6), 1e-9);
		// One that hasn't been laid yet doesn't sink.
		assertEquals(8, new Point(0, 8, 0, 0, 50).height(20), 1e-9);
	}

	@Test
	void asTextAndBack() {
		Random rnd = new Random(5);
		for (int k = 0; k < 500; k++) {
			FiberPiece p = FiberPiece.NONE;
			int n = 1 + rnd.nextInt(FiberPiece.POINTS);
			for (int i = 0; i < n; i++) {
				double y = Math.round((rnd.nextDouble() * 40 - 20) * 16) / 16.0;
				p = p.with(new Point(rnd.nextInt(256) / 16.0 - 8, y, rnd.nextInt(256) / 16.0 - 8, y - rnd.nextInt(16 * 380) / 16.0, rnd.nextInt(20_000_000)));
			}
			String text = p.write();
			// As it's sent: every letter has to survive that.
			String sent = new String(text.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
			assertEquals(text, sent);
			assertEquals(p.points(), FiberPiece.read(sent).points());
			assertTrue(text.getBytes(StandardCharsets.UTF_8).length <= 3 * 6 * FiberPiece.POINTS, "it's short");
		}
		for (String bad : new String[] {"", "abc", "abcdef", "\uD800\uD800\uD800\uD800\uD800\uD800"}) assertTrue(FiberPiece.read(bad).points().isEmpty(), bad);
	}

	@Test
	void aShotHitsTheThreadAndNotTheAirAroundIt() {
		double[] at = lying();
		// Straight down onto it, a little beside it, too far beside it.
		assertEquals(0.5, FiberPiece.hit(at, 3, 1, 0, 3, -1, 0, 0.12), 1e-9);
		assertEquals(0.5, FiberPiece.hit(at, 3, 1, 0.1, 3, -1, 0.1, 0.12), 1e-9);
		assertEquals(-1, FiberPiece.hit(at, 3, 1, 0.2, 3, -1, 0.2, 0.12));
		// Over it, beyond its end, and one that stops before it.
		assertEquals(-1, FiberPiece.hit(at, 3, 1, -2, 3, 1, 2, 0.12));
		assertEquals(-1, FiberPiece.hit(at, 6.5, 1, 0, 6.5, -1, 0, 0.12));
		assertEquals(-1, FiberPiece.hit(at, 3, 1, 0, 3, 0.5, 0, 0.12));
		// While it hangs in the air it's hit there.
		double[] up = high().now(0);
		assertTrue(FiberPiece.hit(up, 1, 8, -5, 1, 8, 5, 0.12) > 0);
		assertEquals(-1, FiberPiece.hit(up, 1, 0, -5, 1, 0, 5, 0.12));
		// Along it, and with nothing to hit.
		assertTrue(FiberPiece.hit(at, -5, 0, 0, 10, 0, 0, 0.12) >= 0);
		assertEquals(-1, FiberPiece.hit(new double[] {1, 0, 1}, 1, 1, 1, 1, -1, 1, 0.5), "one point is no thread");
	}

	@Test
	void theFirstPlaceThatAShotHits() {
		// A thread that runs away and comes back two blocks further on.
		double[] at = {0, 0, 0, 0, 0, 4, 2, 0, 4, 2, 0, 0};
		double t = FiberPiece.hit(at, 5, 0, 1, -5, 0, 1, 0.1);
		assertEquals(0.3, t, 1e-9);
	}

	@Test
	void theDistanceToAPoint() {
		double[] at = lying();
		Near n = FiberPiece.near(at, 3, 4, 0, 3, 4, 0);
		assertNotNull(n);
		assertEquals(4, n.distance(), 1e-9);
		assertEquals(1.5, n.at(), 1e-9);
		n = FiberPiece.near(at, 9, 0, 4, 9, 0, 4);
		assertNotNull(n);
		assertEquals(5, n.distance(), 1e-9);
		assertEquals(3, n.at(), 1e-9);
		assertNull(FiberPiece.near(new double[0], 0, 0, 0, 0, 0, 0));
	}

	/** Against a lot of tiny steps along both. */
	@Test
	void closestIsClosest() {
		Random rnd = new Random(9);
		for (int k = 0; k < 300; k++) {
			double[] at = new double[6];
			double[] ab = new double[6];
			for (int i = 0; i < 6; i++) {
				at[i] = rnd.nextDouble() * 4;
				ab[i] = rnd.nextDouble() * 4;
			}
			double best = Double.MAX_VALUE;
			for (int s = 0; s <= 200; s++) {
				for (int t = 0; t <= 200; t++) {
					double d = 0;
					for (int c = 0; c < 3; c++) {
						double v = ab[c] + (ab[c + 3] - ab[c]) * s / 200 - at[c] - (at[c + 3] - at[c]) * t / 200;
						d += v * v;
					}
					best = Math.min(best, d);
				}
			}
			Near n = FiberPiece.near(at, ab[0], ab[1], ab[2], ab[3], ab[4], ab[5]);
			assertNotNull(n);
			assertTrue(n.distance() <= Math.sqrt(best) + 1e-9 && n.distance() > Math.sqrt(best) - 0.03, n.distance() + " instead of " + Math.sqrt(best));
		}
	}

	@Test
	void aCutLeavesBothEnds() {
		List<FiberPiece> two = high().cut(1.5, 0.4);
		double[] left = two.get(0).now(1e6);
		double[] right = two.get(1).now(1e6);
		assertEquals(3, two.get(0).points().size());
		assertEquals(3, two.get(1).points().size());
		assertEquals(2.8, left[6], 1e-9);
		assertEquals(3.2, right[0], 1e-9);
		assertEquals(6, right[6], 1e-9);
		// Near a point there's nothing left of that side's stretch.
		two = high().cut(1.95, 0.4);
		assertEquals(3, two.get(0).points().size());
		assertEquals(2, two.get(1).points().size(), "from the third point on");
		// At its very ends one side is gone.
		assertTrue(high().cut(0, 0.4).get(0).points().isEmpty());
		assertEquals(4, high().cut(0, 0.4).get(1).points().size());
		assertTrue(high().cut(3, 0.4).get(1).points().isEmpty());
		assertEquals(4, high().cut(3, 0.4).get(0).points().size());
		// It can't be hit in the gap.
		assertEquals(-1, FiberPiece.hit(left, 3, 1, 0, 3, -1, 0, 0.12));
		assertEquals(-1, FiberPiece.hit(right, 3, 1, 0, 3, -1, 0, 0.12));
	}

	@Test
	void pointsAlongAFlight() {
		assertTrue(FiberPiece.places(0, 0, 0, 1.9, 0, 0).isEmpty(), "not far enough for a point yet");
		assertEquals(1, FiberPiece.places(0, 0, 0, 2, 0, 0).size());
		List<double[]> p = FiberPiece.places(1, 5, 1, 1, 5, 8.5);
		assertEquals(3, p.size());
		assertEquals(3, p.get(0)[2], 1e-9);
		assertEquals(7, p.get(2)[2], 1e-9);
		assertEquals(5, p.get(2)[1], 1e-9);
	}
}
