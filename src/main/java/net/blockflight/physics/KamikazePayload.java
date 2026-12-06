package net.blockflight.physics;

/**
 * Sizes of a kamikaze drone's explosive payload. A payload's size is its blast power; it weighs
 * {@link #GRAMS_PER_POWER} grams per point. Each TNT crafted into the drone adds {@link #POWER_PER_TNT}.
 *
 * <p>The Creative Kamikaze Drone is the exception: its payload always weighs {@link #CREATIVE_PAYLOAD_GRAMS} and its
 * blast power is set freely, up to {@link #CREATIVE_MAX_POWER}.
 */
public final class KamikazePayload {
	public static final int MIN_POWER = 1;
	public static final int MAX_POWER = 10;
	/** Kamikazes without a payload value (from before 0.3.4): 3 TNT, like a charged creeper. */
	public static final int DEFAULT_POWER = 6;
	public static final int POWER_PER_TNT = 2;
	public static final int MAX_TNT = MAX_POWER / POWER_PER_TNT;
	/** 300 g per TNT. */
	public static final double GRAMS_PER_POWER = 150;

	public static final int CREATIVE_MAX_POWER = 500;
	public static final int CREATIVE_DEFAULT_POWER = 10;
	public static final double CREATIVE_PAYLOAD_GRAMS = 1200;

	private KamikazePayload() {
	}

	/** Clamps to a craftable payload, 1..10. */
	public static int clamp(int power) {
		return clamp(power, MAX_POWER);
	}

	public static int clamp(int power, int max) {
		return Math.max(MIN_POWER, Math.min(max, power));
	}

	/** Weight of a crafted payload of this power, in grams. */
	public static double grams(int power) {
		return clamp(power) * GRAMS_PER_POWER;
	}

	/** Power of a payload crafted with this much TNT. */
	public static int forTnt(int tnt) {
		return clamp(tnt * POWER_PER_TNT);
	}
}
