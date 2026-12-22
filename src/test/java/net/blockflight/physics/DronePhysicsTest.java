package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.junit.jupiter.api.Test;

import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;

class DronePhysicsTest {
	private static DroneProfile calm() {
		DroneProfile p = new DroneProfile();
		p.propWash = 0;
		p.idleThrottle = 0;
		p.throttleMid = 0.5;
		p.throttleExpo = 0;
		p.batteryEnabled = false;
		p.propDamage = false;
		return p;
	}

	/** Stick throttle that gives a given motor command when idle=0 and the curve is linear. */
	private static double stickFor(double motor) {
		return motor;
	}

	@Test
	void hoversAtHoverThrottle() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		double hover = DronePhysics.hoverMotorFraction(p);
		s.motor = hover;
		FlightInput in = new FlightInput().set(0, 0, 0, stickFor(hover));
		for (int i = 0; i < 500 * 3; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertEquals(0, s.vel.y, 0.05, "vertical speed after 3 s at hover throttle");
		assertEquals(100, s.pos.y, 0.1);
	}

	@Test
	void fallsWhenDisarmedAndReachesTerminalVelocity() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 1000, 0, 0);
		FlightInput in = new FlightInput();
		for (int i = 0; i < 500 * 30; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertTrue(s.vel.y < -5, "should be falling");
		// Terminal velocity through the props: m g = k * topDrag * v^2
		double vt = Math.sqrt(p.massKg() * p.gravity / (p.airFriction * DronePhysics.DRAG_SCALE * p.topDrag));
		assertEquals(-vt, s.vel.y, 0.5);
	}

	@Test
	void fullRollReturnsToLevel() {
		DroneProfile p = calm();
		p.angularResponseMs = 1; // effectively instant
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		Quaterniond start = new Quaterniond(s.rot);
		// Full right roll at 666.7 deg/s for 360 degrees.
		FlightInput in = new FlightInput().set(1, 0, 0, 0);
		double rate = Rates.rate(p.rateType, p.rollRates, 1.0);
		int steps = (int) Math.round(360.0 / rate / DronePhysics.DT);
		for (int i = 0; i < steps; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		Vector3d up = s.up(new Vector3d());
		assertTrue(up.y > 0.98, "upright again after a full roll, up=" + up);
		Quaterniond diff = new Quaterniond(start).conjugate().mul(s.rot);
		double angle = 2 * Math.acos(Math.min(1, Math.abs(diff.w))); // q and -q are the same rotation
		assertTrue(angle < Math.toRadians(8), "attitude error " + Math.toDegrees(angle));
	}

	@Test
	void rollRightTiltsRightWingDown() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		FlightInput in = new FlightInput().set(1, 0, 0, 0.3);
		for (int i = 0; i < 40; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		Vector3d right = s.rot.transform(new Vector3d(1, 0, 0));
		assertTrue(right.y < -0.1, "right side should drop, right=" + right);
	}

	@Test
	void pitchForwardTiltsNoseDownAndAccelerates() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 180); // facing north (-Z)
		s.armed = true;
		FlightInput in = new FlightInput().set(0, 1, 0, 0.5);
		for (int i = 0; i < 60; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		Vector3d fwd = s.forward(new Vector3d());
		assertTrue(fwd.y < -0.1, "nose should drop, fwd=" + fwd);
		in.set(0, 0, 0, 0.6);
		for (int i = 0; i < 500; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertTrue(s.vel.z < -2, "should fly north, vel=" + s.vel);
	}

	@Test
	void yawRightTurnsClockwiseFromAbove() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		float yaw0 = s.yawDegrees();
		FlightInput in = new FlightInput().set(0, 0, 0.5, DronePhysics.hoverMotorFraction(p));
		for (int i = 0; i < 50; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		// Minecraft yaw increases when turning right (clockwise seen from above).
		assertTrue(s.yawDegrees() > yaw0 + 5, "yaw " + yaw0 + " -> " + s.yawDegrees());
	}

	@Test
	void landsOnFloorAndCrashesWhenFast() {
		DroneProfile p = calm();
		Collider floor = new Collider() {
			@Override
			public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
				out.set(d);
				double bottom = c.y - half.y();
				if (bottom + d.y < 0) out.y = -bottom;
				return out;
			}

			@Override
			public boolean inWater(Vector3d c) {
				return false;
			}
		};
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 0.5, 0, 0);
		s.armed = true;
		s.vel.set(0, -20, 0);
		DronePhysics.Event ev = DronePhysics.Event.NONE;
		for (int i = 0; i < 100 && ev == DronePhysics.Event.NONE; i++) {
			ev = phys.step(s, new FlightInput(), p, floor);
		}
		assertEquals(DronePhysics.Event.CRASH, ev);
		assertTrue(s.pos.y - p.hitboxHeight() / 2 >= -1e-6, "must not tunnel through the floor");

		// A gentle landing does not crash.
		DroneState g = new DroneState();
		g.resetAt(0, 0.3, 0, 0);
		g.armed = true;
		g.vel.set(0, -2, 0);
		for (int i = 0; i < 500; i++) {
			assertEquals(DronePhysics.Event.NONE, phys.step(g, new FlightInput(), p, floor));
		}
		assertTrue(g.onGround);
	}

	@Test
	void kamikazePayloadIsHeavier() {
		DroneProfile base = calm();
		double grams = Warhead.of(WarheadType.HE, 3).grams();
		DroneProfile loaded = base.withPayload(grams);
		assertTrue(Presets.freestyle5().withPayload(grams).massGrams > 1000,
			"a 5\" with a 3-TNT warhead must weigh over 1 kg");
		assertEquals(650, base.massGrams, 1e-9, "the flown profile itself is unchanged");
		assertEquals(28, base.angularResponseMs, 1e-9);
		assertTrue(loaded.angularResponseMs > base.angularResponseMs, "extra inertia slows rotation");
		assertTrue(DronePhysics.hoverMotorFraction(loaded) > DronePhysics.hoverMotorFraction(base) + 0.1);

		// At the unloaded hover throttle the loaded quad sinks.
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		double hover = DronePhysics.hoverMotorFraction(base);
		s.motor = hover;
		FlightInput in = new FlightInput().set(0, 0, 0, stickFor(hover));
		for (int i = 0; i < 500; i++) {
			phys.step(s, in, loaded, Collider.NONE);
		}
		assertTrue(s.vel.y < -1, "should sink with the payload, vy=" + s.vel.y);
	}

	@Test
	void angleModeSelfLevels() {
		DroneProfile p = calm();
		DronePhysics phys = new DronePhysics();
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		s.rot.rotateZ(Math.toRadians(40));
		FlightInput in = new FlightInput().set(0, 0, 0, DronePhysics.hoverMotorFraction(p));
		in.mode = FlightMode.ANGLE;
		for (int i = 0; i < 500; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertTrue(s.up(new Vector3d()).y > 0.995);
	}
}
