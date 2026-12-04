package net.blockflight.client.input;

/** A connected controller. jid = -1 for the virtual keyboard device. */
public record Device(int jid, String guid, String name) {
	public boolean isKeyboard() {
		return jid < 0;
	}
}
