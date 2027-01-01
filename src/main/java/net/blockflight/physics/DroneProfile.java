package net.blockflight.physics;

/**
 * Every tunable of a drone: physics ("Uncrashed-style"), rates, throttle, camera.
 * Serialized as JSON by Gson, so fields are public and have defaults.
 * Units: SI, 1 block = 1 meter.
 */
public final class DroneProfile {
	/** 2 = has a battery (0.4.0). In older files, what they lack has the values below. */
	public static final int CURRENT_VERSION = 2;
	public int version = CURRENT_VERSION;
	public String name = "5\" Freestyle";

	// --- Drone ---
	/** All-up weight in grams. */
	public double massGrams = 650;
	/** Maximum static thrust of ONE motor in grams. */
	public double motorThrustGrams = 1600;
	/** Motor spool time constant (ms). */
	public double motorResponseMs = 35;
	/** How quickly the quad reaches the commanded rotation rate (ms). */
	public double angularResponseMs = 28;
	/** Axial airspeed (m/s) at which the props have lost {@link #propEfficiencyFalloff} of their thrust. */
	public double propPitchSpeed = 45;
	/** Fraction of thrust lost at {@link #propPitchSpeed}. 0 = props never lose thrust. */
	public double propEfficiencyFalloff = 0.55;
	/** Overall drag coefficient ("air friction"). */
	public double airFriction = 0.40;
	/** Sideways drag multiplier: higher values make the quad carve instead of sliding. */
	public double airGrip = 1.5;
	/** Drag multiplier for air flowing through the prop disks (body up/down). */
	public double topDrag = 2.0;
	/** How wide (blocks) it is when it touches blocks, and 40% of that high: the {@link TiltBox}. Not what can be shot. */
	public double hitboxSize = 0.25;
	/** Restitution when hitting blocks, 0..1. */
	public double bounciness = 0.25;
	/** Impact speed (m/s) above which the quad crashes and disarms. */
	public double crashThreshold = 11;
	/** If true, impacts never disarm. */
	public boolean invincible = false;
	/** If true, flying into water does not disarm. */
	public boolean waterproof = false;

	// --- Battery (see Battery) ---
	/** Simulate the LiPo: voltage sag, drain, and the motors cutting out when it's empty. */
	public boolean batteryEnabled = true;
	/** Cells in series (1S..8S). */
	public int batteryCells = 6;
	public double batteryCapacityMah = 1300;
	/** Current at full throttle (A). */
	public double batteryMaxCurrentA = 120;
	/** Internal resistance of the whole pack (mOhm): more = more sag under load. */
	public double batteryResistanceMilliohm = 30;
	/** "LOW BATTERY" warning below this much charge (%). */
	public double lowBatteryPercent = 25;

	// --- Prop damage ---
	/** Hard hits chip the props: less thrust, vibration, and a broken prop can't be flown. */
	public boolean propDamage = true;
	/** Impact speed (m/s) a prop survives undamaged. */
	public double propToughness = 6;
	/**
	 * Extra power a strong video transmitter draws from the pack while armed (watts, see {@link Vtx#extraWatts}). Set
	 * per flight from the drone's VTX, never saved with the profile.
	 */
	public transient double vtxExtraWatts;

	// --- World ---
	public double gravity = 9.81;
	/** Strength of prop-wash wobble when descending through your own wash, 0..1. */
	public double propWash = 0.3;
	/** Of {@link #massGrams}, what {@link #withPayload} added on top of the drone (grams). Never saved. */
	public transient double payloadGrams;

	// --- Camera ---
	/** Camera uptilt in degrees. */
	public double cameraAngle = 30;
	/** Horizontal field of view in degrees. */
	public double fov = 110;
	/** Throttle-dependent camera vibration, 0..1. */
	public double cameraShake = 0.15;

	// --- Rates ---
	public RateType rateType = RateType.BETAFLIGHT;
	public AxisRates rollRates = new AxisRates(1.0, 0.70, 0.0);
	public AxisRates pitchRates = new AxisRates(1.0, 0.70, 0.0);
	public AxisRates yawRates = new AxisRates(1.0, 0.70, 0.0);

	// --- Throttle ---
	public double throttleMid = 0.5;
	/** What the curve gives at {@link #throttleMid}, 0..1, with the curve of Betaflight 2025.12 and newer. Below 0: the older curve, which has no such point. */
	public double throttleHover = -1;
	public double throttleExpo = 0.0;
	public double throttleLimit = 1.0;
	/** Motor idle when armed (air mode), 0..1. */
	public double idleThrottle = 0.05;

	// --- Angle (self-level) mode ---
	public double maxAngle = 55;
	public double selfLevelStrength = 6.0;

	public double massKg() {
		return massGrams / 1000.0;
	}

	/** Total maximum static thrust in Newtons (4 motors). */
	public double maxThrustNewtons() {
		return 4 * motorThrustGrams / 1000.0 * 9.81;
	}

	public double thrustToWeight() {
		return (4 * motorThrustGrams) / massGrams;
	}

	public double hitboxHeight() {
		return hitboxSize * 0.4;
	}

	public void setRateType(RateType type) {
		if (type != rateType) {
			rateType = type;
			rollRates = type.defaults();
			pitchRates = type.defaults();
			yawRates = type.defaults();
		}
	}

	/** Fills in anything Gson left null (e.g. older config files). */
	public DroneProfile sanitize() {
		if (name == null) name = "Unnamed";
		if (rateType == null) rateType = RateType.BETAFLIGHT;
		if (rollRates == null) rollRates = rateType.defaults();
		if (pitchRates == null) pitchRates = rateType.defaults();
		if (yawRates == null) yawRates = rateType.defaults();
		massGrams = Math.max(1, massGrams);
		hitboxSize = Rates.clamp(hitboxSize, 0.05, 1.0);
		throttleMid = Rates.clamp(throttleMid, 0.05, 0.95);
		throttleHover = throttleHover >= 0 ? Math.min(1, throttleHover) : -1;
		batteryCells = Math.max(1, Math.min(8, batteryCells));
		batteryCapacityMah = finite(batteryCapacityMah, 1300, 50, 30000);
		batteryMaxCurrentA = finite(batteryMaxCurrentA, 120, 1, 500);
		batteryResistanceMilliohm = finite(batteryResistanceMilliohm, 30, 0, 1000);
		lowBatteryPercent = finite(lowBatteryPercent, 25, 0, 90);
		propToughness = finite(propToughness, 6, 0.5, 100);
		return this;
	}

	private static double finite(double v, double fallback, double min, double max) {
		return Double.isFinite(v) ? Rates.clamp(v, min, max) : fallback;
	}

	/**
	 * A copy carrying {@code grams} of extra mass: heavier, and slower to rotate because of the added inertia.
	 * This profile is left unchanged.
	 */
	public DroneProfile withPayload(double grams) {
		DroneProfile p = copy();
		if (grams > 0) {
			p.angularResponseMs = angularResponseMs * Math.sqrt((massGrams + grams) / massGrams);
			p.massGrams = massGrams + grams;
			p.payloadGrams = payloadGrams + grams;
		}
		return p;
	}

	/**
	 * A copy that flies on another drone's hardware: weight, motors, drag, size, crash behaviour (invincible,
	 * waterproof), pack, props and whether the battery and prop damage are simulated come from {@code hw} (a
	 * {@link Frame}'s, as the server set it), while the pilot's own settings stay: rates, throttle, camera, angle mode
	 * and the low-battery warning. This profile is left unchanged.
	 */
	public DroneProfile withHardware(DroneProfile hw) {
		DroneProfile p = copy();
		p.massGrams = hw.massGrams;
		p.motorThrustGrams = hw.motorThrustGrams;
		p.motorResponseMs = hw.motorResponseMs;
		p.angularResponseMs = hw.angularResponseMs;
		p.propPitchSpeed = hw.propPitchSpeed;
		p.propEfficiencyFalloff = hw.propEfficiencyFalloff;
		p.airFriction = hw.airFriction;
		p.airGrip = hw.airGrip;
		p.topDrag = hw.topDrag;
		p.hitboxSize = hw.hitboxSize;
		p.bounciness = hw.bounciness;
		p.crashThreshold = hw.crashThreshold;
		p.invincible = hw.invincible;
		p.waterproof = hw.waterproof;
		p.gravity = hw.gravity;
		p.propWash = hw.propWash;
		p.batteryEnabled = hw.batteryEnabled;
		p.batteryCells = hw.batteryCells;
		p.batteryCapacityMah = hw.batteryCapacityMah;
		p.batteryMaxCurrentA = hw.batteryMaxCurrentA;
		p.batteryResistanceMilliohm = hw.batteryResistanceMilliohm;
		p.propDamage = hw.propDamage;
		p.propToughness = hw.propToughness;
		return p;
	}

	public DroneProfile copy() {
		DroneProfile p = new DroneProfile();
		p.version = version;
		p.name = name;
		p.massGrams = massGrams;
		p.motorThrustGrams = motorThrustGrams;
		p.motorResponseMs = motorResponseMs;
		p.angularResponseMs = angularResponseMs;
		p.propPitchSpeed = propPitchSpeed;
		p.propEfficiencyFalloff = propEfficiencyFalloff;
		p.airFriction = airFriction;
		p.airGrip = airGrip;
		p.topDrag = topDrag;
		p.hitboxSize = hitboxSize;
		p.bounciness = bounciness;
		p.crashThreshold = crashThreshold;
		p.invincible = invincible;
		p.waterproof = waterproof;
		p.gravity = gravity;
		p.propWash = propWash;
		p.cameraAngle = cameraAngle;
		p.fov = fov;
		p.cameraShake = cameraShake;
		p.rateType = rateType;
		p.rollRates = rollRates.copy();
		p.pitchRates = pitchRates.copy();
		p.yawRates = yawRates.copy();
		p.throttleMid = throttleMid;
		p.throttleHover = throttleHover;
		p.throttleExpo = throttleExpo;
		p.throttleLimit = throttleLimit;
		p.idleThrottle = idleThrottle;
		p.maxAngle = maxAngle;
		p.selfLevelStrength = selfLevelStrength;
		p.batteryEnabled = batteryEnabled;
		p.batteryCells = batteryCells;
		p.batteryCapacityMah = batteryCapacityMah;
		p.batteryMaxCurrentA = batteryMaxCurrentA;
		p.batteryResistanceMilliohm = batteryResistanceMilliohm;
		p.lowBatteryPercent = lowBatteryPercent;
		p.propDamage = propDamage;
		p.propToughness = propToughness;
		p.vtxExtraWatts = vtxExtraWatts;
		p.payloadGrams = payloadGrams;
		return p;
	}
}
