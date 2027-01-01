package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class MouseFlightTest {
	/** In the air in angle mode with keyboard and mouse, 60 pictures a second. */
	private static final class Flight {
		private static final int STEPS_PER_FRAME = 8;
		final DroneProfile p;
		final DroneState s = new DroneState();
		final MouseFlight mouse = new MouseFlight();
		private final DronePhysics physics = new DronePhysics(5);
		private final FlightInput in = new FlightInput();
		/** How far the nose has come round since the last {@link #mark}, and the furthest it has been that way. */
		double turned;
		double furthest;
		double back;

		Flight(DroneProfile profile) {
			p = profile.copy();
			p.propWash = 0;
			p.batteryEnabled = false;
			s.resetAt(0, 1000, 0, 30);
			s.armed = true;
			in.mode = FlightMode.ANGLE;
			mouse.letGo(s);
		}

		void mark() {
			turned = 0;
			furthest = 0;
			back = 0;
		}

		/** Flies on with A (-1), D (1) or neither held. */
		void fly(double seconds, double sideways) {
			int steps = (int) Math.round(seconds / DronePhysics.DT);
			for (int i = 0; i < steps; i++) {
				if (i % STEPS_PER_FRAME == 0) {
					in.set(0, 0, sideways, 0.35);
					mouse.sticks(in, s, p);
				}
				in.yaw = mouse.yawStick(s, p);
				double before = s.yawDegrees();
				physics.step(s, in, p, Collider.NONE);
				s.vel.y = 0; // always at the same height
				double d = s.yawDegrees() - before;
				turned += d - 360 * Math.rint(d / 360);
				furthest = Math.max(furthest, turned);
				back = Math.min(back, turned);
			}
		}

		void fly(double seconds) {
			fly(seconds, 0);
		}

		void move(double right, double forward) {
			mouse.move(s, right, forward, p.maxAngle);
		}

		/** Nose down, degrees. */
		double tilt() {
			return Math.toDegrees(Math.asin(-s.forward(new Vector3d()).y));
		}

		/** Right side down, degrees. */
		double roll() {
			return Math.toDegrees(Math.asin(-s.rot.transform(new Vector3d(1, 0, 0)).y));
		}

		double lean() {
			return Math.toDegrees(Math.acos(s.up(new Vector3d()).y));
		}
	}

	private static List<DroneProfile> quads() {
		List<DroneProfile> all = new ArrayList<>(Presets.all());
		DroneProfile heavy = Presets.heavyLift10().withPayload(2400);
		heavy.name = "10\" with 2.4 kg";
		all.add(heavy);
		return all;
	}

	@Test
	void everyQuadTurnsAsFarAsTheMouse() {
		for (DroneProfile p : quads()) {
			for (double tilt : new double[] {0, 30}) {
				Flight f = new Flight(p);
				f.move(0, tilt);
				f.fly(1.5);
				f.mark();
				f.move(90, 0);
				double seconds = 0;
				while (f.turned < 81 && seconds < 3) {
					f.fly(0.01);
					seconds += 0.01;
				}
				f.fly(1.5);
				String what = String.format(Locale.ROOT, "%s, tilted by %.0f: 90 %% of a quarter turn after %.2f s, at most %.1f, in the end %.2f degrees", p.name, tilt, seconds, f.furthest, f.turned);
				System.out.println("mouse: " + what);
				assertEquals(90, f.turned, 1, what);
				assertTrue(f.furthest < 93, "it doesn't swing past: " + what);
				assertTrue(seconds < 0.7, "it follows at once: " + what);
				assertEquals(tilt, f.tilt(), 1, "the turn doesn't change the tilt: " + what);
			}
		}
	}

	@Test
	void aFastSpinIsNeverTurnedTheShortWayRound() {
		Flight f = new Flight(Presets.heavyLift10());
		f.move(400, 0);
		f.fly(3);
		assertEquals(150, f.turned, 1, "the mouse can't get further ahead than that");
		assertTrue(f.back > -0.5, "and the quad never turns left for it: " + f.back);

		// At a speed that it can follow, it goes round as often as the mouse does.
		Flight round = new Flight(Presets.freestyle5());
		for (int i = 0; i < 180; i++) {
			round.move(-5, 0);
			round.fly(0.016);
		}
		round.fly(1);
		assertEquals(-900, round.turned, 1, "two and a half turns to the left");
	}

	@Test
	void theTiltStaysUntilThePilotLetsGo() {
		Flight f = new Flight(Presets.freestyle5());
		f.move(0, 20);
		f.fly(1.5);
		assertEquals(20, f.tilt(), 1);
		assertTrue(Math.hypot(f.s.vel.x, f.s.vel.z) > 2, "it flies ahead");
		f.fly(5);
		assertEquals(20, f.tilt(), 1, "the tilt stays");

		f.move(0, 500);
		f.fly(1.5);
		assertEquals(f.p.maxAngle, f.tilt(), 1, "no further than the greatest angle");
		f.move(0, -15);
		f.fly(1.5);
		assertEquals(f.p.maxAngle - 15, f.tilt(), 1, "and back at once, however far the mouse went beyond it");

		f.mouse.level();
		f.fly(1.5);
		assertEquals(0, f.lean(), 1, "let go of, it levels out");
		f.move(0, -500);
		f.fly(1.5);
		assertEquals(-f.p.maxAngle, f.tilt(), 1, "backwards it's the same");
	}

	@Test
	void theYawKeysTiltSideways() {
		Flight f = new Flight(Presets.freestyle5());
		f.fly(1, 1);
		assertEquals(f.p.maxAngle, f.roll(), 1, "D tilts it to the right");
		assertEquals(0, f.turned, 1, "and doesn't turn it");
		f.fly(1, -1);
		assertEquals(-f.p.maxAngle, f.roll(), 1, "A to the left");
		f.fly(1);
		assertEquals(0, f.lean(), 1);
	}

	@Test
	void forwardAndSidewaysTogetherLeanNoMoreThanTheGreatestAngle() {
		for (double max : new double[] {20, 55, 70}) {
			DroneProfile p = Presets.freestyle5();
			p.maxAngle = max;
			Flight f = new Flight(p);
			f.move(0, 500);
			f.fly(2, 1);
			assertEquals(max, f.lean(), 1.5, "full forward and D");
			assertEquals(f.tilt(), f.roll(), 1, "both by as much");
			f.fly(2);
			assertEquals(max, f.tilt(), 1, "without D it tilts forward as before");
			assertEquals(0, f.roll(), 1);
		}
	}

	@Test
	void itGoesOnFromWhereSomethingElseHasLeftTheQuad() {
		Flight f = new Flight(Presets.freestyle5());
		f.move(40, 30);
		f.fly(1);
		// GPS Rescue, say, turns it somewhere else.
		f.s.rot.rotationY(Math.toRadians(100));
		f.mouse.letGo(f.s);
		f.mark();
		f.fly(1.5);
		assertEquals(0, f.turned, 1, "it doesn't swing back to where the mouse pointed before");
		assertEquals(0, f.lean(), 1, "and it's level");
	}

	@Test
	void upsideDownItComesRoundBeforeItTurns() {
		Flight f = new Flight(Presets.freestyle5());
		f.move(90, 0);
		assertTrue(f.mouse.yawStick(f.s, f.p) > 0);
		f.s.rot.rotateZ(Math.toRadians(170));
		assertEquals(0, f.mouse.yawStick(f.s, f.p), "there, the yaw stick would turn it the wrong way");
		f.fly(3);
		assertTrue(f.lean() < 1, "the right way up again: " + f.lean());
		assertEquals(0, f.mouse.yawStick(f.s, f.p), 0.01, "and where the mouse points");
	}
}
