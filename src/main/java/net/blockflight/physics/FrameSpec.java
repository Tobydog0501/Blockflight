package net.blockflight.physics;

/**
 * One frame's hardware as the server sets it (config/blockflight-server.json, "frames"): what a drone entity of that
 * size weighs, lifts, how it flies through the air, what it survives, the LiPo it takes and how much payload it can
 * carry. Pilots still bring their own rates, throttle, camera and angle mode (see {@link DroneProfile#withHardware}).
 * Serialized by Gson, so fields are public. Units as in {@link DroneProfile}.
 */
public final class FrameSpec {
	public double massGrams;
	public double motorThrustGrams;
	public double motorResponseMs;
	public double angularResponseMs;
	public double propPitchSpeed;
	public double propEfficiencyFalloff;
	public double airFriction;
	public double airGrip;
	public double topDrag;
	public double hitboxSize;
	public double bounciness;
	public double crashThreshold;
	public boolean invincible;
	public boolean waterproof;
	public double gravity;
	public double propWash;
	/** Off: the pack never drains or sags. A LiPo is still needed to arm. */
	public boolean batteryEnabled;
	public int batteryCells;
	public double batteryCapacityMah;
	public double batteryMaxCurrentA;
	public double batteryResistanceMilliohm;
	public boolean propDamage;
	public double propToughness;
	/** The heaviest warhead, or dropper load, it can lift (grams). 0 = no warheads or dropper. */
	public double maxPayloadGrams;
	/** The video transmitter it comes with ({@link Vtx#id}); a better one can be fitted as a part. */
	public String vtx = Vtx.MW400.id;

	/** The frame's built-in hardware (its preset) and payload limit. */
	public static FrameSpec defaults(Frame frame) {
		FrameSpec s = of(frame.defaultHardware());
		s.maxPayloadGrams = frame.defaultMaxPayloadGrams;
		s.vtx = frame.defaultVtx.id;
		return s;
	}

	/** The hardware part of a profile (no payload limit). */
	public static FrameSpec of(DroneProfile p) {
		FrameSpec s = new FrameSpec();
		s.massGrams = p.massGrams;
		s.motorThrustGrams = p.motorThrustGrams;
		s.motorResponseMs = p.motorResponseMs;
		s.angularResponseMs = p.angularResponseMs;
		s.propPitchSpeed = p.propPitchSpeed;
		s.propEfficiencyFalloff = p.propEfficiencyFalloff;
		s.airFriction = p.airFriction;
		s.airGrip = p.airGrip;
		s.topDrag = p.topDrag;
		s.hitboxSize = p.hitboxSize;
		s.bounciness = p.bounciness;
		s.crashThreshold = p.crashThreshold;
		s.invincible = p.invincible;
		s.waterproof = p.waterproof;
		s.gravity = p.gravity;
		s.propWash = p.propWash;
		s.batteryEnabled = p.batteryEnabled;
		s.batteryCells = p.batteryCells;
		s.batteryCapacityMah = p.batteryCapacityMah;
		s.batteryMaxCurrentA = p.batteryMaxCurrentA;
		s.batteryResistanceMilliohm = p.batteryResistanceMilliohm;
		s.propDamage = p.propDamage;
		s.propToughness = p.propToughness;
		return s;
	}

	/** A profile with this hardware (the rest at its defaults), named {@code name}. */
	public DroneProfile toProfile(String name) {
		DroneProfile p = new DroneProfile();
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
		p.batteryEnabled = batteryEnabled;
		p.batteryCells = batteryCells;
		p.batteryCapacityMah = batteryCapacityMah;
		p.batteryMaxCurrentA = batteryMaxCurrentA;
		p.batteryResistanceMilliohm = batteryResistanceMilliohm;
		p.propDamage = propDamage;
		p.propToughness = propToughness;
		return p;
	}

	/** Keeps every value finite and in a range the physics copes with; a value that isn't a number gets {@code fallback}'s. */
	public FrameSpec sanitize(FrameSpec fallback) {
		massGrams = clamp(massGrams, fallback.massGrams, 20, 10000);
		motorThrustGrams = clamp(motorThrustGrams, fallback.motorThrustGrams, 1, 20000);
		motorResponseMs = clamp(motorResponseMs, fallback.motorResponseMs, 5, 500);
		angularResponseMs = clamp(angularResponseMs, fallback.angularResponseMs, 5, 500);
		propPitchSpeed = clamp(propPitchSpeed, fallback.propPitchSpeed, 5, 150);
		propEfficiencyFalloff = clamp(propEfficiencyFalloff, fallback.propEfficiencyFalloff, 0, 0.95);
		airFriction = clamp(airFriction, fallback.airFriction, 0.02, 5);
		airGrip = clamp(airGrip, fallback.airGrip, 0.5, 5);
		topDrag = clamp(topDrag, fallback.topDrag, 0.5, 8);
		hitboxSize = clamp(hitboxSize, fallback.hitboxSize, 0.05, 1.0);
		bounciness = clamp(bounciness, fallback.bounciness, 0, 0.95);
		crashThreshold = clamp(crashThreshold, fallback.crashThreshold, 2, 100);
		gravity = clamp(gravity, fallback.gravity, 0, 30);
		propWash = clamp(propWash, fallback.propWash, 0, 1);
		batteryCells = Math.max(1, Math.min(8, batteryCells));
		batteryCapacityMah = clamp(batteryCapacityMah, fallback.batteryCapacityMah, 50, 30000);
		batteryMaxCurrentA = clamp(batteryMaxCurrentA, fallback.batteryMaxCurrentA, 1, 500);
		batteryResistanceMilliohm = clamp(batteryResistanceMilliohm, fallback.batteryResistanceMilliohm, 0, 1000);
		propToughness = clamp(propToughness, fallback.propToughness, 0.5, 100);
		maxPayloadGrams = clamp(maxPayloadGrams, fallback.maxPayloadGrams, 0, MAX_PAYLOAD_GRAMS);
		Vtx known = Vtx.byId(vtx, null);
		if (known == null || known == Vtx.FIBER) vtx = fallback.vtx; // (a frame doesn't come with a spool)
		return this;
	}

	/** The highest payload limit a server can give a frame (grams). */
	public static final double MAX_PAYLOAD_GRAMS = 10000;

	private static double clamp(double v, double fallback, double min, double max) {
		return Double.isFinite(v) ? Math.max(min, Math.min(max, v)) : fallback;
	}

	public FrameSpec copy() {
		FrameSpec s = of(toProfile(""));
		s.maxPayloadGrams = maxPayloadGrams;
		s.vtx = vtx;
		return s;
	}

	/** The video transmitter it comes with. */
	public Vtx vtx() {
		Vtx v = Vtx.byId(vtx, Vtx.MW400);
		return v != null ? v : Vtx.MW400;
	}
}
