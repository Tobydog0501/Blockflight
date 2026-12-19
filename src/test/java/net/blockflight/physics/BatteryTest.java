package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BatteryTest {
	private static DroneProfile profile() {
		DroneProfile p = Presets.freestyle5();
		p.propWash = 0;
		p.propDamage = false;
		return p;
	}

	private static DroneState armedAt(double y) {
		DroneState s = new DroneState();
		s.resetAt(0, y, 0, 0);
		s.armed = true;
		return s;
	}

	@Test
	void cellVoltageFollowsTheLipoCurve() {
		assertEquals(4.20, Battery.cellVoltage(1.0), 1e-9);
		assertEquals(3.27, Battery.cellVoltage(0.0), 1e-9);
		double last = 0;
		for (int i = 0; i <= 100; i++) {
			double v = Battery.cellVoltage(i / 100.0);
			assertTrue(v >= last, "monotonic at " + i + "%");
			last = v;
		}
		assertEquals(3.83, Battery.cellVoltage(0.5), 1e-9);
	}

	@Test
	void voltageSagsUnderLoad() {
		DroneProfile p = profile();
		DroneState s = armedAt(100);
		DronePhysics phys = new DronePhysics(1);
		FlightInput in = new FlightInput().set(0, 0, 0, 1.0);
		for (int i = 0; i < 250; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		double rest = Battery.restingVoltage(s, p);
		double expected = rest - Battery.current(p, s.motor) * p.batteryResistanceMilliohm / 1000.0;
		assertEquals(expected, s.batteryVoltage, 0.1, "loaded voltage = resting - I*R");
		assertTrue(rest - s.batteryVoltage > 2.5, "a 5\" punch-out sags a 6S pack by volts, sagged only " + (rest - s.batteryVoltage));
	}

	@Test
	void drainMatchesTheCurrentDrawn() {
		DroneProfile p = profile();
		DroneState s = armedAt(100);
		DronePhysics phys = new DronePhysics(1);
		FlightInput in = new FlightInput().set(0, 0, 0, 0.6);
		double expectedMah = 0;
		for (int i = 0; i < 500 * 20; i++) {
			phys.step(s, in, p, Collider.NONE);
			expectedMah += s.batteryCurrent * DronePhysics.DT / 3.6;
		}
		assertEquals(expectedMah, s.batteryDrawnMah, 1e-6);
		assertEquals(1.0 - expectedMah / p.batteryCapacityMah, s.batteryCharge, 1e-9);
		assertTrue(s.batteryDrawnMah > 50, "20 s of flying uses a real amount of the pack: " + s.batteryDrawnMah);
	}

	@Test
	void disarmedDrawsNothing() {
		DroneProfile p = profile();
		DroneState s = armedAt(100);
		s.armed = false;
		DronePhysics phys = new DronePhysics(1);
		for (int i = 0; i < 500; i++) {
			phys.step(s, new FlightInput(), p, Collider.NONE);
		}
		assertEquals(1.0, s.batteryCharge, 1e-12);
		assertEquals(Battery.restingVoltage(s, p), s.batteryVoltage, 1e-9);
	}

	@Test
	void anEmptyPackCutsTheMotors() {
		DroneProfile p = profile();
		p.batteryCapacityMah = 50;
		DroneState s = armedAt(100);
		DronePhysics phys = new DronePhysics(1);
		FlightInput in = new FlightInput().set(0, 0, 0, 0.8);
		int emptyAt = -1;
		for (int i = 0; i < 500 * 20 && emptyAt < 0; i++) {
			if (phys.step(s, in, p, Collider.NONE) == DronePhysics.Event.BATTERY_EMPTY) {
				emptyAt = i;
			}
		}
		assertTrue(emptyAt > 0, "the pack runs out");
		double climbing = s.vel.y;
		assertTrue(s.batteryEmpty);
		for (int i = 0; i < 500; i++) {
			assertEquals(DronePhysics.Event.NONE, phys.step(s, in, p, Collider.NONE), "the event fires once");
		}
		assertTrue(s.motor < 0.01, "motors spun down, motor " + s.motor);
		assertTrue(s.vel.y < climbing - 5, "and the quad drops: " + climbing + " -> " + s.vel.y);
		Battery.refill(s);
		assertFalse(s.batteryEmpty);
		assertEquals(1.0, s.batteryCharge);
	}

	@Test
	void aTiredPackHasLessPunch() {
		DroneProfile p = profile();
		DroneState fresh = new DroneState();
		DroneState tired = new DroneState();
		Battery.setCharge(tired, 0.15);
		assertTrue(Battery.thrustScale(fresh, p) > 1.1, "a full pack is above the rated voltage");
		assertTrue(Battery.thrustScale(tired, p) < 0.9, "a nearly empty one well below it");
	}

	@Test
	void disabledLeavesThePhysicsAlone() {
		DroneProfile on = profile();
		on.batteryEnabled = false;
		DroneState a = armedAt(100);
		DroneState b = armedAt(100);
		Battery.setCharge(b, 0.05); // ignored while the battery is off
		DronePhysics pa = new DronePhysics(3);
		DronePhysics pb = new DronePhysics(3);
		FlightInput in = new FlightInput().set(0.2, 0.3, 0, 0.7);
		for (int i = 0; i < 2000; i++) {
			pa.step(a, in, on, Collider.NONE);
			pb.step(b, in, on, Collider.NONE);
		}
		assertEquals(a.pos.y, b.pos.y, 0);
		assertEquals(0.05, b.batteryCharge, 0);
	}

	@Test
	void aFullPackThatSagsHardKeepsFlying() {
		// Punching out on a high-resistance pack: the voltage sags below the cut-off, but there's plenty left.
		DroneProfile p = profile();
		p.batteryResistanceMilliohm = 400;
		DroneState s = armedAt(100);
		DronePhysics phys = new DronePhysics(1);
		FlightInput in = new FlightInput().set(0, 0, 0, 1);
		for (int i = 0; i < 500 * 2; i++) {
			assertEquals(DronePhysics.Event.NONE, phys.step(s, in, p, Collider.NONE));
		}
		assertTrue(s.batteryVoltage < Battery.CUTOFF_CELL_V * p.batteryCells, "sagged to " + s.batteryVoltage);
		assertFalse(s.batteryEmpty);
	}

	@Test
	void presetsAndFittedPacksSuitTheirDrones() {
		for (DroneProfile p : Presets.all()) {
			double amps = Battery.hoverCurrent(p);
			double minutes = Battery.minutesAt(p, amps);
			assertTrue(minutes > 3 && minutes < 30, p.name + " hovers for " + minutes + " min at " + amps + " A");
		}
		DroneProfile whoop = Presets.tinyWhoop();
		Battery.fitTo(whoop);
		assertEquals(1, whoop.batteryCells);
		DroneProfile five = Presets.freestyle5();
		Battery.fitTo(five);
		assertEquals(6, five.batteryCells);
	}

	@Test
	void aStrongVtxDrawsItsPowerWhileArmed() {
		DroneProfile p = profile();
		double plain = Battery.current(p, 0.3);
		p.vtxExtraWatts = Vtx.GHZ1_3.extraWatts;
		assertEquals(13 / (p.batteryCells * Battery.REFERENCE_CELL_V), Battery.current(p, 0.3) - plain, 1e-9);
		// Disarmed, nothing drains.
		DroneState s = armedAt(5);
		s.armed = false;
		Battery.refill(s);
		Battery.step(s, p, 1.0);
		assertEquals(0, s.batteryCurrent, 1e-9);
		assertEquals(1.0, s.batteryCharge, 1e-12);
		// Armed, it adds to the motors' draw.
		s.armed = true;
		Battery.step(s, p, 1.0);
		assertTrue(s.batteryCurrent > Battery.vtxCurrent(p));
		// Never saved with the profile.
		assertTrue(!new com.google.gson.Gson().toJson(p).contains("vtxExtraWatts"));
	}
}
