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
	/**
	 * Velocity (m/s, world frame) into whatever the quad hit during the last step: the pre-collision velocity on the
	 * blocked axes, zero if nothing was hit. Used by the kamikaze impact fuse.
	 */
	public final Vector3d impactVelocity = new Vector3d();

	public DroneState copyFrom(DroneState o) {
		pos.set(o.pos);
		vel.set(o.vel);
		rot.set(o.rot);
		omega.set(o.omega);
		motor = o.motor;
		armed = o.armed;
		onGround = o.onGround;
		inWater = o.inWater;
		impactVelocity.set(o.impactVelocity);
		return this;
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
