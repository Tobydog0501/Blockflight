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
