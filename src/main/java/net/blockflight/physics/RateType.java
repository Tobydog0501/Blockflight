package net.blockflight.physics;

/** Rate curve families, matching Betaflight's rate types. */
public enum RateType {
	BETAFLIGHT("Betaflight", "RC Rate", "Super Rate", "Expo", false, false),
	ACTUAL("Actual", "Center Sensitivity", "Max Rate", "Expo", true, true),
	KISS("KISS", "RC Rate", "Rate", "RC Curve", false, false),
	RACEFLIGHT("Raceflight", "Rate", "Acro+", "Expo", true, false),
	QUICK("Quick", "RC Rate", "Max Rate", "Expo", false, true);

	public final String displayName;
	public final String labelA;
	public final String labelB;
	public final String labelC;
	/** Whether the first value is in degrees per second. If not, it's a factor. */
	public final boolean degreesA;
	/** The same for the second one. */
	public final boolean degreesB;

	RateType(String displayName, String labelA, String labelB, String labelC, boolean degreesA, boolean degreesB) {
		this.displayName = displayName;
		this.labelA = labelA;
		this.labelB = labelB;
		this.labelC = labelC;
		this.degreesA = degreesA;
		this.degreesB = degreesB;
	}

	/** Sensible default values for one axis of this rate type. */
	public AxisRates defaults() {
		return switch (this) {
			case BETAFLIGHT -> new AxisRates(1.0, 0.70, 0.0);
			case ACTUAL -> new AxisRates(200, 670, 0.54);
			case KISS -> new AxisRates(1.0, 0.70, 0.0);
			case RACEFLIGHT -> new AxisRates(370, 0.80, 0.50);
			case QUICK -> new AxisRates(1.0, 670, 0.0);
		};
	}

	/** Slider ranges for the three values: {minA,maxA,minB,maxB,minC,maxC}. */
	public double[] ranges() {
		return switch (this) {
			case BETAFLIGHT -> new double[] {0.01, 2.55, 0.0, 0.99, 0.0, 1.0};
			case ACTUAL -> new double[] {10, 2000, 10, 2000, 0.0, 1.0};
			case KISS -> new double[] {0.01, 2.55, 0.0, 0.99, 0.0, 1.0};
			case RACEFLIGHT -> new double[] {10, 2000, 0.0, 2.55, 0.0, 1.0};
			case QUICK -> new double[] {0.01, 2.55, 10, 2000, 0.0, 1.0};
		};
	}
}
