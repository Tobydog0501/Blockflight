package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

	@Test
	void oldProfileWithPresetNameGetsThatPresetsPack() {
		DroneProfile old = Presets.tinyWhoop();
		old.version = 1;
		old.batteryCells = 6;
		old.batteryCapacityMah = 1300;
		assertTrue(Presets.upgrade(old));
		assertEquals(1, old.batteryCells);
		assertEquals(300, old.batteryCapacityMah);
		assertEquals(DroneProfile.CURRENT_VERSION, old.version);
		assertFalse(Presets.upgrade(old), "only once");
	}

	@Test
	void oldCustomProfileGetsAPackForItsWeight() {
		DroneProfile old = new DroneProfile();
		old.version = 1;
		old.name = "My cinewhoop";
		old.massGrams = 300;
		assertTrue(Presets.upgrade(old));
		assertEquals(4, old.batteryCells);
		assertEquals(850, old.batteryCapacityMah);
	}

	@Test
	void currentProfileIsLeftAlone() {
		DroneProfile p = new DroneProfile();
		p.batteryCells = 3;
		assertFalse(Presets.upgrade(p));
		assertEquals(3, p.batteryCells);
	}
}
