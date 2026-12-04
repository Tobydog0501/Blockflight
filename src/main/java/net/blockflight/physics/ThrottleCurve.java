package net.blockflight.physics;

/** Betaflight thr_mid / thr_expo throttle curve plus limit and idle. */
public final class ThrottleCurve {
	private ThrottleCurve() {
	}

	/** Betaflight's throttle expo around a mid point. Input and output are in [0, 1]. */
	public static double curve(double throttle, double mid, double expo) {
		double t = Rates.clamp(throttle, 0, 1);
		double tmp = t - mid;
		double y = tmp > 0 ? 1 - mid : (tmp < 0 ? mid : 1);
		if (y <= 0) {
			return t;
		}
		return Rates.clamp(mid + tmp * (1 - expo + expo * (tmp * tmp) / (y * y)), 0, 1);
	}

	/** Final motor command for an armed drone: idle + curve scaled by the throttle limit. */
	public static double motorCommand(double throttle, DroneProfile p) {
		double c = curve(throttle, p.throttleMid, p.throttleExpo) * p.throttleLimit;
		return p.idleThrottle + (1 - p.idleThrottle) * c;
	}
}
