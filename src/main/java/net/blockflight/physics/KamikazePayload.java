package net.blockflight.physics;

/**
 * Sizes of a kamikaze drone's explosive payload. A payload's size is its blast power; it weighs
 * {@link #GRAMS_PER_POWER} grams per point. Each TNT crafted into the drone adds {@link #POWER_PER_TNT}.
 */
public final class KamikazePayload {
	public static final int MIN_POWER = 1;
	public static final int MAX_POWER = 10;
	/** Every kamikaze before 0.3.4 (and any without a payload value): 600 g, like a charged creeper. */
	public static final int DEFAULT_POWER = 6;
	public static final int POWER_PER_TNT = 2;
	public static final int MAX_TNT = MAX_POWER / POWER_PER_TNT;
	public static final double GRAMS_PER_POWER = 100;

	private KamikazePayload() {
	}

	public static int clamp(int power) {
		return Math.max(MIN_POWER, Math.min(MAX_POWER, power));
	}

	/** Weight of a payload of this power, in grams. */
	public static double grams(int power) {
		return clamp(power) * GRAMS_PER_POWER;
	}

	/** Power of a payload crafted with this much TNT. */
	public static int forTnt(int tnt) {
		return clamp(tnt * POWER_PER_TNT);
	}
}
