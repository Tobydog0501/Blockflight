package net.fpvmod.physics;

public enum FlightMode {
	ACRO("ACRO"),
	ANGLE("ANGL"),
	HORIZON("HOR");

	public final String osdName;

	FlightMode(String osdName) {
		this.osdName = osdName;
	}
}
