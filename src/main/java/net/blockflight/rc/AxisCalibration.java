package net.blockflight.rc;

/** Calibration of one raw joystick axis (raw values as reported by GLFW, nominally -1..1). */
public final class AxisCalibration {
	public double min = -1.0;
	public double center = 0.0;
	public double max = 1.0;
	public boolean invert = false;
	/** Fraction of travel around center that reads as zero, 0..0.5. */
	public double deadband = 0.0;

	public AxisCalibration() {
	}

	public AxisCalibration(double min, double center, double max) {
		this.min = min;
		this.center = center;
		this.max = max;
	}

	/** Maps raw to -1..1 around the calibrated center, with deadband and inversion. Used for roll/pitch/yaw. */
	public double bipolar(double raw) {
		double v;
		if (raw >= center) {
			double span = max - center;
			v = span > 1e-6 ? (raw - center) / span : 0;
		} else {
			double span = center - min;
			v = span > 1e-6 ? (raw - center) / span : 0;
		}
		v = clamp(v, -1, 1);
		if (invert) v = -v;
		double db = clamp(deadband, 0, 0.5);
		if (db > 0) {
			double a = Math.abs(v);
			v = a <= db ? 0 : Math.signum(v) * (a - db) / (1 - db);
		}
		return v;
	}

	/** Maps raw linearly to 0..1 between min and max (center ignored). Used for throttle. */
	public double unipolar(double raw) {
		double span = max - min;
		double v = span > 1e-6 ? (raw - min) / span : 0;
		v = clamp(v, 0, 1);
		return invert ? 1 - v : v;
	}

	public double span() {
		return max - min;
	}

	public AxisCalibration copy() {
		AxisCalibration c = new AxisCalibration(min, center, max);
		c.invert = invert;
		c.deadband = deadband;
		return c;
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}
}
