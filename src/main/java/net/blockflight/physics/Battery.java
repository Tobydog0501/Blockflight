package net.blockflight.physics;

/**
 * LiPo pack model: open-circuit voltage by state of charge, voltage sag under load (internal resistance), capacity
 * drain, and the motor power that the voltage allows. The pack state lives in {@link DroneState}; the pack itself
 * (cells, capacity, current, resistance) in {@link DroneProfile}.
 */
public final class Battery {
	/**
	 * A nearly flat pack (below {@link #CRITICAL_CHARGE}) that sags below this (per cell) for {@link #CUTOFF_SECONDS}
	 * is spent: the motors cut. A fuller pack that sags this far only loses power.
	 */
	public static final double CUTOFF_CELL_V = 3.0;
	public static final double CUTOFF_SECONDS = 0.5;
	/**
	 * The profile's motor thrust is rated at this voltage per cell (mid-pack, under load). A fresh pack spins the
	 * motors faster and has more punch; a tired one has less.
	 */
	public static final double REFERENCE_CELL_V = 3.9;
	/** Flight controller, receiver and video transmitter, while armed. */
	public static final double ELECTRONICS_A = 0.3;
	/** "LAND NOW" below this much charge (the "LOW BATTERY" level is the profile's). */
	public static final double CRITICAL_CHARGE = 0.10;
	/** Seconds for the pack voltage to follow the load (sag isn't quite instant). */
	private static final double VOLTAGE_LAG_S = 0.1;
	private static final double VOLTAGE_K = 1.0 - Math.exp(-DronePhysics.DT / VOLTAGE_LAG_S);

	/** Resting (open-circuit) voltage of one LiPo cell at a state of charge. */
	private static final double[] SOC = {0, 0.05, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0};
	private static final double[] OCV = {3.27, 3.50, 3.60, 3.70, 3.75, 3.79, 3.83, 3.87, 3.92, 3.98, 4.07, 4.20};

	private Battery() {
	}

	/** Resting voltage of one cell at a state of charge (0..1). */
	public static double cellVoltage(double charge) {
		double c = Math.max(0, Math.min(1, charge));
		for (int i = 1; i < SOC.length; i++) {
			if (c <= SOC[i]) {
				double t = (c - SOC[i - 1]) / (SOC[i] - SOC[i - 1]);
				return OCV[i - 1] + (OCV[i] - OCV[i - 1]) * t;
			}
		}
		return OCV[OCV.length - 1];
	}

	/**
	 * Current drawn (A) at a motor output (0..1) while armed. Power grows roughly with RPM cubed; the electronics add a
	 * little, and a strong video transmitter ({@link DroneProfile#vtxExtraWatts}) its power over the pack voltage.
	 */
	public static double current(DroneProfile p, double motor) {
		double m = Math.max(0, Math.min(1, motor));
		return p.batteryMaxCurrentA * (0.1 * m + 0.9 * m * m * m) + ELECTRONICS_A + vtxCurrent(p);
	}

	/** What a strong video transmitter adds to the current (A), at the pack's nominal voltage. */
	public static double vtxCurrent(DroneProfile p) {
		return Math.max(0, p.vtxExtraWatts) / (Math.max(1, p.batteryCells) * REFERENCE_CELL_V);
	}

	/** Pack voltage at rest (no load). */
	public static double restingVoltage(DroneState s, DroneProfile p) {
		return p.batteryCells * cellVoltage(s.batteryCharge);
	}

	/**
	 * Advances the pack by one physics step: drains it by the current the motors draw, and updates the sagging
	 * voltage. Returns true in the step it goes empty (latched in {@link DroneState#batteryEmpty} until refilled).
	 */
	static boolean step(DroneState s, DroneProfile p, double dt) {
		double current = s.armed && !s.batteryEmpty ? current(p, s.motor) : 0;
		s.batteryCurrent = current;
		double mah = current * dt / 3.6;
		s.batteryDrawnMah += mah;
		s.batteryCharge = Math.max(0, s.batteryCharge - mah / Math.max(1, p.batteryCapacityMah));
		double target = Math.max(0, restingVoltage(s, p) - current * p.batteryResistanceMilliohm / 1000.0);
		s.batteryVoltage = s.batteryVoltage <= 0 ? target : s.batteryVoltage + (target - s.batteryVoltage) * VOLTAGE_K;
		boolean collapsing = s.batteryCharge < CRITICAL_CHARGE && s.batteryVoltage < CUTOFF_CELL_V * p.batteryCells;
		s.batteryLowSeconds = collapsing ? s.batteryLowSeconds + dt : 0;
		if (!s.batteryEmpty && (s.batteryCharge <= 0 || s.batteryLowSeconds >= CUTOFF_SECONDS)) {
			s.batteryEmpty = true;
			return true;
		}
		return false;
	}

	/** Thrust multiplier from the pack voltage: motor speed follows voltage and thrust follows speed squared. */
	static double thrustScale(DroneState s, DroneProfile p) {
		double v = s.batteryVoltage > 0 ? s.batteryVoltage : restingVoltage(s, p);
		double r = v / (REFERENCE_CELL_V * p.batteryCells);
		return r * r;
	}

	/** A fresh, full pack (also clears the cut-off). */
	public static void refill(DroneState s) {
		setCharge(s, 1.0);
	}

	/** Plugs in a pack with this much charge (0..1). */
	public static void setCharge(DroneState s, double charge) {
		s.batteryCharge = Double.isFinite(charge) ? Math.max(0, Math.min(1, charge)) : 1.0;
		s.batteryDrawnMah = 0;
		s.batteryVoltage = 0;
		s.batteryCurrent = 0;
		s.batteryLowSeconds = 0;
		s.batteryEmpty = s.batteryCharge <= 0;
	}

	/** Current (A) while hovering with a full pack, for the settings screen. */
	public static double hoverCurrent(DroneProfile p) {
		return current(p, DronePhysics.hoverMotorFraction(p) / (cellVoltage(1.0) / REFERENCE_CELL_V));
	}

	/** Minutes a full pack lasts at a steady current. */
	public static double minutesAt(DroneProfile p, double amps) {
		return p.batteryCapacityMah / 1000.0 / Math.max(0.01, amps) * 60.0;
	}

	/** A pack that suits a drone of this weight and thrust: for profiles made before batteries existed. */
	public static void fitTo(DroneProfile p) {
		if (p.massGrams < 60) {
			p.batteryCells = 1;
			p.batteryCapacityMah = 300;
			p.batteryResistanceMilliohm = 35;
		} else if (p.massGrams < 200) {
			p.batteryCells = 2;
			p.batteryCapacityMah = 450;
			p.batteryResistanceMilliohm = 50;
		} else if (p.massGrams < 450) {
			p.batteryCells = 4;
			p.batteryCapacityMah = 850;
			p.batteryResistanceMilliohm = 40;
		} else if (p.massGrams < 900) {
			p.batteryCells = 6;
			p.batteryCapacityMah = 1300;
			p.batteryResistanceMilliohm = 30;
		} else {
			p.batteryCells = 6;
			p.batteryCapacityMah = 3000;
			p.batteryResistanceMilliohm = 40;
		}
		// About 112 A per kg of total thrust on 1S, less on more cells (same power at a higher voltage).
		double thrustKg = 4 * p.motorThrustGrams / 1000.0;
		p.batteryMaxCurrentA = Math.round(Math.max(2, Math.min(250, thrustKg * 112 / p.batteryCells)));
	}
}
