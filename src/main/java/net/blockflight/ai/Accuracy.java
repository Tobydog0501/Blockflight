package net.blockflight.ai;

/**
 * How the server rule {@code mobAccuracyPercent} (0..200) changes mobs' aim at drones. 100 = vanilla's spread and a
 * perfect lead; lower = a wider spread (4x at 0) and less of the drone's motion led (none at 0); higher = a tighter
 * spread (none at 200).
 */
public final class Accuracy {
	public static final int MIN_PERCENT = 0;
	public static final int MAX_PERCENT = 200;

	private Accuracy() {
	}

	/** What the shot's random spread is multiplied by. */
	public static float spreadScale(int percent) {
		float p = clamp(percent) / 100F;
		return p <= 1 ? 1 + 3 * (1 - p) : 2 - p;
	}

	/** The fraction of the drone's velocity the mob leads by. */
	public static double leadScale(int percent) {
		return Math.min(1.0, clamp(percent) / 100.0);
	}

	static int clamp(int percent) {
		return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
	}
}
