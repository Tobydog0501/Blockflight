package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.junit.jupiter.api.Test;

class PropDamageTest {
	private static DroneProfile profile() {
		DroneProfile p = Presets.freestyle5();
		p.batteryEnabled = false;
		p.propWash = 0;
		return p;
	}

	/** A floor at y = 0 and a wall at x = 3. */
	private static final Collider WALLS = new Collider() {
		@Override
		public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
			out.set(d);
			double bottom = c.y - half.y();
			if (d.y < 0 && bottom + d.y < 0) out.y = Math.min(0, -bottom);
			double right = c.x + half.x();
			if (d.x > 0 && right + d.x > 3) out.x = Math.max(0, 3 - right);
			return out;
		}

		@Override
		public boolean inWater(Vector3d c) {
			return false;
		}
	};

	/** A level drone facing -Z (body frame = world frame), moving at vel, stepped until it has hit something. */
	private static DroneState hit(DroneProfile p, Vector3d start, Vector3d vel, boolean upsideDown) {
		DroneState s = new DroneState();
		s.pos.set(start);
		s.vel.set(vel);
		if (upsideDown) {
			s.rot.rotateZ(Math.PI);
		}
		DronePhysics phys = new DronePhysics(5);
		for (int i = 0; i < 500; i++) {
			phys.step(s, new FlightInput(), p, WALLS);
			if (s.impactVelocity.lengthSquared() > 1) {
				break;
			}
		}
		return s;
	}

	@Test
	void aSideHitBreaksThePropsOnThatSide() {
		DroneState s = hit(profile(), new Vector3d(0, 50, 0), new Vector3d(18, 0, 0), false);
		assertTrue(s.propHealth[DroneState.FRONT_RIGHT] < 0.5, "front right " + s.propHealth[DroneState.FRONT_RIGHT]);
		assertTrue(s.propHealth[DroneState.REAR_RIGHT] < 0.5, "rear right " + s.propHealth[DroneState.REAR_RIGHT]);
		assertEquals(1.0, s.propHealth[DroneState.FRONT_LEFT], 1e-9);
		assertEquals(1.0, s.propHealth[DroneState.REAR_LEFT], 1e-9);
	}

	@Test
	void aBellyLandingSparesTheProps() {
		DroneState s = hit(profile(), new Vector3d(0, 2, 0), new Vector3d(0, -15, 0), false);
		assertTrue(s.impactVelocity.y < -10, "it did land hard");
		assertEquals(1.0, s.worstPropHealth(), 1e-9);
	}

	@Test
	void landingUpsideDownHitsAllFour() {
		DroneState s = hit(profile(), new Vector3d(0, 2, 0), new Vector3d(0, -12, 0), true);
		for (int i = 0; i < 4; i++) {
			assertTrue(s.propHealth[i] < 0.9, "prop " + i + " " + s.propHealth[i]);
		}
	}

	@Test
	void softHitsAndOffSettingsDoNothing() {
		assertEquals(1.0, hit(profile(), new Vector3d(0, 50, 0), new Vector3d(5, 0, 0), false).worstPropHealth(), 1e-9);
		DroneProfile off = profile();
		off.propDamage = false;
		assertEquals(1.0, hit(off, new Vector3d(0, 50, 0), new Vector3d(14, 0, 0), false).worstPropHealth(), 1e-9);
		DroneProfile tough = profile();
		tough.invincible = true;
		assertEquals(1.0, hit(tough, new Vector3d(0, 50, 0), new Vector3d(14, 0, 0), false).worstPropHealth(), 1e-9);
	}

	@Test
	void aBrokenPropRollsTheQuadToThatSide() {
		DroneProfile p = profile();
		DroneState s = new DroneState();
		s.pos.set(0, 100, 0);
		s.armed = true;
		s.propHealth[DroneState.FRONT_RIGHT] = 0;
		s.motor = 0.4;
		DronePhysics phys = new DronePhysics(5);
		FlightInput in = new FlightInput().set(0, 0, 0, 0.45);
		for (int i = 0; i < 60; i++) { // 0.12 s: a quarter flip at most
			phys.step(s, in, p, Collider.NONE);
		}
		Vector3d right = s.rot.transform(new Vector3d(1, 0, 0));
		Vector3d fwd = s.forward(new Vector3d());
		assertTrue(right.y < -0.1, "right side drops: " + right.y);
		assertTrue(fwd.y < -0.1, "nose drops: " + fwd.y);
	}

	@Test
	void aChippedPropIsHeldLevelButLosesThrust() {
		DroneProfile p = profile();
		DroneState s = new DroneState();
		s.pos.set(0, 100, 0);
		s.armed = true;
		s.propHealth[DroneState.REAR_LEFT] = 0.7;
		DronePhysics phys = new DronePhysics(5);
		double hover = DronePhysics.hoverMotorFraction(p);
		s.motor = hover;
		FlightInput in = new FlightInput().set(0, 0, 0, (hover - p.idleThrottle) / (1 - p.idleThrottle));
		for (int i = 0; i < 1000; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertTrue(s.up(new Vector3d()).y > 0.95, "still roughly level");
		assertTrue(s.vel.y < -0.5, "sinks at what used to be hover throttle: " + s.vel.y);
	}

	/** Level on the floor, armed, with these props. */
	private static DroneState onTheFloor(DroneProfile p, double... props) {
		DroneState s = new DroneState();
		s.resetAt(0, p.hitboxHeight() / 2, 0, 20);
		System.arraycopy(props, 0, s.propHealth, 0, 4);
		s.armed = true;
		return s;
	}

	/** Steps it for this long. Returns how far it tilted at most (degrees). */
	private static double tilt(DroneState s, FlightInput in, DroneProfile p, double seconds) {
		DronePhysics phys = new DronePhysics(5);
		double most = 0;
		for (int i = 0; i < seconds / DronePhysics.DT; i++) {
			phys.step(s, in, p, WALLS);
			most = Math.max(most, Math.toDegrees(Math.acos(Rates.clamp(s.up(new Vector3d()).y, -1, 1))));
		}
		return most;
	}

	@Test
	void withEveryPropGoneNothingTurnsIt() {
		for (Frame f : Frame.values()) {
			DroneProfile p = f.defaultHardware();
			for (int mode = 0; mode < 4; mode++) {
				FlightInput in = new FlightInput().set(1, -0.8, 1, 1);
				in.turtle = mode == 3;
				in.mode = mode < 3 ? FlightMode.values()[mode] : FlightMode.ACRO;
				String what = f.label + (in.turtle ? " turtle" : " " + in.mode);

				DroneState s = onTheFloor(p, 0, 0, 0, 0);
				Quaterniond before = new Quaterniond(s.rot);
				double y = s.pos.y;
				tilt(s, in, p, 3);
				assertEquals(1, Math.abs(s.rot.dot(before)), 1e-12, what + ": lies still on the ground");
				assertEquals(y, s.pos.y, 1e-6, what + ": doesn't lift off");
				assertTrue(in.turtle || s.motor > 0.9, what + ": but its motors run, " + s.motor);

				// In the air it tumbles on like its twin with the motors off.
				DroneState armed = new DroneState();
				DroneState off = new DroneState();
				for (DroneState d : new DroneState[] {armed, off}) {
					d.resetAt(0, 300, 0, 20);
					d.vel.set(9, 2, -4);
					d.omega.set(5, -2, 8);
					java.util.Arrays.fill(d.propHealth, 0);
				}
				armed.armed = true;
				DronePhysics a = new DronePhysics(6);
				DronePhysics b = new DronePhysics(6);
				for (int i = 0; i < 1000; i++) {
					a.step(armed, in, p, Collider.NONE);
					b.step(off, in, p, Collider.NONE);
				}
				assertEquals(off.rot, armed.rot, what + ": tumbles as if the motors were off");
				assertEquals(off.pos, armed.pos, what + ": and falls like it");
			}
		}
	}

	@Test
	void theStubOfOnePropDoesNotSpinIt() {
		for (double left : new double[] {0.002, 0.02, 0.1}) {
			for (double throttle : new double[] {0, 0.5, 1}) {
				DroneState s = onTheFloor(profile(), left, 0, 0, 0);
				Quaterniond before = new Quaterniond(s.rot);
				tilt(s, new FlightInput().set(0, 0, 0, throttle), profile(), 5);
				assertEquals(1, Math.abs(s.rot.dot(before)), 1e-9, left + " of a prop at throttle " + throttle + ": lies still");
			}
		}
	}

	/** Its weight holds it down: it only tips over once the throttle nearly lifts it, not as soon as it's armed. */
	@Test
	void aBrokenPropTipsItOverWithTheThrottleNotOnArming() {
		for (Frame f : Frame.values()) {
			DroneProfile p = f.defaultHardware();
			for (double[] props : new double[][] {{0, 1, 1, 1}, {0, 0, 1, 1}, {0, 0, 0, 1}, {0.2, 1, 1, 1}}) {
				String what = f.label + " with props " + java.util.Arrays.toString(props);
				DroneState s = onTheFloor(p, props);
				assertTrue(tilt(s, new FlightInput(), p, 5) < 0.1, what + ": lies still at idle");
				double lift = GpsRescue.stickFor(Math.min(1, 1.6 * DronePhysics.hoverMotorFraction(p)), p);
				assertTrue(tilt(s, new FlightInput().set(0, 0, 0, lift), p, 2) > 60, what + ": tips over with the throttle up");
			}
		}
	}

	@Test
	void intactPropsChangeNothing() {
		DroneProfile on = profile();
		DroneProfile off = profile();
		off.propDamage = false;
		DroneState a = new DroneState();
		DroneState b = new DroneState();
		a.pos.set(0, 100, 0);
		b.pos.set(0, 100, 0);
		a.armed = b.armed = true;
		DronePhysics pa = new DronePhysics(9);
		DronePhysics pb = new DronePhysics(9);
		FlightInput in = new FlightInput().set(0.3, -0.2, 0.1, 0.6);
		for (int i = 0; i < 2000; i++) {
			pa.step(a, in, on, Collider.NONE);
			pb.step(b, in, off, Collider.NONE);
		}
		assertEquals(b.pos.x, a.pos.x, 0);
		assertEquals(b.rot.w, a.rot.w, 0);
	}

	@Test
	void bladesBreakOneAfterAnotherAsAPropWearsOut() {
		for (int prop = 0; prop < 4; prop++) {
			for (int blade = 0; blade < 3; blade++) {
				assertEquals(1F, DroneState.bladeLength(1, prop, blade), 1e-6);
				assertEquals(DroneState.BLADE_STUB, DroneState.bladeLength(0, prop, blade), 1e-6, "a broken prop is three stubs");
				float last = 1;
				for (int i = 100; i >= 0; i--) {
					float now = DroneState.bladeLength(i / 100.0, prop, blade);
					assertTrue(now <= last + 1e-6, "never grows back");
					last = now;
				}
			}
			// A small chip takes the tip off one blade only.
			int chipped = 0;
			for (int blade = 0; blade < 3; blade++) {
				if (DroneState.bladeLength(0.9, prop, blade) < 1) chipped++;
			}
			assertEquals(1, chipped, "prop " + prop);
		}
		// The four props don't break the same blade first.
		assertTrue(DroneState.bladeLength(0.9, 0, 0) < 1 && DroneState.bladeLength(0.9, 1, 0) == 1);
	}
}
