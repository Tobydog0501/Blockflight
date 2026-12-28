package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DirectionFindingTest {
	private static final double RANGE = 200;

	private static double ahead(double distance) {
		return DirectionFinding.loudness(distance, 1, 0, RANGE);
	}

	@Test
	void theAntennaHearsBestStraightAhead() {
		assertEquals(0, DirectionFinding.pattern(0), 1e-9);
		assertEquals(-3, DirectionFinding.pattern(30), 1e-9);
		assertEquals(-10, DirectionFinding.pattern(60), 1e-9);
		assertEquals(-20, DirectionFinding.pattern(90), 1e-9);
		assertEquals(-15, DirectionFinding.pattern(180), 1e-9);
		assertEquals(DirectionFinding.pattern(47), DirectionFinding.pattern(-47));
		// The better you point at it the louder it is, without a jump anywhere.
		for (double a = 0; a < 90; a += 0.5) {
			double drop = DirectionFinding.pattern(a) - DirectionFinding.pattern(a + 0.5);
			assertTrue(drop > 0 && drop < 0.2, a + " degrees: " + drop);
		}
		// From behind it's still far from as loud as from ahead.
		for (double a = 90; a <= 180; a++) assertTrue(DirectionFinding.pattern(a) <= -15, a + " degrees");
		assertEquals(-15, DirectionFinding.pattern(400));
	}

	@Test
	void fartherAwayIsQuieter() {
		assertEquals(0, ahead(RANGE), 1e-9, "at the end of its range it can just be heard");
		assertEquals(6.02, ahead(100), 0.01, "6 dB for half the way");
		assertEquals(12.04, ahead(50), 0.01);
		assertTrue(ahead(250) < 0, "not beyond");
		assertEquals(ahead(DirectionFinding.NEAR), ahead(1), "right next to it, it gets no louder");
		assertTrue(ahead(0) > 30 && ahead(0) < DirectionFinding.FULL, "which is nearly the end of the scale: " + ahead(0));
	}

	@Test
	void blocksWeakenIt() {
		double open = ahead(50);
		// Ten blocks of stone take a third of a jammer's reach.
		double stone = DirectionFinding.loudness(50, 1 - 10 * RfMaterial.STONE.loss, 0, RANGE);
		assertTrue(stone < open - 3 && stone > open - 5, "ten blocks of stone: " + open + " -> " + stone);
		assertEquals(0, DirectionFinding.loudness(5, 0, 0, RANGE), "metal stops it");
		assertTrue(DirectionFinding.loudness(150, 0.65, 0, RANGE) < 0, "far away, ten blocks of stone are too much");
	}

	@Test
	void aServerCanSwitchItOff() {
		assertEquals(0, DirectionFinding.loudness(1, 1, 0, 0));
	}

	@Test
	void itFluttersALittle() {
		double most = 0;
		double least = 0;
		double step = 0;
		for (int tick = 0; tick < 4000; tick++) {
			double f = DirectionFinding.flutter(tick, 7);
			most = Math.max(most, f);
			least = Math.min(least, f);
			step = Math.max(step, Math.abs(f - DirectionFinding.flutter(tick + 1, 7)));
		}
		assertTrue(most > 0.6 && most <= DirectionFinding.FLUTTER && least < -0.6 && least >= -DirectionFinding.FLUTTER, least + " to " + most);
		assertTrue(step < 0.3, "smoothly: " + step);
	}

	@Test
	void anglesBetweenDirections() {
		assertEquals(0, DirectionFinding.angle(0, 0, -1, 0, 0, -30), 1e-6);
		assertEquals(90, DirectionFinding.angle(0, 0, -1, 5, 0, 0), 1e-6);
		assertEquals(180, DirectionFinding.angle(1, 1, 1, -2, -2, -2), 1e-4);
		assertEquals(45, DirectionFinding.angle(0, 0, -1, 0, 3, -3), 1e-6);
		assertEquals(0, DirectionFinding.angle(0, 0, 0, 1, 0, 0), "nowhere is nowhere else");
	}
}
