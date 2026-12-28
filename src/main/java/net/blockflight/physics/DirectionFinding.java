package net.blockflight.physics;

/**
 * What a Direction Finder hears of a pilot's radio, in dB over what it can only just hear. Twice as far away is 6 dB less, what's in the way takes from the radio's
 * reach what it takes from a jammer's, and the finder's antenna, a Yagi with three elements, hears best straight ahead and worst to its sides.
 */
public final class DirectionFinding {
	/** It doesn't get any louder closer than this (blocks). */
	public static final double NEAR = 4;
	/** The end of the finder's scale (dB): a radio right in front of it, with a server's usual range. */
	public static final double FULL = 36;
	/** The most that {@link #flutter} adds or takes (dB). */
	public static final double FLUTTER = 1;
	/** What the antenna hears from this many degrees off its axis (dB, compared to straight ahead). Up to the first of them it's a parabola, then straight lines. */
	private static final double[][] PATTERN = {{30, -3}, {60, -10}, {90, -20}, {120, -17}, {180, -15}};

	private DirectionFinding() {
	}

	/** What the antenna hears from this many degrees off its axis, compared to straight ahead (dB, so never more than 0). */
	public static double pattern(double degrees) {
		double a = Math.min(180, Math.abs(degrees));
		double[] first = PATTERN[0];
		if (a <= first[0]) {
			return first[1] * a * a / (first[0] * first[0]);
		}
		int i = 1;
		while (a > PATTERN[i][0]) i++;
		double[] from = PATTERN[i - 1];
		double[] to = PATTERN[i];
		return from[1] + (to[1] - from[1]) * (a - from[0]) / (to[0] - from[0]);
	}

	/**
	 * How loud a radio is (dB; 0 or less: it can't be heard).
	 *
	 * @param distance how far away it is, in blocks
	 * @param reach how much of its reach is left behind what's on the straight line to it: 1 in the open, 0 behind metal
	 * @param degrees how far off the finder's axis it is
	 * @param range how far away it can just be heard, in the open and straight ahead
	 */
	public static double loudness(double distance, double reach, double degrees, double range) {
		if (reach <= 0 || range <= 0) {
			return 0;
		}
		return 20 * Math.log10(range / Math.max(NEAR, distance / reach)) + pattern(degrees);
	}

	/** Echoes from all around make a radio a little louder and quieter all the time (dB). {@code radio}: any number, so that they don't all do it together. */
	public static double flutter(long tick, int radio) {
		double t = tick * 0.05 * 2 * Math.PI;
		return FLUTTER * (0.55 * Math.sin(0.4 * t + radio) + 0.30 * Math.sin(1.1 * t + 2.3 * radio) + 0.15 * Math.sin(2.3 * t + 0.6 * radio));
	}

	/** The angle between two directions, in degrees. They needn't have the length 1. */
	public static double angle(double ax, double ay, double az, double bx, double by, double bz) {
		double lengths = Math.sqrt((ax * ax + ay * ay + az * az) * (bx * bx + by * by + bz * bz));
		if (lengths < 1e-9) {
			return 0;
		}
		return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (ax * bx + ay * by + az * bz) / lengths))));
	}
}
