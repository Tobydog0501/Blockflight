package net.blockflight.physics;

/**
 * Three numbers describing one axis' rate curve. Their meaning depends on {@link RateType}
 * (like Betaflight, which stores rc_rate / srate / expo for every rate type):
 * <ul>
 *   <li>BETAFLIGHT: a = RC rate, b = super rate, c = expo</li>
 *   <li>ACTUAL: a = center sensitivity (deg/s), b = max rate (deg/s), c = expo</li>
 *   <li>KISS: a = RC rate, b = rate, c = RC curve</li>
 *   <li>RACEFLIGHT: a = rate (deg/s), b = acro+ (1 = twice the rate at full stick), c = expo</li>
 *   <li>QUICK: a = RC rate, b = max rate (deg/s), c = expo</li>
 * </ul>
 */
public final class AxisRates {
	public double a;
	public double b;
	public double c;

	public AxisRates() {
		this(1.0, 0.7, 0.0);
	}

	public AxisRates(double a, double b, double c) {
		this.a = a;
		this.b = b;
		this.c = c;
	}

	public AxisRates copy() {
		return new AxisRates(a, b, c);
	}
}
