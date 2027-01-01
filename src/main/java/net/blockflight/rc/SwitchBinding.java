package net.blockflight.rc;

/**
 * Binds an action to a radio switch position (an axis value range, like Betaflight's mode ranges)
 * or to a joystick button.
 */
public final class SwitchBinding {
	public enum Type { NONE, AXIS, BUTTON }

	public Type type = Type.NONE;
	public int index = -1;
	/** Axis range (raw value, nominally -1..1) in which the binding is active. */
	public double min = 0.33;
	public double max = 1.01;

	public static SwitchBinding axis(int axis, double min, double max) {
		SwitchBinding b = new SwitchBinding();
		b.type = Type.AXIS;
		b.index = axis;
		b.min = min;
		b.max = max;
		return b;
	}

	public static SwitchBinding button(int button) {
		SwitchBinding b = new SwitchBinding();
		b.type = Type.BUTTON;
		b.index = button;
		return b;
	}

	/** Snaps an axis value to the low / middle / high third of travel, matching 2- and 3-position switches. */
	public static SwitchBinding axisAt(int axis, double value) {
		if (value > 0.33) return axis(axis, 0.33, 1.01);
		if (value < -0.33) return axis(axis, -1.01, -0.33);
		return axis(axis, -0.33, 0.33);
	}

	public boolean isBound() {
		return type != Type.NONE && index >= 0;
	}

	public boolean isActive(float[] axes, byte[] buttons) {
		return switch (type) {
			case NONE -> false;
			case AXIS -> axes != null && index < axes.length && axes[index] >= min && axes[index] <= max;
			case BUTTON -> buttons != null && index < buttons.length && buttons[index] != 0;
		};
	}

	/**
	 * The button that has been pressed since {@code before} was taken, or -1. One that was on then counts once it has been off: {@code before} is told of that. (Some radios
	 * report a switch as a button that stays on.)
	 */
	public static int pressed(byte[] buttons, byte[] before) {
		int first = -1;
		for (int i = 0; i < Math.min(buttons.length, before.length); i++) {
			if (buttons[i] == 0) before[i] = 0;
			else if (before[i] == 0 && first < 0) first = i;
		}
		return first;
	}

	public String describe() {
		return switch (type) {
			case NONE -> "-";
			case BUTTON -> "Button " + (index + 1);
			case AXIS -> {
				String pos = max > 1.0 ? "HIGH" : (min < -1.0 ? "LOW" : (min >= -0.34 && max <= 0.34 ? "MID" : String.format("%.2f..%.2f", min, max)));
				yield "Ch" + (index + 1) + " " + pos;
			}
		};
	}
}
