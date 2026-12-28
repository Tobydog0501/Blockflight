package net.blockflight.physics;

/** Betaflight's throttle curve (thr_mid, thr_expo, and thr_hover from 2025.12 on) plus limit and idle. */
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

	/**
	 * The curve since Betaflight 2025.12: at {@code mid} the output is {@code hover}, wherever that is. More expo makes it flatter around that point. In and out
	 * are in [0, 1].
	 */
	public static double hoverCurve(double throttle, double mid, double hover, double expo) {
		double x = Rates.clamp(throttle, 0, 1);
		if (x <= mid) {
			return mid <= 0 ? hover : bend(x / mid, 0, hover * 0.5 * (1 + expo), hover);
		}
		return bend((x - mid) / (1 - mid), hover, 1 + (hover - 1) * 0.5 * (1 + expo), 1);
	}

	/** A quadratic Bezier curve whose middle point is halfway along the stick, so {@code t} is simply how far the stick is. */
	private static double bend(double t, double from, double middle, double to) {
		return (1 - t) * (1 - t) * from + 2 * (1 - t) * t * middle + t * t * to;
	}

	/** What the pilot's curve makes of the stick, in [0, 1]. */
	public static double shaped(double throttle, DroneProfile p) {
		return p.throttleHover >= 0 ? hoverCurve(throttle, p.throttleMid, p.throttleHover, p.throttleExpo) : curve(throttle, p.throttleMid, p.throttleExpo);
	}

	/** Final motor command for an armed drone: idle + curve scaled by the throttle limit. */
	public static double motorCommand(double throttle, DroneProfile p) {
		double c = shaped(throttle, p) * p.throttleLimit;
		return p.idleThrottle + (1 - p.idleThrottle) * c;
	}
}
