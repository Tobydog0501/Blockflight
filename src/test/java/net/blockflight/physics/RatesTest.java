package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RatesTest {
	@Test
	void betaflightFullStick() {
		// rc 1.0, super 0.70, expo 0 -> 200 / (1 - 0.7) = 666.7 deg/s
		assertEquals(666.67, Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.70, 0), 1.0), 0.01);
		assertEquals(-666.67, Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.70, 0), -1.0), 0.01);
	}

	@Test
	void betaflightCenterIsZeroAndLinearWithoutSuper() {
		assertEquals(0, Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.7, 0.3), 0), 1e-9);
		assertEquals(100, Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.0, 0.0), 0.5), 1e-9);
	}

	@Test
	void betaflightExpoSoftensCenter() {
		double noExpo = Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.7, 0.0), 0.3);
		double expo = Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.7, 0.5), 0.3);
		assertEquals(true, expo < noExpo);
		// Full stick is unaffected by expo.
		assertEquals(666.67, Rates.rate(RateType.BETAFLIGHT, new AxisRates(1.0, 0.7, 0.5), 1.0), 0.01);
	}

	@Test
	void actualRatesHitCenterAndMax() {
		AxisRates r = new AxisRates(200, 670, 0.54);
		assertEquals(670, Rates.rate(RateType.ACTUAL, r, 1.0), 1e-6);
		// Slope at center equals center sensitivity.
		assertEquals(200 * 0.001, Rates.rate(RateType.ACTUAL, r, 0.001), 0.001);
	}

	@Test
	void kissFullStick() {
		// rc 1.0 (-> 0.1), rate 0.7, curve 0 -> 2000 * 0.1 / 0.3 = 666.7
		assertEquals(666.67, Rates.rate(RateType.KISS, new AxisRates(1.0, 0.7, 0), 1.0), 0.01);
	}

	@Test
	void rateLimit() {
		assertEquals(Rates.SETPOINT_RATE_LIMIT, Rates.rate(RateType.BETAFLIGHT, new AxisRates(2.55, 0.99, 0), 1.0), 1e-9);
	}

	@Test
	void stickForIsTheWayBack() {
		for (RateType type : RateType.values()) {
			for (AxisRates r : new AxisRates[] {type.defaults(), type == RateType.ACTUAL ? new AxisRates(120, 300, 0.4) : type == RateType.QUICK ? new AxisRates(0.6, 300, 0.4)
				: type == RateType.RACEFLIGHT ? new AxisRates(200, 0.5, 0.9) : new AxisRates(0.9, 0.5, 0.3)}) {
				for (double stick = -1; stick <= 1.0001; stick += 0.05) {
					double rate = Rates.rate(type, r, stick);
					assertEquals(rate, Rates.rate(type, r, Rates.stickFor(type, r, rate)), 0.01, type + " at " + stick);
				}
				assertEquals(1, Rates.stickFor(type, r, 5000), 1e-9, type + ": more than there is");
				assertEquals(-1, Rates.stickFor(type, r, -5000), 1e-9);
				assertEquals(0, Rates.stickFor(type, r, 0), 1e-9);
			}
		}
	}

	/** As in Betaflight's rc.c, with its whole numbers: rcRates, rates, rcExpo. */
	private static double raceflight(int rcRate, int rate, int expo, double x) {
		double c = (1 + 0.01 * expo * (x * x - 1)) * x;
		return 10.0 * rcRate * c * (1 + Math.abs(x) * rate * 0.01);
	}

	private static double quick(int rcRate, int rate, int expo, double x) {
		double rc = rcRate * 2;
		double max = Math.max(rate * 10, rc);
		double config = (max / rc - 1) / (max / rc);
		double abs = Math.abs(x);
		double curve = abs * abs * abs * expo / 100.0 + abs * (1 - expo / 100.0);
		return x * rc / Math.max(0.01, Math.min(1, 1 - curve * config));
	}

	@Test
	void raceflightAndQuickAreBetaflights() {
		for (double x = -1; x <= 1.0001; x += 0.05) {
			assertEquals(raceflight(37, 80, 50, x), Rates.rate(RateType.RACEFLIGHT, new AxisRates(370, 0.80, 0.50), x), 1e-6);
			assertEquals(quick(100, 67, 0, x), Rates.rate(RateType.QUICK, new AxisRates(1.0, 670, 0), x), 1e-6);
			assertEquals(quick(120, 90, 35, x), Rates.rate(RateType.QUICK, new AxisRates(1.2, 900, 0.35), x), 1e-6);
		}
		// Slower at the end than in the middle isn't possible: then it's the RC rate all the way.
		assertEquals(400, Rates.rate(RateType.QUICK, new AxisRates(2.0, 300, 0), 1), 1e-6);
		assertEquals(370 * 1.8, Rates.maxRate(RateType.RACEFLIGHT, new AxisRates(370, 0.80, 0.50)), 1e-6);
	}

	@Test
	void everyKindHasSensibleDefaults() {
		for (RateType t : RateType.values()) {
			double most = Rates.maxRate(t, t.defaults());
			assertEquals(true, most > 600 && most < 700, t + ": " + most);
			double[] range = t.ranges();
			AxisRates d = t.defaults();
			assertEquals(true, d.a >= range[0] && d.a <= range[1] && d.b >= range[2] && d.b <= range[3] && d.c >= range[4] && d.c <= range[5], t.name());
		}
	}
}
