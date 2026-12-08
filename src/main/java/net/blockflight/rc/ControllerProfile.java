package net.blockflight.rc;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Calibration and channel mapping for one physical controller, stored per GLFW joystick GUID. */
public final class ControllerProfile {
	public int version = 1;
	public String guid = "";
	public String name = "";
	public List<AxisCalibration> axes = new ArrayList<>();
	/** Axis index for each flight channel, or -1 if unassigned. */
	public Map<Channel, Integer> channelAxis = new EnumMap<>(Channel.class);
	public int stickMode = 2;
	public boolean calibrated = false;
	/** Switch bindings keyed by action name. */
	public Map<String, SwitchBinding> bindings = new java.util.HashMap<>();
	/** Axis of the pot that sets the replay speed (Replay Mod), or -1. */
	public int replaySpeedAxis = -1;
	/** Turns the replay speed pot around (top = slowest). */
	public boolean replaySpeedReversed = false;

	public int axisFor(Channel ch) {
		Integer i = channelAxis.get(ch);
		return i == null ? -1 : i;
	}

	public AxisCalibration calibration(int axis) {
		while (axes.size() <= axis) {
			axes.add(new AxisCalibration());
		}
		return axes.get(axis);
	}

	public SwitchBinding binding(String action) {
		SwitchBinding b = bindings.get(action);
		return b == null ? new SwitchBinding() : b;
	}

	public StickMode mode() {
		return StickMode.of(stickMode);
	}

	public boolean isComplete() {
		for (Channel c : Channel.values()) {
			if (axisFor(c) < 0) return false;
		}
		return calibrated;
	}

	/** Reads a channel from raw axes: -1..1 for roll/pitch/yaw, 0..1 for throttle. */
	public double read(Channel ch, float[] raw) {
		int axis = axisFor(ch);
		if (axis < 0 || raw == null || axis >= raw.length) {
			return 0;
		}
		AxisCalibration cal = calibration(axis);
		return ch == Channel.THROTTLE ? cal.unipolar(raw[axis]) : cal.bipolar(raw[axis]);
	}

	/** The replay speed pot's position, 0..1 (bottom..top), or NaN if no pot is bound or it isn't reported. */
	public double replaySpeedPot(float[] raw) {
		int axis = replaySpeedAxis;
		if (axis < 0 || raw == null || axis >= raw.length) {
			return Double.NaN;
		}
		AxisCalibration cal = calibration(axis);
		// A pot left alone during calibration has no endpoints: read it over the full raw range.
		double v = cal.span() > 0.5 ? cal.unipolar(raw[axis]) : AxisCalibration.clamp((raw[axis] + 1) / 2.0, 0, 1);
		return replaySpeedReversed ? 1 - v : v;
	}

	public ControllerProfile sanitize() {
		if (axes == null) axes = new ArrayList<>();
		Map<Channel, Integer> fixed = new EnumMap<>(Channel.class);
		if (channelAxis != null) {
			channelAxis.forEach((k, v) -> {
				if (k != null && v != null) fixed.put(k, v);
			});
		}
		channelAxis = fixed;
		if (stickMode < 1 || stickMode > 4) stickMode = 2;
		if (bindings == null) bindings = new java.util.HashMap<>();
		bindings.values().removeIf(b -> b == null || b.type == null);
		return this;
	}
}
