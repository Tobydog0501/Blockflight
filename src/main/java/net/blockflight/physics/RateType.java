package net.blockflight.physics;

/** Rate curve families, matching Betaflight's rate types. */
public enum RateType {
	BETAFLIGHT("Betaflight", "RC Rate", "Super Rate", "Expo"),
	ACTUAL("Actual", "Center Sensitivity", "Max Rate", "Expo"),
	KISS("KISS", "RC Rate", "Rate", "RC Curve");

	public final String displayName;
	public final String labelA;
	public final String labelB;
	public final String labelC;

	RateType(String displayName, String labelA, String labelB, String labelC) {
		this.displayName = displayName;
		this.labelA = labelA;
		this.labelB = labelB;
		this.labelC = labelC;
	}

	/** Sensible default values for one axis of this rate type. */
	public AxisRates defaults() {
		return switch (this) {
			case BETAFLIGHT -> new AxisRates(1.0, 0.70, 0.0);
			case ACTUAL -> new AxisRates(200, 670, 0.54);
			case KISS -> new AxisRates(1.0, 0.70, 0.0);
		};
	}

	/** Slider ranges for the three values: {minA,maxA,minB,maxB,minC,maxC}. */
	public double[] ranges() {
		return switch (this) {
			case BETAFLIGHT -> new double[] {0.01, 2.55, 0.0, 0.99, 0.0, 1.0};
			case ACTUAL -> new double[] {10, 2000, 10, 2000, 0.0, 1.0};
			case KISS -> new double[] {0.01, 2.55, 0.0, 0.99, 0.0, 1.0};
		};
	}
}
