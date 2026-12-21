package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Prop wash by frame and load: big frames are no shakier than the 5" just because they answer more slowly, and a
 * payload adds some wobble (more thrust, a stronger downwash) without the 7" and 10" getting out of hand.
 */
class PropWashTest {
	/**
	 * How hard the quad shakes (RMS rotation rate, rad/s) while sinking at 6 m/s through its own wash with the sticks
	 * centered: the same seed, throttle and sink for every frame, the attitude held level so only the wash differs.
	 */
	private static double wobble(DroneProfile hardware) {
		DroneProfile p = hardware.copy();
		p.batteryEnabled = false;
		p.propDamage = false;
		DronePhysics physics = new DronePhysics(7);
		DroneState s = new DroneState();
		s.resetAt(0, 100, 0, 0);
		s.armed = true;
		FlightInput in = new FlightInput();
		in.set(0, 0, 0, 0.35);
		double sum = 0;
		int n = 0;
		for (int i = 0; i < 3500; i++) {
			s.rot.identity();
			s.pos.set(0, 100, 0);
			s.vel.set(0, -6, 0);
			physics.step(s, in, p, Collider.NONE);
			if (i >= 500) {
				sum += s.omega.lengthSquared();
				n++;
			}
		}
		return Math.sqrt(sum / n);
	}

	@Test
	void bigFramesAndPayloadsShakeLikeRealQuads() {
		Frame[] frames = {Frame.FIVE, Frame.SEVEN, Frame.TEN};
		double[] empty = new double[frames.length];
		double[] loaded = new double[frames.length];
		for (int i = 0; i < frames.length; i++) {
			Frame f = frames[i];
			empty[i] = wobble(f.defaultHardware());
			loaded[i] = wobble(f.defaultHardware().withPayload(f.defaultMaxPayloadGrams));
			System.out.printf(Locale.ROOT, "prop wash %s: empty %.3f rad/s, full load (%.0f g) %.3f rad/s%n", f.label, empty[i],
				f.defaultMaxPayloadGrams, loaded[i]);
		}
		double fiveEmpty = empty[0];
		for (int i = 1; i < frames.length; i++) {
			String f = frames[i].label;
			assertTrue(empty[i] < fiveEmpty, f + " empty shakes less than the 5\": " + empty[i] + " vs " + fiveEmpty);
			assertTrue(loaded[i] > empty[i], f + ": a payload still adds some wobble");
			assertTrue(loaded[i] < 1.2 * fiveEmpty, f + " at full load about as shaky as the empty 5\" at most: " + loaded[i] + " vs " + fiveEmpty);
		}
		assertTrue(loaded[0] > empty[0], "the 5\" loaded still shakes more than empty");
	}

	@Test
	void theFiveInchFliesAsBefore() {
		// The kick is unchanged for the stock 5", empty or with any payload: the slower response and the stronger wash cancel.
		DroneProfile five = Presets.freestyle5();
		assertEquals(1.0, DronePhysics.washScale(five), 1e-12);
		for (double grams : new double[] {300, 900, 2400}) {
			assertEquals(1.0, DronePhysics.washScale(five.withPayload(grams)), 1e-12, grams + " g");
		}
		// Faster quads aren't shaken harder than before either.
		assertEquals(1.0, DronePhysics.washScale(Presets.racer5()), 1e-12);
		// Slow ones are shaken less: the 10" empty by its response time, with a payload by the square root of the load on top.
		DroneProfile ten = Presets.heavyLift10();
		assertEquals(28.0 / 65.0, DronePhysics.washScale(ten), 1e-12);
		DroneProfile tenLoaded = ten.withPayload(2400);
		assertEquals(28.0 / tenLoaded.angularResponseMs * Math.sqrt(4400.0 / 2000.0), DronePhysics.washScale(tenLoaded), 1e-12);
		assertEquals(2400, tenLoaded.payloadGrams, 1e-12);
		assertEquals(2400, tenLoaded.copy().payloadGrams, 1e-12, "copies keep the payload");
	}
}
