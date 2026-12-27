package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PresetsTest {
	@Test
	void everyPresetHasABatteryThatHovers() {
		for (DroneProfile p : Presets.all()) {
			assertTrue(p.batteryEnabled, p.name);
			assertEquals(DroneProfile.CURRENT_VERSION, p.version, p.name);
			double minutes = Battery.minutesAt(p, Battery.hoverCurrent(p));
			// Real quads hover for a few minutes (whoops) to a quarter of an hour (long range).
			assertTrue(minutes > 2 && minutes < 30, p.name + ": " + minutes + " min hover");
			assertTrue(Battery.hoverCurrent(p) < p.batteryMaxCurrentA, p.name);
		}
	}
}
