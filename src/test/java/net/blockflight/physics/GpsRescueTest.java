package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.junit.jupiter.api.Test;

class GpsRescueTest {
	/** Flat ground at y = 0. */
	private static final Collider GROUND = new Collider() {
		@Override
		public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
			out.set(d);
			double bottom = c.y - half.y();
			if (d.y < 0 && bottom + d.y < 0) out.y = Math.min(0, -bottom);
			return out;
		}

		@Override
		public boolean inWater(Vector3d c) {
			return false;
		}
	};

	private record Result(DroneState state, double seconds, int crashes, double maxSpeed) {
	}

	private static Result rescue(DroneProfile p, Vector3d start, Vector3d vel, float yaw, Vector3d wind, double charge) {
		DroneState s = new DroneState();
		s.resetAt(start.x, start.y, start.z, yaw);
		s.vel.set(vel);
		s.armed = true;
		Battery.setCharge(s, charge);
		s.motor = DronePhysics.hoverMotorFraction(p);
		Vector3d home = new Vector3d(0, 0.1, 0);
		GpsRescue rescue = new GpsRescue();
		rescue.start(s, home, home.y + 30);
		DronePhysics phys = new DronePhysics(11);
		FlightInput in = new FlightInput();
		in.wind.set(wind);
		in.turbulence = Wind.turbulence(wind, 0.5);
		int crashes = 0;
		double maxSpeed = 0;
		int i = 0;
		for (; i < 500 * 180 && rescue.phase() != GpsRescue.Phase.LANDED; i++) {
			rescue.control(s, p, in, DronePhysics.DT);
			DronePhysics.Event ev = phys.step(s, in, p, GROUND);
			if (ev == DronePhysics.Event.CRASH) crashes++;
			maxSpeed = Math.max(maxSpeed, Math.hypot(s.vel.x, s.vel.z));
		}
		return new Result(s, i * DronePhysics.DT, crashes, maxSpeed);
	}

	private static void assertLandedHome(Result r, String what) {
		DroneState s = r.state;
		double dist = Math.hypot(s.pos.x, s.pos.z);
		assertTrue(r.seconds < 180, what + ": landed in time (" + r.seconds + " s)");
		assertTrue(dist < 3, what + ": landed " + dist + " m from home");
		assertTrue(s.pos.y < 0.5, what + ": on the ground, y " + s.pos.y);
		assertEquals(0, r.crashes, what + ": never crashed");
		assertTrue(s.up(new Vector3d()).y > 0.9, what + ": right way up");
		assertEquals(1.0, s.worstPropHealth(), 1e-9, what + ": props intact (soft landing)");
	}

	private static DroneProfile profile() {
		DroneProfile p = Presets.freestyle5();
		p.propWash = 0.3;
		return p;
	}

	@Test
	void fliesHomeFromFarAway() {
		Result r = rescue(profile(), new Vector3d(90, 15, 40), new Vector3d(12, 0, 5), 90, new Vector3d(), 0.8);
		assertLandedHome(r, "far");
		assertTrue(r.maxSpeed > 8, "actually flew home at speed: " + r.maxSpeed);
	}

	@Test
	void fliesHomeAgainstTheWindOnATiredPack() {
		Result r = rescue(profile(), new Vector3d(-70, 6, -50), new Vector3d(), 200, new Vector3d(6, 0.3, 2), 0.35);
		assertLandedHome(r, "windy");
	}

	@Test
	void landsInPlaceWhenAlreadyClose() {
		Result r = rescue(profile(), new Vector3d(4, 8, -3), new Vector3d(0, -2, 0), 0, new Vector3d(), 1.0);
		DroneState s = r.state;
		assertTrue(Math.hypot(s.pos.x - 4, s.pos.z + 3) < 3, "landed where it was");
		assertEquals(0, r.crashes);
		assertTrue(r.seconds < 30);
	}

	@Test
	void worksForOtherQuads() {
		for (DroneProfile p : Presets.all()) {
			Result r = rescue(p, new Vector3d(60, 10, -60), new Vector3d(0, 0, 0), 45, new Vector3d(2, 0, 0), 0.9);
			assertLandedHome(r, p.name);
		}
	}

	@Test
	void climbsBeforeHeadingHome() {
		DroneProfile p = profile();
		DroneState s = new DroneState();
		s.resetAt(80, 5, 0, 0);
		s.armed = true;
		s.motor = DronePhysics.hoverMotorFraction(p);
		GpsRescue rescue = new GpsRescue();
		rescue.start(s, new Vector3d(0, 0.1, 0), 30);
		assertEquals(GpsRescue.Phase.CLIMB, rescue.phase());
		DronePhysics phys = new DronePhysics(1);
		FlightInput in = new FlightInput();
		while (rescue.phase() == GpsRescue.Phase.CLIMB) {
			rescue.control(s, p, in, DronePhysics.DT);
			phys.step(s, in, p, GROUND);
		}
		assertTrue(s.pos.y > 27, "climbed to " + s.pos.y);
		assertTrue(Math.abs(s.pos.x - 80) < 3, "without wandering off: x " + s.pos.x);
	}

	@Test
	void stickForInvertsTheThrottleCurve() {
		DroneProfile p = profile();
		p.throttleExpo = 0.4;
		p.throttleMid = 0.35;
		for (double stick = 0.05; stick < 1; stick += 0.1) {
			double motor = ThrottleCurve.motorCommand(stick, p);
			assertEquals(stick, GpsRescue.stickFor(motor, p), 1e-4);
		}
	}
}
