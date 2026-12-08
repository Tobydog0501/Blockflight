package net.blockflight.physics;

import org.joml.Vector3d;

/** One sample of pilot input, already calibrated, plus the air the drone flies through. */
public final class FlightInput {
	/** -1 (left) .. 1 (right) */
	public double roll;
	/** -1 (back / nose up) .. 1 (forward / nose down) */
	public double pitch;
	/** -1 (left) .. 1 (right) */
	public double yaw;
	/** 0 .. 1 */
	public double throttle;
	public FlightMode mode = FlightMode.ACRO;
	/** Betaflight "flip over after crash": motors reversed, sticks flip the quad. */
	public boolean turtle;
	/** Wind (m/s, world frame) where the drone is. Drag and prop efficiency work on the airspeed. */
	public final Vector3d wind = new Vector3d();
	/** Gusty air shaking the quad, 0..1. */
	public double turbulence;

	public FlightInput set(double roll, double pitch, double yaw, double throttle) {
		this.roll = roll;
		this.pitch = pitch;
		this.yaw = yaw;
		this.throttle = throttle;
		return this;
	}
}
