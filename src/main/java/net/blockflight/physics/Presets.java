package net.blockflight.physics;

import java.util.List;

/** Built-in drone profiles. */
public final class Presets {
	private Presets() {
	}

	public static List<DroneProfile> all() {
		return List.of(freestyle5(), racer5(), cinewhoop3(), tinyWhoop(), longRange7(), freestyle3(), heavyLift10());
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
		// 2807 1300KV on 6S with 7" props.
		p.motorThrustGrams = 2000;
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

	/** A 3" freestyle/toothpick: 1404 3800KV motors on a 4S 650 mAh pack, about 250 g all up. */
	public static DroneProfile freestyle3() {
		DroneProfile p = new DroneProfile();
		p.name = "3\" Freestyle";
		p.massGrams = 250;
		p.motorThrustGrams = 550;
		p.motorResponseMs = 30;
		p.angularResponseMs = 30;
		p.propPitchSpeed = 32;
		p.propEfficiencyFalloff = 0.6;
		p.airFriction = 0.35;
		p.airGrip = 1.4;
		p.topDrag = 2.2;
		p.hitboxSize = 0.16;
		p.bounciness = 0.3;
		p.crashThreshold = 10;
		p.cameraAngle = 25;
		p.propWash = 0.35;
		p.rollRates = new AxisRates(1.0, 0.70, 0.1);
		p.pitchRates = new AxisRates(1.0, 0.70, 0.1);
		p.yawRates = new AxisRates(1.0, 0.65, 0.0);
		p.batteryCells = 4;
		p.batteryCapacityMah = 650;
		p.batteryMaxCurrentA = 45;
		p.batteryResistanceMilliohm = 50;
		p.propToughness = 5;
		return p;
	}

	/**
	 * A 10" heavy lifter: 3115 900KV motors (about 4 kg of thrust each on 6S) and a 6S 6000 mAh pack, about 2 kg all
	 * up. Slow to spool and turn, made to carry a payload.
	 */
	public static DroneProfile heavyLift10() {
		DroneProfile p = new DroneProfile();
		p.name = "10\" Heavy Lift";
		p.massGrams = 2000;
		p.motorThrustGrams = 4000;
		p.motorResponseMs = 80;
		p.angularResponseMs = 65;
		p.propPitchSpeed = 38;
		p.propEfficiencyFalloff = 0.5;
		p.airFriction = 0.6;
		p.airGrip = 1.3;
		p.topDrag = 2.4;
		p.hitboxSize = 0.45;
		p.bounciness = 0.2;
		p.crashThreshold = 9;
		p.cameraAngle = 15;
		p.propWash = 0.2;
		p.rateType = RateType.ACTUAL;
		p.rollRates = new AxisRates(120, 360, 0.5);
		p.pitchRates = new AxisRates(120, 360, 0.5);
		p.yawRates = new AxisRates(120, 300, 0.4);
		p.batteryCapacityMah = 6000;
		p.batteryMaxCurrentA = 200;
		p.batteryResistanceMilliohm = 20;
		p.propToughness = 5;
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
