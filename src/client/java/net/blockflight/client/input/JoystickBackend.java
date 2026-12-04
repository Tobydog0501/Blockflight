package net.blockflight.client.input;

import java.util.List;

/**
 * Raw joystick access. Minecraft 26.x uses SDL3 for windowing and input ({@link SdlJoystickBackend});
 * older versions use GLFW ({@code GlfwJoystickBackend}). Render (main) thread only.
 */
interface JoystickBackend {
	/** Adds every connected joystick to {@code out}. */
	void scan(List<Device> out);

	/** Reads a joystick. Returns false if it isn't connected; otherwise {@link #axes()} and {@link #buttons()} are fresh. */
	boolean read(Device device);

	/** Axis values, -1..1, from the last successful {@link #read}. */
	float[] axes();

	/** Button states (0/1) from the last successful {@link #read}. */
	byte[] buttons();

	/** Releases an open device handle, if the backend keeps one. */
	void release();

	static JoystickBackend create() {
		//? if >=26.1 {
		return new SdlJoystickBackend();
		//?} else {
		/*return new GlfwJoystickBackend();
		*///?}
	}
}
