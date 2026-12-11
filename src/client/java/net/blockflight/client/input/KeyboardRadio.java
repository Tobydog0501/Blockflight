package net.blockflight.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * A virtual "radio" driven by the keyboard, for testing without a transmitter. Mode 2 layout:
 * W/S = throttle up/down (sticky), A/D = yaw, arrow keys = pitch/roll.
 * Axes: 0 = roll, 1 = pitch, 2 = throttle, 3 = yaw (same order as EdgeTX's default AETR output).
 */
final class KeyboardRadio {
	static final String GUID = "keyboard-debug";
	static final String NAME = "Keyboard (debug)";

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
		if (!inScreen) {
			if (down(InputConstants.KEY_W)) throttle = Math.min(1, throttle + dt * 1.2);
			if (down(InputConstants.KEY_S)) throttle = Math.max(-1, throttle - dt * 1.2);
			roll = approach(roll, (down(InputConstants.KEY_RIGHT) ? 1 : 0) - (down(InputConstants.KEY_LEFT) ? 1 : 0), dt);
			pitch = approach(pitch, (down(InputConstants.KEY_UP) ? 1 : 0) - (down(InputConstants.KEY_DOWN) ? 1 : 0), dt);
			yaw = approach(yaw, (down(InputConstants.KEY_D) ? 1 : 0) - (down(InputConstants.KEY_A) ? 1 : 0), dt);
		}
		axes[0] = (float) roll;
		axes[1] = (float) pitch;
		axes[2] = (float) throttle;
		axes[3] = (float) yaw;
		return axes;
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
