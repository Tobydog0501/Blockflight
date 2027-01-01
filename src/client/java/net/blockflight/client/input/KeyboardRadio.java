package net.blockflight.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * A virtual "radio" driven by the keyboard, for pilots without a transmitter. Mode 2 layout:
 * W/S = throttle up/down (sticky), A/D = yaw, arrow keys = pitch/roll.
 * Axes: 0 = roll, 1 = pitch, 2 = throttle, 3 = yaw (same order as EdgeTX's default AETR output).
 * In angle mode the mouse flies too ({@link net.blockflight.physics.MouseFlight}), and A/D tilt the drone sideways.
 */
final class KeyboardRadio {
	/** From when it was for testing only. It's in the players' settings. */
	static final String GUID = "keyboard-debug";
	static final String NAME = "Keyboard + mouse";

	private final float[] axes = new float[4];
	private double throttle = -1;
	private double roll;
	private double pitch;
	private double yaw;
	private long last = System.nanoTime();

	float[] poll() {
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - last) / 1e9);
		last = now;
		//? if >=26.1 {
		boolean inScreen = Minecraft.getInstance().gui.screen() != null;
		//?} else {
		/*boolean inScreen = Minecraft.getInstance().screen != null;
		*///?}
		// Whoever types in the chat isn't flying: with a screen open, no key counts as held. The throttle stays where it is.
		throttle = Math.max(-1, Math.min(1, throttle + dt * 1.2 * held(inScreen, InputConstants.KEY_W, InputConstants.KEY_S)));
		roll = approach(roll, held(inScreen, InputConstants.KEY_RIGHT, InputConstants.KEY_LEFT), dt);
		pitch = approach(pitch, held(inScreen, InputConstants.KEY_UP, InputConstants.KEY_DOWN), dt);
		yaw = approach(yaw, held(inScreen, InputConstants.KEY_D, InputConstants.KEY_A), dt);
		axes[0] = (float) roll;
		axes[1] = (float) pitch;
		axes[2] = (float) throttle;
		axes[3] = (float) yaw;
		return axes;
	}

	/** 1 for one key, -1 for the other, 0 for both or none. */
	private static int held(boolean inScreen, int plus, int minus) {
		return inScreen ? 0 : (down(plus) ? 1 : 0) - (down(minus) ? 1 : 0);
	}

	private static double approach(double v, double target, double dt) {
		double k = 1 - Math.exp(-dt / 0.06);
		return v + (target - v) * k;
	}

	private static boolean down(int key) {
		//? if >=26.1 {
		return InputConstants.isKeyDown(key);
		//?} elif >=1.21.11 {
		/*return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
		*///?} else {
		/*return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key);
		*///?}
	}
}
