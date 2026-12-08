package net.blockflight.physics;

import java.util.List;

/** Built-in drone profiles. */
public final class Presets {
	private Presets() {
	}

	public static List<DroneProfile> all() {
		return List.of(freestyle5(), racer5(), cinewhoop3(), tinyWhoop(), longRange7());
	}

	public static DroneProfile freestyle5() {
		return new DroneProfile();
	}

	public static DroneProfile racer5() {
		DroneProfile p = new DroneProfile();
		p.name = "5\" Racer";
		p.massGrams = 520;
		p.motorThrustGrams = 1900;
		p.motorResponseMs = 25;
		p.angularResponseMs = 22;
		p.propPitchSpeed = 55;
		p.propEfficiencyFalloff = 0.5;
		p.airFriction = 0.32;
		p.airGrip = 1.7;
		p.cameraAngle = 45;
		p.rollRates = new AxisRates(1.0, 0.75, 0.1);
		p.pitchRates = new AxisRates(1.0, 0.75, 0.1);
		p.yawRates = new AxisRates(1.0, 0.65, 0.0);
		p.batteryCapacityMah = 1100;
		p.batteryMaxCurrentA = 150;
		return p;
	}

	public static DroneProfile cinewhoop3() {
		DroneProfile p = new DroneProfile();
		p.name = "3\" Cinewhoop";
		p.massGrams = 330;
		p.motorThrustGrams = 520;
		p.motorResponseMs = 45;
		p.angularResponseMs = 40;
		p.propPitchSpeed = 28;
		p.propEfficiencyFalloff = 0.6;
		p.airFriction = 0.9;
		p.airGrip = 1.2;
		p.topDrag = 2.6;
		p.hitboxSize = 0.17;
		p.bounciness = 0.35;
		p.crashThreshold = 9;
		p.cameraAngle = 15;
		p.fov = 100;
		p.propWash = 0.45;
		p.rollRates = new AxisRates(0.9, 0.6, 0.2);
		p.pitchRates = new AxisRates(0.9, 0.6, 0.2);
		p.yawRates = new AxisRates(0.9, 0.5, 0.1);
		p.batteryCells = 4;
		p.batteryCapacityMah = 850;
		p.batteryMaxCurrentA = 50;
		p.batteryResistanceMilliohm = 40;
		return p;
	}

	public static DroneProfile tinyWhoop() {
		DroneProfile p = new DroneProfile();
		p.name = "Tiny Whoop";
		p.massGrams = 32;
		p.motorThrustGrams = 25;
		p.motorResponseMs = 30;
		p.angularResponseMs = 35;
		p.propPitchSpeed = 14;
		p.propEfficiencyFalloff = 0.65;
		p.airFriction = 0.12;
		p.airGrip = 1.1;
		p.topDrag = 2.2;
		p.hitboxSize = 0.08;
		p.bounciness = 0.4;
		p.crashThreshold = 30;
		p.invincible = true;
		p.cameraAngle = 10;
		p.fov = 105;
		p.propWash = 0.15;
		p.rollRates = new AxisRates(1.0, 0.65, 0.1);
		p.pitchRates = new AxisRates(1.0, 0.65, 0.1);
		p.yawRates = new AxisRates(1.0, 0.6, 0.0);
		p.batteryCells = 1;
		p.batteryCapacityMah = 300;
		p.batteryMaxCurrentA = 16;
		p.batteryResistanceMilliohm = 35;
		return p;
	}

	public static DroneProfile longRange7() {
		DroneProfile p = new DroneProfile();
		p.name = "7\" Long Range";
		p.massGrams = 1050;
		p.motorThrustGrams = 1800;
		p.motorResponseMs = 55;
		p.angularResponseMs = 45;
		p.propPitchSpeed = 50;
		p.propEfficiencyFalloff = 0.5;
		p.airFriction = 0.45;
		p.airGrip = 1.3;
		p.hitboxSize = 0.33;
		p.cameraAngle = 20;
		p.propWash = 0.2;
		p.rateType = RateType.ACTUAL;
		p.rollRates = new AxisRates(150, 500, 0.5);
		p.pitchRates = new AxisRates(150, 500, 0.5);
		p.yawRates = new AxisRates(150, 400, 0.4);
		p.batteryCapacityMah = 3000;
		p.batteryMaxCurrentA = 90;
		p.batteryResistanceMilliohm = 40;
		return p;
	}

	/**
	 * Brings a profile saved by an older version up to date. Returns true if it changed (so it should be saved).
	 * Profiles from before 0.4.0 get the battery of the preset with the same name, or one that suits their weight.
	 */
	public static boolean upgrade(DroneProfile p) {
		if (p.version >= DroneProfile.CURRENT_VERSION) {
			return false;
		}
		if (p.version < 2) {
			DroneProfile preset = all().stream().filter(x -> x.name.equals(p.name)).findFirst().orElse(null);
			if (preset != null) {
				p.batteryCells = preset.batteryCells;
				p.batteryCapacityMah = preset.batteryCapacityMah;
				p.batteryMaxCurrentA = preset.batteryMaxCurrentA;
				p.batteryResistanceMilliohm = preset.batteryResistanceMilliohm;
			} else {
				Battery.fitTo(p);
			}
		}
		p.version = DroneProfile.CURRENT_VERSION;
		return true;
	}
}
