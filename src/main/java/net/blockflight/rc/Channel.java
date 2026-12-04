package net.blockflight.rc;

/** The four primary flight channels. */
public enum Channel {
	ROLL("Roll"),
	PITCH("Pitch"),
	YAW("Yaw"),
	THROTTLE("Throttle");

	public final String displayName;

	Channel(String displayName) {
		this.displayName = displayName;
	}
}
