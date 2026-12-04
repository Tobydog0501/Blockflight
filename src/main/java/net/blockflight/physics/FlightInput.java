package net.blockflight.physics;

/** One sample of pilot input, already calibrated. */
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

	public FlightInput set(double roll, double pitch, double yaw, double throttle) {
		this.roll = roll;
		this.pitch = pitch;
		this.yaw = yaw;
		this.throttle = throttle;
		return this;
	}
}
