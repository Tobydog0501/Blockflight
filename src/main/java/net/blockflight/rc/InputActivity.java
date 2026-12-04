package net.blockflight.rc;

import java.util.Arrays;

/**
 * Detects real stick/switch movement on a radio, ignoring the small jitter of gimbals sitting still. Used to tell
 * Minecraft the player is not AFK: vanilla only counts keyboard and mouse input and otherwise caps the frame rate.
 */
public final class InputActivity {
	/** Axis change (on the -1..1 scale) that counts as the pilot moving a stick. */
	public static final float AXIS_THRESHOLD = 0.02F;

	private float[] axes;
	private byte[] buttons;

	/** Returns true if the input moved since the last reported activity. The first call only takes a snapshot. */
	public boolean update(float[] axes, byte[] buttons) {
		if (this.axes == null || this.buttons == null) {
			snapshot(axes, buttons);
			return false;
		}
		boolean moved = axes.length != this.axes.length || !Arrays.equals(buttons, this.buttons);
		for (int i = 0; !moved && i < axes.length; i++) {
			moved = Math.abs(axes[i] - this.axes[i]) > AXIS_THRESHOLD;
		}
		if (moved) {
			snapshot(axes, buttons);
		}
		return moved;
	}

	public void reset() {
		axes = null;
		buttons = null;
	}

	private void snapshot(float[] axes, byte[] buttons) {
		this.axes = axes.clone();
		this.buttons = buttons.clone();
	}
}
