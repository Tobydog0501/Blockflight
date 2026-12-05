package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class ImpactFuseTest {
	private static final double CAM = 30;

	/** Level, facing +Z (Minecraft yaw 0). */
	private static Quaterniond level() {
		DroneState s = new DroneState();
		s.resetAt(0, 0, 0, 0);
		return new Quaterniond(s.rot);
	}

	/** Pitched nose-down by the given angle (body-frame rotation about +X, like DronePhysics). */
	private static Quaterniond noseDown(double degrees) {
		return level().rotateX(-Math.toRadians(degrees));
	}

	@Test
	void headOnWallHitFires() {
		assertTrue(ImpactFuse.triggers(new Vector3d(0, 0, 10), level(), CAM));
	}

	@Test
	void fastForwardFlightIntoWallFires() {
		// At speed the quad is pitched ~65 deg forward while flying level; the uptilted camera looks along the path.
		assertTrue(ImpactFuse.triggers(new Vector3d(0, 0, 30), noseDown(65), CAM));
	}

	@Test
	void verticalDiveIntoGroundFires() {
		assertTrue(ImpactFuse.triggers(new Vector3d(0, -15, 0), noseDown(90), CAM));
	}

	@Test
	void levelLandingDoesNotFire() {
		assertFalse(ImpactFuse.triggers(new Vector3d(0, -6, 0), level(), CAM));
		assertFalse(ImpactFuse.triggers(new Vector3d(0, -6, 0), noseDown(10), CAM));
	}

	@Test
	void backingIntoWallDoesNotFire() {
		assertFalse(ImpactFuse.triggers(new Vector3d(0, 0, -8), level(), CAM));
	}

	@Test
	void sidewaysBumpDoesNotFire() {
		assertFalse(ImpactFuse.triggers(new Vector3d(8, 0, 0), level(), CAM));
		assertFalse(ImpactFuse.triggers(new Vector3d(-8, 0, 0), level(), CAM));
	}

	@Test
	void glancingHitDoesNotFire() {
		double a = Math.toRadians(70);
		assertFalse(ImpactFuse.triggers(new Vector3d(Math.sin(a), 0, Math.cos(a)).mul(10), level(), 0));
		double b = Math.toRadians(50);
		assertTrue(ImpactFuse.triggers(new Vector3d(Math.sin(b), 0, Math.cos(b)).mul(10), level(), 0));
	}

	@Test
	void slowBumpDoesNotFire() {
		assertFalse(ImpactFuse.triggers(new Vector3d(0, 0, 1.5), level(), CAM));
		assertFalse(ImpactFuse.triggers(new Vector3d(), level(), CAM));
	}

	@Test
	void physicsReportsWallImpactAlongTheNormal() {
		double wallZ = 3;
		Collider wall = new Collider() {
			@Override
			public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
				out.set(d);
				double front = c.z + hw;
				if (front + d.z > wallZ) out.z = Math.max(0, wallZ - front);
				return out;
			}

			@Override
			public boolean inWater(Vector3d c, double hw, double hh) {
				return false;
			}
		};
		DronePhysics phys = new DronePhysics();
		DroneProfile p = new DroneProfile();
		DroneState s = new DroneState();
		s.resetAt(0, 10, 0, 0);
		s.vel.set(0, 0, 15);
		boolean hit = false;
		for (int i = 0; i < 500 && !hit; i++) {
			phys.step(s, new FlightInput(), p, wall);
			hit = s.impactVelocity.lengthSquared() > 0;
		}
		assertTrue(hit, "should reach the wall");
		assertEquals(0, s.impactVelocity.x, 1e-9);
		assertEquals(0, s.impactVelocity.y, 1e-9);
		assertTrue(s.impactVelocity.z > 10, "impact speed " + s.impactVelocity.z);
		assertTrue(ImpactFuse.triggers(s.impactVelocity, s.rot, CAM));
	}

	@Test
	void restingOnTheGroundNeverFires() {
		Collider floor = new Collider() {
			@Override
			public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
				out.set(d);
				double bottom = c.y - hh;
				if (bottom + d.y < 0) out.y = -bottom;
				return out;
			}

			@Override
			public boolean inWater(Vector3d c, double hw, double hh) {
				return false;
			}
		};
		DronePhysics phys = new DronePhysics();
		DroneProfile p = new DroneProfile();
		DroneState s = new DroneState();
		s.resetAt(0, 0.2, 0, 0);
		s.rot.rotateX(-Math.toRadians(80)); // even sitting nose-down on the ground
		for (int i = 0; i < 1000; i++) {
			phys.step(s, new FlightInput(), p, floor);
			if (i > 250) {
				assertTrue(s.impactVelocity.length() < ImpactFuse.MIN_SPEED, "step " + i + ": " + s.impactVelocity);
			}
		}
		assertTrue(s.onGround);
	}
}
