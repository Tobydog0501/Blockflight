package net.blockflight.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.blockflight.npc.FlightPath.Moment;
import net.blockflight.npc.FlightPath.Stop;
import net.blockflight.npc.FlightPath.Style;
import net.blockflight.physics.DroneState;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class FlightPathTest {
	private static final Vector3d HOME = new Vector3d(0.5, 64.06, 0.5);
	private static final Routes.Ground FLAT = (x, z) -> 64;
	/** A hill of 25 blocks between home and the circle. */
	private static final Routes.Ground HILL = (x, z) -> 64 + (int) Math.max(0, 25 - Math.hypot(x - 30, z));

	private static FlightPath scout(Routes.Ground ground) {
		return Routes.scouting(HOME, 60, 5, 22, 22, 9, 150, true, ground);
	}

	/** What holds for every way: it's flown without a jump, never through the ground, and not faster than allowed. */
	private static void sound(FlightPath p, Routes.Ground ground, double fastest, String what) {
		Moment last = p.at(0);
		for (double t = 0.05; t <= p.duration() - 0.4; t += 0.05) {
			Moment m = p.at(t);
			assertTrue(m.pos().distance(last.pos()) <= fastest * 0.05 + 1e-6, what + " jumps at " + t);
			assertTrue(m.vel().length() <= fastest + 0.01, what + " is too fast at " + t + ": " + m.vel().length());
			assertTrue(m.pos().y() >= ground.top((int) Math.floor(m.pos().x()), (int) Math.floor(m.pos().z())), what + " is in the ground at " + t + ": " + m.pos());
			last = m;
		}
	}

	@Test
	void itBeginsAndEndsWhereItShould() {
		FlightPath p = new FlightPath(new Vector3d(1, 2, 3), 0, List.of(new Stop(1, 12, 3, 6), new Stop(41, 12, 3, 10)), true, Style.CALM);
		assertEquals(0, p.at(0).pos().distance(1, 2, 3), 1e-9);
		assertEquals(0, p.end().distance(new Vector3d(41, 12, 3)), 1e-9);
		assertEquals(0, p.at(p.duration() + 5).pos().distance(41, 12, 3), 1e-9, "after that it stays there");
		assertEquals(0, p.at(p.duration()).vel().length(), 0.35, "and comes to a halt");
		// 50 blocks, up to speed and down again.
		assertTrue(p.duration() > 7 && p.duration() < 12, p.duration() + " s");
	}

	@Test
	void aScoutCirclesAndComesHome() {
		FlightPath p = scout(FLAT);
		sound(p, FLAT, 9, "the scout");
		assertTrue(p.duration() > 150 && p.duration() < 185, p.duration() + " s");
		assertEquals(0, p.end().distance(HOME), 1e-9, "it lands where it set off");
		int around = 0;
		for (double t = 20; t < 150; t += 0.5) {
			Moment m = p.at(t);
			double r = Math.hypot(m.pos().x() - 60, m.pos().z() - 5);
			assertEquals(22, r, 1.5, "on its circle at " + t);
			assertEquals(86, m.pos().y(), 0.5, "22 blocks up at " + t);
			if (m.pos().x() > 78) around++;
		}
		assertTrue(around > 20, "all the way round");
	}

	@Test
	void hillsAreFlownOver() {
		sound(scout(HILL), HILL, 9, "the scout");
		sound(Routes.toSpot(HOME, new Vector3d(60, 64.5, 5), 17, HILL), HILL, 17, "to the spot");
		sound(Routes.back(new Vector3d(60, 86, 27), new Vector3d(9, 0, 0), HOME, 9, HILL), HILL, 9, "back");
		// A tower right under the circle.
		Routes.Ground tower = (x, z) -> x > 78 && x < 86 && z > 0 && z < 10 ? 110 : 64;
		sound(scout(tower), tower, 9, "over a tower");
	}

	/** Something tall right beside the circle, on the way there: it stays above that, and goes down to its height on the circle itself. */
	@Test
	void itGoesDownOnlyOnItsCircle() {
		Routes.Ground tower = (x, z) -> x > 31 && x < 36 && z > -4 && z < 10 ? 110 : 64;
		FlightPath p = scout(tower);
		sound(p, tower, 9, "past a tower");
		double lowest = 1e9;
		for (double t = 60; t < 75; t += 0.5) lowest = Math.min(lowest, p.at(t).pos().y());
		assertEquals(86, lowest, 0.5, "and then it's as low as ever");
	}

	@Test
	void toASpotItGoesDownInAStraightLine() {
		Vector3d spot = new Vector3d(60, 64.5, 5);
		FlightPath p = Routes.toSpot(HOME, spot, 17, FLAT);
		sound(p, FLAT, 17, "to the spot");
		double closest = 1e9;
		for (double t = 0; t <= p.duration(); t += 0.01) closest = Math.min(closest, p.at(t).pos().distance(spot));
		assertTrue(closest < 0.2, "right through the spot: " + closest);
		assertTrue(p.end().y() < 64, "it doesn't stop above the ground");
		assertTrue(p.at(p.duration() - 0.2).vel().length() > 10, "and isn't slow there");
		assertTrue(p.duration() > 5 && p.duration() < 11, "60 blocks take " + p.duration() + " s");
		// The same way each time: nothing about it depends on what happens later.
		FlightPath again = Routes.toSpot(HOME, spot, 17, FLAT);
		for (double t = 0; t < p.duration(); t += 0.7) assertEquals(p.at(t).pos(), again.at(t).pos());
	}

	@Test
	void aSpotNextToItIsNoTrouble() {
		for (double x = 1; x < 20; x += 1.5) {
			FlightPath p = Routes.toSpot(HOME, new Vector3d(x, 64.5, 0.5), 17, FLAT);
			sound(p, FLAT, 17, x + " blocks away");
			assertTrue(p.end().y() < 64.1, "it gets down there");
		}
	}

	@Test
	void backHomeFromTheAir() {
		FlightPath p = Routes.back(new Vector3d(60, 86, 27), new Vector3d(9, 0, 0), HOME, 9, FLAT);
		sound(p, FLAT, 9, "back");
		assertEquals(0, p.end().distance(HOME), 1e-9);
		assertTrue(p.at(0.1).vel().x() > 5, "it goes on in its direction at first: " + p.at(0.1).vel());
	}

	@Test
	void itLeansAsAQuadDoes() {
		// Hovering: level, its nose where it should be.
		Quaterniond q = FlightPath.attitude(new Vector3d(), new Vector3d(), 90);
		assertEquals(90, DroneState.yawDegrees(q), 1e-4);
		assertEquals(1, q.transform(new Vector3d(0, 1, 0)).y, 1e-9);
		// Flying on at an even speed it leans forward, more the faster it is.
		double slow = lean(new Vector3d(0, 0, 5), new Vector3d());
		double fast = lean(new Vector3d(0, 0, 16), new Vector3d());
		assertTrue(slow > 5 && slow < 12 && fast > 20 && fast < 30, slow + ", " + fast);
		Vector3d up = FlightPath.attitude(new Vector3d(0, 0, 16), new Vector3d(), 0).transform(new Vector3d(0, 1, 0));
		assertTrue(up.z > 0.3 && Math.abs(up.x) < 1e-9, "forward: " + up);
		// In a bend it leans into it, and never onto its back.
		up = FlightPath.attitude(new Vector3d(0, 0, 9), new Vector3d(4, 0, 0), 0).transform(new Vector3d(0, 1, 0));
		assertTrue(up.x > 0.3, "into the bend: " + up);
		assertTrue(lean(new Vector3d(60, 0, 0), new Vector3d(40, -30, 0)) <= 50.01);
	}

	private static double lean(Vector3d vel, Vector3d acc) {
		return Math.toDegrees(Math.acos(FlightPath.attitude(vel, acc, 0).transform(new Vector3d(0, 1, 0)).y));
	}
}
