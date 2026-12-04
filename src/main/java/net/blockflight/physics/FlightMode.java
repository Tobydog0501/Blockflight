package net.blockflight.physics;

public enum FlightMode {
	ACRO("ACRO"),
	ANGLE("ANGL"),
	HORIZON("HOR");

	public final String osdName;

	FlightMode(String osdName) {
		this.osdName = osdName;
	}
}
