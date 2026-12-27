package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.junit.jupiter.api.Test;

/** A drone caught in a net or a cobweb. */
class TangledTest {
	private static final double NET_X = 5;

	/** A net at x = 5, across the whole world, or a cobweb in the block behind that. No ground. */
	private static final class World implements Collider {
		boolean net;
		boolean web;

		@Override
		public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
			out.set(d);
			if (net && c.x + half.x() <= NET_X + 1e-9 && c.x + half.x() + d.x > NET_X) out.x = NET_X - c.x - half.x();
			return out;
		}

		@Override
		public boolean inWater(Vector3d c) {
			return false;
		}

		@Override
		public boolean holds(Vector3d c, Vector3dc half) {
			return inWeb(c) || net && Math.abs(c.x + half.x() - NET_X) < 0.002;
		}

		@Override
		public boolean catches(Vector3d c, Vector3dc half) {
			return net && Math.abs(c.x + half.x() - NET_X) < 1e-5;
		}

		@Override
		public boolean inWeb(Vector3d c) {
			return web && c.x > NET_X && c.x < NET_X + 1;
		}
	}

	private final DronePhysics physics = new DronePhysics(1);
	private final DroneProfile profile = Frame.FIVE.hardware().copy();
	private final DroneState s = new DroneState();
	private final FlightInput full = new FlightInput();
	private final World world = new World();

	/** Flies east, nose first, with the throttle up, until something happens. */
	private DronePhysics.Event fly(double speed) {
		profile.propDamage = true;
		profile.invincible = false;
		full.set(0, 0, 0, 1);
		s.resetAt(0, 50, 0, -90);
		s.armed = true;
		s.vel.set(speed, 0, 0);
		for (int i = 0; i < 1000; i++) {
			DronePhysics.Event e = physics.step(s, full, profile, world);
			if (e != DronePhysics.Event.NONE) return e;
		}
		return DronePhysics.Event.NONE;
	}

	@Test
	void aNetCatchesItWithoutDamage() {
		world.net = true;
		assertEquals(DronePhysics.Event.TANGLED, fly(25), "not a crash");
		assertTrue(s.tangled);
		assertEquals(1, s.worstPropHealth(), "a net is soft");
		assertTrue(s.impactVelocity.x > 20, "the fuse is told how fast it got there: " + s.impactVelocity);
		assertTrue(ImpactFuse.triggers(s.impactVelocity, s.rot, profile.cameraAngle), "an armed payload goes off, nose first");
		Vector3d where = new Vector3d(s.pos);
		for (int i = 0; i < 1000; i++) assertEquals(DronePhysics.Event.NONE, physics.step(s, full, profile, world));
		assertEquals(where, s.pos, "it hangs there, also with the throttle up");
		assertTrue(s.motor == 0 && s.vel.length() == 0 && s.omega.length() == 0 && s.impactVelocity.length() == 0);
	}

	/** Flies at the net from there, at this speed towards it and along it, with the camera looking along its path. Whether the net catches it. */
	private boolean hit(double x, double into, double along) {
		full.set(0, 0, 0, 0.5);
		s.resetAt(x, 50, 0, (float) -Math.toDegrees(Math.atan2(into, along)));
		s.rot.rotateX(Math.toRadians(-profile.cameraAngle));
		s.armed = true;
		s.vel.set(into, 0, along);
		for (int i = 0; i < 4000; i++) {
			if (physics.step(s, full, profile, world) == DronePhysics.Event.TANGLED) return true;
		}
		return false;
	}

	/** Wherever its last step before the net ends, an armed payload has to notice the hit, and the net keeps the drone. */
	@Test
	void everyHitNoseFirstSetsItOff() {
		world.net = true;
		StringBuilder missed = new StringBuilder();
		for (double speed : new double[] {3, 5, 8, 12, 20, 30, 40}) {
			int duds = 0;
			for (int i = 0; i < 1500; i++) {
				assertTrue(hit(4 + i * 0.00037, speed, 0), "no net lets it through");
				if (!ImpactFuse.triggers(s.impactVelocity, s.rot, profile.cameraAngle)) duds++;
				for (int k = 0; k < 20; k++) physics.step(s, full, profile, world);
				assertTrue(s.tangled, "and none loses it");
			}
			if (duds > 0) missed.append(String.format(" %d at %.0f m/s", duds, speed));
		}
		assertEquals("", missed.toString(), "of 1500 hits each, the fuse missed");
	}

	/** Along the net at speed, and slowly into it: that's no hit with the nose, and it must never set the payload off. */
	@Test
	void brushingPastANetDoesnt() {
		world.net = true;
		for (double drift : new double[] {0.3, 0.6, 1.2}) {
			for (int i = 0; i < 1500; i++) {
				assertTrue(hit(4.7 + i * 0.00007, drift, 20), "it's caught all the same");
				assertFalse(ImpactFuse.triggers(s.impactVelocity, s.rot, profile.cameraAngle), "drifting at " + drift + " m/s, start " + i + ": " + s.impactVelocity);
			}
		}
	}

	@Test
	void itFallsOnceTheNetIsGone() {
		world.net = true;
		fly(25);
		s.armed = false;
		double y = s.pos.y;
		world.net = false;
		for (int i = 0; i < 500; i++) physics.step(s, full, profile, world);
		assertFalse(s.tangled);
		assertTrue(s.pos.y < y - 3, "a second later: " + (s.pos.y - y));
	}

	@Test
	void aCobwebCatchesItInTheMiddle() {
		world.web = true;
		assertEquals(DronePhysics.Event.TANGLED, fly(25));
		assertTrue(s.pos.x > NET_X && s.pos.x < NET_X + 0.1, "as soon as its middle is in: " + s.pos.x);
		assertTrue(s.impactVelocity.x > 20, "though there's nothing to hit: " + s.impactVelocity);
	}

	@Test
	void whoeverStartsAgainIsFree() {
		world.net = true;
		fly(25);
		s.resetAt(0, 50, 0, 0);
		assertFalse(s.tangled);
		DroneState copy = new DroneState();
		s.tangled = true;
		assertTrue(copy.copyFrom(s).tangled);
	}
}
