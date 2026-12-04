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
}
