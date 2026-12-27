package net.blockflight.physics;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/**
 * Rigid-body state of a quad. World frame is Minecraft's (X east, Y up, Z south).
 * Body frame follows Minecraft's camera convention: forward = -Z, up = +Y, right = +X.
 */
public final class DroneState {
	public final Vector3d pos = new Vector3d();
	public final Vector3d vel = new Vector3d();
	public final Quaterniond rot = new Quaterniond();
	/** Body-frame angular velocity in rad/s (x = pitch axis, y = yaw axis, z = roll axis). */
	public final Vector3d omega = new Vector3d();
	/** Spooled motor output, 0..1. */
	public double motor;
	public boolean armed;
	public boolean onGround;
	public boolean inWater;
	/** Caught in a net or a cobweb: it hangs there with its props stopped until that's gone. */
	public boolean tangled;
	/**
	 * Velocity (m/s, world frame) into whatever the quad hit during the last step: the pre-collision velocity on the
	 * blocked axes, zero if nothing was hit. Used by the kamikaze impact fuse.
	 */
	public final Vector3d impactVelocity = new Vector3d();

	// --- Battery (see Battery). Kept across resets: whoever resets decides whether the pack is refilled.
	/** State of charge, 0..1. */
	public double batteryCharge = 1.0;
	/** mAh drawn since this pack was plugged in. */
	public double batteryDrawnMah;
	/** Pack voltage under the current load (0 = not computed yet). */
	public double batteryVoltage;
	/** Current drawn (A). */
	public double batteryCurrent;
	/** How long the voltage has been under the cut-off. */
	public double batteryLowSeconds;
	/** The pack is spent: the motors stay off until it is refilled or swapped. */
	public boolean batteryEmpty;

	// --- Props. Kept across resets, like the battery.
	public static final int FRONT_LEFT = 0;
	public static final int FRONT_RIGHT = 1;
	public static final int REAR_LEFT = 2;
	public static final int REAR_RIGHT = 3;
	/** Health of each prop, 1 = intact, 0 = gone; indexed by {@link #FRONT_LEFT} etc. */
	public final double[] propHealth = {1, 1, 1, 1};

	public DroneState copyFrom(DroneState o) {
		pos.set(o.pos);
		vel.set(o.vel);
		rot.set(o.rot);
		omega.set(o.omega);
		motor = o.motor;
		armed = o.armed;
		onGround = o.onGround;
		inWater = o.inWater;
		tangled = o.tangled;
		impactVelocity.set(o.impactVelocity);
		batteryCharge = o.batteryCharge;
		batteryDrawnMah = o.batteryDrawnMah;
		batteryVoltage = o.batteryVoltage;
		batteryCurrent = o.batteryCurrent;
		batteryLowSeconds = o.batteryLowSeconds;
		batteryEmpty = o.batteryEmpty;
		System.arraycopy(o.propHealth, 0, propHealth, 0, 4);
		return this;
	}

	/** Average prop health, 0..1. */
	public double meanPropHealth() {
		return (propHealth[0] + propHealth[1] + propHealth[2] + propHealth[3]) / 4.0;
	}

	/** Lowest prop health, 0..1. */
	public double worstPropHealth() {
		return Math.min(Math.min(propHealth[0], propHealth[1]), Math.min(propHealth[2], propHealth[3]));
	}

	/** Where each blade of a prop starts to break, by damage (1 - health); the order turns with the prop. */
	private static final double[] BLADE_BREAK = {0, 0.6, 0.3};
	/** What's left of a blade once its prop is gone. */
	public static final double BLADE_STUB = 0.15;

	/**
	 * How much of blade {@code blade} (0..2) of prop {@code prop} is left (0.15..1) at this health, for drawing it: one
	 * blade loses its tip at the first chip, the others follow as the damage grows, and a broken prop is three stubs.
	 */
	public static float bladeLength(double health, int prop, int blade) {
		double damage = 1 - Math.max(0, Math.min(1, health));
		double t = BLADE_BREAK[Math.floorMod(blade + prop, 3)];
		if (damage <= t) return 1F;
		return (float) (1 - (1 - BLADE_STUB) * (damage - t) / (1 - t));
	}

	public void repairProps() {
		java.util.Arrays.fill(propHealth, 1.0);
	}

	public Vector3d up(Vector3d dest) {
		return rot.transform(dest.set(0, 1, 0));
	}

	public Vector3d forward(Vector3d dest) {
		return rot.transform(dest.set(0, 0, -1));
	}

	/** Places the drone level, facing the given Minecraft yaw (degrees). */
	public void resetAt(double x, double y, double z, float yawDegrees) {
		pos.set(x, y, z);
		vel.zero();
		omega.zero();
		motor = 0;
		onGround = false;
		tangled = false;
		impactVelocity.zero();
		// Minecraft yaw 0 = facing +Z (south). Body forward is -Z, so rotate by PI - yaw.
		rot.identity().rotateY(Math.PI - Math.toRadians(yawDegrees));
	}

	/** Minecraft-style yaw (degrees) of the body's forward vector, for syncing with vanilla fields. */
	public float yawDegrees() {
		return yawDegrees(rot);
	}

	/** Minecraft-style yaw (degrees) of the forward vector of an orientation. */
	public static float yawDegrees(Quaterniondc rot) {
		Vector3d f = rot.transform(new Vector3d(0, 0, -1));
		return (float) Math.toDegrees(Math.atan2(-f.x, f.z));
	}
}
