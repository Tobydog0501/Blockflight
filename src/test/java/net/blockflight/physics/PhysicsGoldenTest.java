package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.Arrays;
import java.util.Locale;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/**
 * Pins the flight model's exact numbers. Each scenario runs a seeded {@link DronePhysics} through every branch of
 * {@link DronePhysics#step} (acro, angle, horizon, turtle, prop wash, tumbling, bounces, wall hits, settling, water,
 * crashes, profile edits mid-flight) and compares a fingerprint of the trajectory with values recorded from the
 * original implementation. Optimizations of the step must not change them.
 */
class PhysicsGoldenTest {
	private static final double[][] GOLDEN = {
		{-59.67470246763421, 97.77574404554882, 14.758683174835719, -2.4253811523104565, -5.076310394817804, 22.208438313528053, 0.2599929214975783, 0.7716946469575151, 0.43141348939869717, 0.3882955752942731, 0.003547248539297026, 2.0265022800891537E-4, -0.00398255890174363, 0.5249999999999995, 0.0, 0.0, 0.0, 0.0, 0.0, 945474.390962851, 0.0, },
		{-1.6191411487012908, 79.50316249055992, 24.900087456605604, 1.3011128647369001, -7.736210881184989, 7.554442216520983, 0.029266231867543867, 0.4960357881327478, -0.43009196116818826, -0.7537326379441857, -0.2881897251120289, 1.1096690578142663, 12.042827117181758, 0.572499999999999, 0.0, 0.0, 0.0, 0.0, 0.0, 805719.4364585762, 0.0, },
		{-2.415542405527762E-11, 0.05, 1.811725549047665E-11, 0.0, 0.0, 0.0, -0.9999999907989799, -1.2701691029120415E-4, -5.98657129593944E-16, 4.7631341359201456E-5, 0.0030044699875826737, 0.0, -0.008011919966887134, 0.0, 1.0, 0.0, 0.0, -0.019620000000000002, 0.0, -732.8510878646742, 0.0, },
		{0.7820526082243107, 0.05, -1.0886108298640587, 0.0, 0.0, 0.0, -2.1794389262981835E-4, -0.9538722889886644, -1.8220054815349683E-5, -0.3002126054448999, 5.043003872519068E-7, -3.12402698808861E-7, 2.2396039114882772E-6, 0.0, 1.0, 0.0, 0.0, -0.019620000000000002, 0.0, 599.5797326370299, 0.0, },
		{-19.364940181176774, 2.779767561189809, -6.309764350921834, -13.949478913590259, -16.303216122010145, -10.850638888428783, -0.9242883399531734, -0.24028007465647763, 0.2936958750742522, -0.0412223642462904, -1.9392547244381424, 1.4792813393643213E-38, -0.8117810474392223, 0.619999999999999, 0.0, 0.0, 0.0, 0.0, 0.0, 5977.856046977468, 1000.165, },
		{-1.305216692552812, 0.05, 0.30400234562726985, 7.607799640131261E-28, 0.0, 1.0848721994603134E-27, -0.2418432576877416, -3.54365306032996E-4, 0.9703152158043657, 3.0840677306502313E-4, -0.00431322137447239, 6.423511790161527E-4, -0.006165953074081714, 1.2698584924358282E-36, 1.0, 0.0, 0.0, -0.019620000000000002, 0.0, 788.6493239090777, 1.059, },
	};

	/**
	 * The core model these numbers were recorded with: no battery and no prop damage (0.4.0 features, tested on their
	 * own), and the runs set no wind.
	 */
	private static DroneProfile plain() {
		DroneProfile p = new DroneProfile();
		p.batteryEnabled = false;
		p.propDamage = false;
		return p;
	}

	/** A floor at y = 0 and, if wall, a wall at x = 3. */
	private static Collider box(boolean wall, double floorY, double waterBelow) {
		return new Collider() {
			@Override
			public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
				out.set(d);
				double bottom = c.y - hh;
				if (d.y < 0 && bottom + d.y < floorY) out.y = Math.min(0, floorY - bottom);
				double right = c.x + hw;
				if (wall && d.x > 0 && right + d.x > 3) out.x = Math.max(0, 3 - right);
				return out;
			}

			@Override
			public boolean inWater(Vector3d c, double hw, double hh) {
				return c.y < waterBelow;
			}
		};
	}

	private static final class Run {
		final DronePhysics phys = new DronePhysics(42);
		final DroneState s = new DroneState();
		final FlightInput in = new FlightInput();
		double acc;
		double events;
		int i;

		void steps(int n, DroneProfile p, Collider c, Runnable each) {
			for (int k = 0; k < n; k++, i++) {
				if (each != null) each.run();
				DronePhysics.Event ev = phys.step(s, in, p, c);
				if (ev != DronePhysics.Event.NONE) {
					events += ev == DronePhysics.Event.CRASH ? 1 + i * 1e-3 : 1000 + i * 1e-3;
					s.armed = false; // like the client: a crash or a dunk disarms
				}
				acc += s.pos.x + 3 * s.pos.y + 7 * s.pos.z + 11 * s.motor + 0.1 * (s.omega.x - 2 * s.omega.y + 5 * s.omega.z)
					+ 0.01 * (s.vel.x + s.vel.y + s.vel.z) + (s.onGround ? 0.5 : 0) + (s.inWater ? 0.25 : 0);
			}
		}

		double[] fingerprint() {
			return new double[] {
				s.pos.x, s.pos.y, s.pos.z, s.vel.x, s.vel.y, s.vel.z, s.rot.x, s.rot.y, s.rot.z, s.rot.w,
				s.omega.x, s.omega.y, s.omega.z, s.motor, s.onGround ? 1 : 0, s.inWater ? 1 : 0,
				s.impactVelocity.x, s.impactVelocity.y, s.impactVelocity.z, acc, events,
			};
		}
	}

	private static double t(Run r) {
		return r.i * DronePhysics.DT;
	}

	/** Acro with changing sticks, a climb, a descent through its own prop wash, and response times edited mid-flight. */
	private static double[] acro() {
		Run r = new Run();
		DroneProfile p = plain();
		r.s.resetAt(0, 100, 0, 30);
		r.s.armed = true;
		Runnable sticks = () -> r.in.set(0.6 * Math.sin(1.3 * t(r)), 0.5 * Math.sin(0.7 * t(r) + 1), 0.4 * Math.sin(0.9 * t(r)), r.in.throttle);
		r.in.throttle = 0.8;
		r.steps(1000, p, Collider.NONE, sticks);
		r.in.throttle = 0.15;
		r.steps(1000, p, Collider.NONE, sticks);
		p.angularResponseMs = 50;
		p.motorResponseMs = 20;
		r.steps(500, p, Collider.NONE, sticks);
		r.in.throttle = 0.5;
		p.rateType = RateType.ACTUAL;
		r.steps(1000, p, Collider.NONE, sticks);
		return r.fingerprint();
	}

	/** Angle mode from nearly upside down, then horizon mode with full stick deflections. */
	private static double[] angleHorizon() {
		Run r = new Run();
		DroneProfile p = plain();
		r.s.resetAt(0, 50, 0, -45);
		r.s.rot.rotateZ(Math.toRadians(150));
		r.s.armed = true;
		r.in.mode = FlightMode.ANGLE;
		r.in.throttle = 0.5;
		Runnable sticks = () -> r.in.set(0.7 * Math.sin(2.1 * t(r)), 0.6 * Math.cos(1.7 * t(r)), 0.2, 0.5);
		r.steps(1500, p, Collider.NONE, sticks);
		r.in.mode = FlightMode.HORIZON;
		Runnable full = () -> r.in.set(Math.signum(Math.sin(3 * t(r))), 0.9 * Math.sin(1.1 * t(r)), -0.3, 0.55);
		r.steps(1500, p, Collider.NONE, full);
		return r.fingerprint();
	}

	/** Turtle mode flipping an upside-down quad on the floor, then sitting disarmed until it settles. */
	private static double[] turtle() {
		Run r = new Run();
		DroneProfile p = plain();
		Collider floor = box(false, 0, Double.NEGATIVE_INFINITY);
		r.s.resetAt(0, p.hitboxHeight() / 2 + 0.001, 0, 0);
		r.s.rot.rotateZ(Math.PI);
		r.s.armed = true;
		r.in.turtle = true;
		r.in.set(0.8, -0.3, 0, 0);
		r.steps(800, p, floor, null);
		r.in.turtle = false;
		r.s.armed = false;
		r.in.set(0, 0, 0, 0);
		r.steps(800, p, floor, null);
		return r.fingerprint();
	}

	/** A disarmed quad thrown spinning: hits a wall, bounces on the floor (random kicks), then settles flat. */
	private static double[] tumble() {
		Run r = new Run();
		DroneProfile p = plain().withPayload(900);
		Collider course = box(true, 0, Double.NEGATIVE_INFINITY);
		r.s.resetAt(0, 6, 0, 10);
		r.s.vel.set(8, 2, -3);
		r.s.omega.set(12, -5, 20);
		r.steps(3000, p, course, null);
		return r.fingerprint();
	}

	/** Falls into water (not waterproof: disarms), then a waterproof quad flies in water down to the bottom. */
	private static double[] water() {
		Run r = new Run();
		DroneProfile p = plain();
		Collider pool = box(false, -3, 0);
		r.s.resetAt(0, 2, 0, 90);
		r.s.armed = true;
		r.s.vel.set(1, -6, 0);
		r.in.set(0, 0, 0, 0.3);
		r.steps(1000, p, pool, null);
		p.waterproof = true;
		r.s.armed = true;
		r.in.set(0.2, 0.4, 0, 0.6);
		r.steps(1000, p, pool, null);
		return r.fingerprint();
	}

	/** Armed and fast into the wall and floor: a crash, then the wreck tumbles. */
	private static double[] crash() {
		Run r = new Run();
		DroneProfile p = plain();
		Collider course = box(true, 0, Double.NEGATIVE_INFINITY);
		r.s.resetAt(0, 3, 0, -90);
		r.s.armed = true;
		r.s.vel.set(25, -10, 1);
		r.in.set(0, 0, 0, 0.7);
		r.steps(1500, p, course, null);
		return r.fingerprint();
	}

	@Test
	void trajectoriesMatchTheRecordedModel() {
		double[][] actual = {acro(), angleHorizon(), turtle(), tumble(), water(), crash()};
		if (GOLDEN.length == 0) {
			StringBuilder sb = new StringBuilder("GOLDEN = {\n");
			for (double[] a : actual) {
				sb.append("\t\t{");
				for (double v : a) sb.append(Double.toString(v)).append(", ");
				sb.append("},\n");
			}
			System.out.println(sb.append("\t};"));
			fail("no golden values recorded yet");
		}
		assertEquals(GOLDEN.length, actual.length);
		for (int k = 0; k < actual.length; k++) {
			for (int j = 0; j < actual[k].length; j++) {
				double e = GOLDEN[k][j];
				assertEquals(e, actual[k][j], 1e-9 * Math.max(1, Math.abs(e)),
					String.format(Locale.ROOT, "scenario %d value %d: %s", k, j, Arrays.toString(actual[k])));
			}
		}
	}
}
