package net.blockflight.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AccuracyTest {
	@Test
	void hundredIsVanilla() {
		assertEquals(1F, Accuracy.spreadScale(100), 1e-6);
		assertEquals(1.0, Accuracy.leadScale(100), 1e-9);
	}

	@Test
	void lowerSpreadsMoreAndLeadsLess() {
		assertEquals(4F, Accuracy.spreadScale(0), 1e-6);
		assertEquals(0.0, Accuracy.leadScale(0), 1e-9);
		assertEquals(2.5F, Accuracy.spreadScale(50), 1e-6);
		assertEquals(0.5, Accuracy.leadScale(50), 1e-9);
	}

	@Test
	void higherTightensTheSpreadWithAFullLead() {
		assertEquals(0.5F, Accuracy.spreadScale(150), 1e-6);
		assertEquals(0F, Accuracy.spreadScale(200), 1e-6);
		assertEquals(1.0, Accuracy.leadScale(200), 1e-9);
	}

	@Test
	void outOfRangeIsClamped() {
		assertEquals(4F, Accuracy.spreadScale(-50), 1e-6);
		assertEquals(0F, Accuracy.spreadScale(500), 1e-6);
	}
}
