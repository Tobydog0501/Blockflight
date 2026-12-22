package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** The collision box that tilts with the quad ({@link TiltBox}). */
class TiltBoxTest {
	private static DroneProfile quad(double size) {
		DroneProfile p = new DroneProfile();
		p.batteryEnabled = false;
		p.propDamage = false;
		p.hitboxSize = size;
		return p;
	}

	private static Vector3d half(DroneState s, DroneProfile p) {
		return TiltBox.half(s.rot, p, new Vector3d());
	}

	private static double upY(DroneState s) {
		return s.up(new Vector3d()).y;
	}

	@Test
	void theBoxFollowsTheTilt() {
		DroneProfile p = quad(0.25);
		DroneState s = new DroneState();
		for (float yaw : new float[] {0, 45, 130}) {
			s.resetAt(0, 0, 0, yaw);
			Vector3d level = half(s, p);
			assertEquals(0.125, level.x, 1e-9, "level: the hitbox, whatever the yaw");
			assertEquals(0.05, level.y, 1e-9);
			assertEquals(0.125, level.z, 1e-9);
		}
		s.resetAt(0, 0, 0, 180);
		s.rot.rotateZ(Math.PI / 2);
		Vector3d side = half(s, p);
		assertEquals(0.05, side.x, 1e-9, "on its side: thin");
		assertEquals(0.125, side.y, 1e-9, "and tall");
		assertEquals(0.125, side.z, 1e-9);
		s.resetAt(0, 0, 0, 180);
		s.rot.rotateX(-Math.PI / 4);
		assertEquals((0.125 + 0.05) * Math.sqrt(0.5), half(s, p).y, 1e-9, "pitched 45 degrees: taller than level");
	}

	@Test
	void onItsSideItFitsThroughANarrowGap() {
		for (double gap : new double[] {0.125, 0.1875, 0.3}) {
			for (int roll : new int[] {0, 90}) {
				BoxWorld wall = new BoxWorld().add(-9, -9, -3, -gap / 2, 9, -2).add(gap / 2, -9, -3, 9, 9, -2);
				DroneProfile p = quad(0.25);
				p.gravity = 0;
				p.airFriction = 0;
				DroneState s = new DroneState();
				s.resetAt(0, 0, 0, 180);
				s.rot.rotateZ(Math.toRadians(roll));
				s.vel.set(0, 0, -10);
				DronePhysics phys = new DronePhysics(1);
				for (int i = 0; i < 300; i++) phys.step(s, new FlightInput(), p, wall);
				assertEquals(roll == 90 || gap > 0.25, s.pos.z < -3, "a 0.25 wide quad rolled " + roll + " at a " + gap + " gap, got to z " + s.pos.z);
			}
		}
	}

	/** The one thing that must never happen: a box inside a block falls right through it. */
	@Test
	void neverInsideABlock() {
		Random r = new Random(5);
		double[] sizes = {0.16, 0.25, 0.33, 0.45};
		int flights = 0;
		for (int run = 0; run < 120; run++) {
			// A closed hall full of blocks, slabs and narrower things.
			BoxWorld hall = new BoxWorld().add(-9, -1, -9, 9, 0, 9).add(-9, 5, -9, 9, 6, 9).add(-6, 0, -9, -5, 5, 9).add(5, 0, -9, 6, 5, 9)
				.add(-9, 0, -6, 9, 5, -5).add(-9, 0, 5, 9, 5, 6);
			for (int i = 0; i < 90; i++) {
				int x = r.nextInt(10) - 5;
				int y = r.nextInt(5);
				int z = r.nextInt(10) - 5;
				double inset = r.nextInt(3) == 0 ? r.nextInt(7) / 16.0 : 0;
				if (x != 0 || z != 0) hall.add(x + inset, y, z + inset, x + 1 - inset, y + (r.nextInt(3) == 0 ? 0.5 : 1), z + 1 - inset);
			}
			DroneProfile p = quad(sizes[run % sizes.length]);
			p.crashThreshold = 1e9;
			DroneState s = new DroneState();
			s.resetAt(0.5, 2.5, 0.5, 0);
			s.armed = run % 5 != 0;
			s.vel.set(r.nextGaussian() * 6, r.nextGaussian() * 3, r.nextGaussian() * 6);
			s.omega.set(r.nextGaussian() * 15, r.nextGaussian() * 8, r.nextGaussian() * 15);
			if (hall.depth(s.pos, half(s, p)) > 0) continue;
			flights++;
			DronePhysics phys = new DronePhysics(run);
			FlightInput in = new FlightInput();
			for (int i = 0; i < 4000; i++) {
				if (i % 60 == 0) in.set(r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 0.6);
				phys.step(s, in, p, hall);
				double depth = hall.depth(s.pos, half(s, p));
				assertTrue(depth < 1e-8, "flight " + run + " step " + i + ": " + depth + " blocks inside a block at " + s.pos);
			}
		}
		assertTrue(flights > 80, "most start in the open: " + flights);
	}

	@Test
	void withoutRoomItDoesNotTurn() {
		// Flying on its side in a slit narrower than it is wide, then asked to level off.
		BoxWorld slit = new BoxWorld().add(-9, -9, -9, -0.075, 9, 9).add(0.075, -9, -9, 9, 9, 9);
		DroneProfile p = quad(0.25);
		p.gravity = 0;
		DroneState s = new DroneState();
		s.resetAt(0, 0, 0, 180);
		s.rot.rotateZ(Math.PI / 2);
		s.armed = true;
		FlightInput in = new FlightInput();
		in.mode = FlightMode.ANGLE;
		DronePhysics phys = new DronePhysics(3);
		for (int i = 0; i < 1000; i++) {
			phys.step(s, in, p, slit);
			assertTrue(slit.depth(s.pos, half(s, p)) < 1e-8, "never in a wall");
		}
		assertTrue(Math.abs(upY(s)) < 0.25, "the walls hold it on its side, up.y " + upY(s));
		// Out of the slit it levels off at once.
		for (int i = 0; i < 500; i++) phys.step(s, in, p, Collider.NONE);
		assertTrue(upY(s) > 0.99, "level again: " + upY(s));
	}

	@Test
	void turningAgainstAWallPushesItOff() {
		BoxWorld wall = new BoxWorld().add(0.06, -9, -9, 9, 9, 9);
		DroneProfile p = quad(0.25);
		p.gravity = 0;
		DroneState s = new DroneState();
		s.resetAt(0, 0, 0, 180);
		s.rot.rotateZ(Math.PI / 2); // 0.05 to each side: just clear of the wall
		s.armed = true;
		FlightInput in = new FlightInput();
		in.mode = FlightMode.ANGLE;
		DronePhysics phys = new DronePhysics(3);
		for (int i = 0; i < 1000; i++) phys.step(s, in, p, wall);
		assertTrue(upY(s) > 0.99, "it can level off: " + upY(s));
		assertTrue(s.pos.x < 0.06 - 0.12, "after moving away from the wall: x " + s.pos.x);
	}

	@Test
	void aWreckTipsOverOntoItsFlatSide() {
		BoxWorld ground = new BoxWorld().add(-50, -1, -50, 50, 0, 50);
		for (double size : new double[] {0.16, 0.25, 0.45}) {
			for (int tilt : new int[] {0, 30, 90, 135, 180}) {
				DroneProfile p = quad(size);
				DroneState s = new DroneState();
				s.resetAt(0, 0.6, 0, 0);
				s.rot.rotateX(Math.toRadians(tilt));
				DronePhysics phys = new DronePhysics(3);
				boolean touched = false;
				for (int i = 0; i < 1000; i++) {
					phys.step(s, new FlightInput(), p, ground);
					touched |= s.onGround;
				}
				String what = size + " wide, dropped tilted " + tilt;
				assertTrue(touched && s.onGround, what + ": on the ground");
				assertEquals(1, Math.abs(upY(s)), 1e-5, what + ": lies flat");
				assertEquals(p.hitboxHeight() / 2, s.pos.y, 3e-4, what + ": right on the ground");
			}
		}
	}
}
