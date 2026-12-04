package net.blockflight.rc;

import java.util.Set;

/** Helpers for the calibration wizard's "move this stick" steps. */
public final class ChannelDetector {
	private ChannelDetector() {
	}

	/**
	 * Picks the axis that moved furthest from its rest value, ignoring excluded axes.
	 *
	 * @param rest     raw value of each axis when the step started
	 * @param extreme  raw value of each axis furthest from rest during the step
	 * @param minDelta minimum movement required
	 * @return axis index or -1
	 */
	public static int pickAxis(float[] rest, float[] extreme, Set<Integer> exclude, double minDelta) {
		int best = -1;
		double bestDelta = minDelta;
		int n = Math.min(rest.length, extreme.length);
		for (int i = 0; i < n; i++) {
			if (exclude.contains(i)) continue;
			double d = Math.abs(extreme[i] - rest[i]);
			if (d > bestDelta) {
				bestDelta = d;
				best = i;
			}
		}
		return best;
	}

	/**
	 * Whether the axis must be inverted so that the prompted direction (right / forward / up) reads positive.
	 */
	public static boolean needsInvert(AxisCalibration cal, double extremeRaw) {
		return extremeRaw < cal.center;
	}
}
