package net.blockflight.physics;

/** Stick-to-rotation-rate curves, ported from Betaflight's rc.c. All results are in degrees/second. */
public final class Rates {
	public static final double SETPOINT_RATE_LIMIT = 1998.0;
	private static final double RC_RATE_INCREMENTAL = 14.54;

	private Rates() {
	}

	/** @param stick stick deflection in [-1, 1] */
	public static double rate(RateType type, AxisRates r, double stick) {
		double x = clamp(stick, -1.0, 1.0);
		double abs = Math.abs(x);
		double out = switch (type) {
			case BETAFLIGHT -> betaflight(r, x, abs);
			case ACTUAL -> actual(r, x, abs);
			case KISS -> kiss(r, x, abs);
			case RACEFLIGHT -> raceflight(r, x, abs);
			case QUICK -> quick(r, x, abs);
		};
		return clamp(out, -SETPOINT_RATE_LIMIT, SETPOINT_RATE_LIMIT);
	}

	/** Rate at full stick deflection. */
	public static double maxRate(RateType type, AxisRates r) {
		return rate(type, r, 1.0);
	}

	/** The stick that gives this rate (degrees/second), the inverse of {@link #rate}. Full stick for more than there is. */
	public static double stickFor(RateType type, AxisRates r, double rate) {
		double wanted = Math.abs(rate);
		if (wanted >= maxRate(type, r)) return Math.signum(rate);
		double lo = 0;
		double hi = 1;
		for (int i = 0; i < 24; i++) {
			double mid = (lo + hi) / 2;
			if (rate(type, r, mid) < wanted) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		return Math.signum(rate) * (lo + hi) / 2;
	}

	private static double betaflight(AxisRates r, double x, double abs) {
		double expo = r.c;
		if (expo != 0) {
			x = x * abs * abs * abs * expo + x * (1 - expo);
		}
		double rcRate = r.a;
		if (rcRate > 2.0) {
			rcRate += RC_RATE_INCREMENTAL * (rcRate - 2.0);
		}
		double angleRate = 200.0 * rcRate * x;
		if (r.b != 0) {
			double superFactor = 1.0 / clamp(1.0 - abs * r.b, 0.01, 1.0);
			angleRate *= superFactor;
		}
		return angleRate;
	}

	private static double actual(AxisRates r, double x, double abs) {
		double expo = r.c;
		double expof = abs * (Math.pow(x, 5) * expo + x * (1 - expo));
		double center = r.a;
		double stickMovement = Math.max(0, r.b - center);
		return x * center + stickMovement * expof;
	}

	private static double kiss(AxisRates r, double x, double abs) {
		double curve = r.c;
		double useRates = 1.0 / clamp(1.0 - abs * r.b, 0.01, 1.0);
		double cmd = (x * x * x * curve + x * (1 - curve)) * (r.a / 10.0);
		return 2000.0 * useRates * cmd;
	}

	private static double raceflight(AxisRates r, double x, double abs) {
		return r.a * x * (1 + r.c * (x * x - 1)) * (1 + abs * r.b);
	}

	/** Betaflight's quick rates with their usual expo ({@code quickrates_rc_expo = OFF}). */
	private static double quick(AxisRates r, double x, double abs) {
		double center = Math.max(1e-6, 200 * r.a);
		double most = Math.max(r.b, center);
		double curve = abs * abs * abs * r.c + abs * (1 - r.c);
		return x * center / clamp(1 - curve * (1 - center / most), 0.01, 1);
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}
}
