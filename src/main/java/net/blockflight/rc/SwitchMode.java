package net.blockflight.rc;

/** How a radio switch / button or a key drives an on/off action. */
public enum SwitchMode {
	/** On while the switch is in position (or the button / key is held). */
	HOLD("Hold"),
	/** Each flip into position (or press) turns the action on, the next one turns it off. */
	TOGGLE("Toggle");

	public final String displayName;

	SwitchMode(String displayName) {
		this.displayName = displayName;
	}

	public SwitchMode next() {
		return this == HOLD ? TOGGLE : HOLD;
	}
}
