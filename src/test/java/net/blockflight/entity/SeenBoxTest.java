package net.blockflight.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.blockflight.physics.Frame;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** Where a drone was in the last ticks, and that a shot at where it was seen hits it. */
class SeenBoxTest {
	private static final DroneHitboxes FIVE = DroneHitboxes.of(Frame.FIVE, null, 0, -1, 0);
	private static final Quaternionf LEVEL = new Quaternionf();

	/** Flying east at this speed (blocks a tick); now, at tick 100, it's at 0, 64, 0. */
	private static DroneTrail flying(double speed) {
		DroneTrail t = new DroneTrail();
		for (int i = 30; i >= 0; i--) t.add(100 - i, -speed * i, 64, 0, LEVEL);
		return t;
	}

	/** Whether a shot from 40 blocks south of it, straight at x, hits it as it was so many ticks ago. */
	private static boolean hits(DroneTrail trail, double ago, double x) {
		return SeenBox.of(FIVE, trail, ago).clip(new Vec3(x, 64.01, 40), new Vec3(x, 64.01, -5)).isPresent();
	}

	@Test
	void knowsWhereItWas() {
		DroneTrail t = flying(0.8);
		assertEquals(0, t.position(0, new Vector3d()).x, 1e-9);
		assertEquals(-2.8, t.position(3.5, new Vector3d()).x, 1e-9);
		assertEquals(-0.8 * (DroneTrail.TICKS - 1), t.position(1000, new Vector3d()).x, 1e-9, "further back than it remembers");
		assertTrue(new DroneTrail().isEmpty());
	}

	@Test
	void turnsInBetween() {
		DroneTrail t = new DroneTrail();
		t.add(1, 0, 0, 0, LEVEL);
		t.add(2, 0, 0, 0, new Quaternionf().rotateY((float) Math.PI / 2));
		Quaterniond half = t.rotation(0.5, new Quaterniond());
		assertEquals(Math.PI / 4, 2 * Math.acos(half.w), 1e-6);
	}

	@Test
	void startsAnewWhenItWasPutSomewhereElse() {
		DroneTrail t = flying(0.8);
		t.add(101, 300, 64, 0, LEVEL);
		assertEquals(300, t.position(5, new Vector3d()).x, 1e-9, "not halfway there");
		t.add(140, 301, 64, 0, LEVEL);
		assertEquals(301, t.position(5, new Vector3d()).x, 1e-9, "it hasn't ticked for a while");
	}

	@Test
	void hitWhereItWasSeenAndNotWhereItIs() {
		for (double speed : new double[] {0.5, 1, 1.5}) {
			DroneTrail t = flying(speed);
			assertTrue(hits(t, 3.5, -3.5 * speed), "right at it, " + speed);
			assertFalse(hits(t, 3.5, 0), "where it is by now, " + speed);
			assertFalse(hits(t, 3.5, -3.5 * speed - SeenBox.AROUND * speed - 0.4), "behind it, " + speed);
			assertFalse(hits(t, 3.5, -3.5 * speed + SeenBox.AROUND * speed + 0.4), "ahead of it, " + speed);
		}
	}

	/** Everywhere on the way it made in that tick, without a gap. */
	@Test
	void noGapsOnItsWay() {
		for (double speed : new double[] {0.05, 0.4, 1, 2}) {
			DroneTrail t = flying(speed);
			for (double x = -3.9 * speed; x <= -3.1 * speed; x += 0.01) {
				// Through the frame, which is the thickest part: between the props there's air, when it stands still.
				assertTrue(hits(t, 3.5, x) || speed < 0.3, speed + " at " + x);
			}
		}
	}

	@Test
	void standingStillItsTheDroneItself() {
		DroneTrail t = flying(0);
		SeenBox box = SeenBox.of(FIVE, t, 3.5);
		assertTrue(hits(t, 3.5, 0));
		double wide = DroneHitboxes.width(Frame.FIVE) / 2;
		assertFalse(hits(t, 3.5, wide + SeenBox.MARGIN + 0.01));
		assertTrue(box.maxX - box.minX > 2 * (wide + SeenBox.MARGIN), "the box around it holds it however it's turned");
	}

	/** A shot finds the part that it was aimed at, as if the drone hung still there. */
	@Test
	void findsThePart() {
		DroneTrail t = flying(1);
		double half = DroneHitboxes.width(Frame.FIVE) / 2;
		for (double at : new double[] {-half + 0.03, 0, half - 0.03}) {
			Vec3 from = new Vec3(-3.5 + at, 64.01, 40);
			Vec3 to = new Vec3(-3.5 + at, 64.01, -5);
			int still = SeenBox.of(FIVE, flying(0), 3.5).against(from.add(3.5, 0, 0), to.add(3.5, 0, 0)).partOn(from.add(3.5, 0, 0), to.add(3.5, 0, 0), 0.35);
			assertEquals(at == 0 ? DroneHitboxes.FRAME : at < 0 ? 2 : 3, still, "the rear props are nearest to somebody in the south");
			assertEquals(still, SeenBox.of(FIVE, t, 3.5).against(from, to).partOn(from, to, 0.35), "aimed " + at + " beside its middle");
		}
		// Too far ahead, it's the drone a moment later.
		double x = -3.5 + SeenBox.AROUND + half - 0.03;
		Vec3 from = new Vec3(x, 64.01, 40);
		Vec3 to = new Vec3(x, 64.01, -5);
		assertEquals(3, SeenBox.of(FIVE, t, 3.5).against(from, to).partOn(from, to, 0.35));
	}
}
