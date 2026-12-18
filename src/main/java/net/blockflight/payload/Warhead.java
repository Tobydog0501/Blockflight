package net.blockflight.payload;

/**
 * A warhead: its type and how much TNT it was crafted with. Each TNT adds {@link #POWER_PER_TNT} blast power and
 * weighs {@link #GRAMS_PER_TNT} grams.
 *
 * <p>A creative warhead ({@code creativePower > 0}) has a blast power set freely up to {@link #CREATIVE_MAX_POWER} and
 * always weighs {@link #CREATIVE_GRAMS}; it fits any frame that carries payloads, whatever its weight limit.
 */
public record Warhead(WarheadType type, int tnt, int creativePower) {
	public static final int MIN_TNT = 1;
	public static final int MAX_TNT = 8;
	public static final int POWER_PER_TNT = 2;
	public static final double GRAMS_PER_TNT = 300;
	public static final int CREATIVE_MAX_POWER = 500;
	public static final int CREATIVE_DEFAULT_POWER = 10;
	public static final double CREATIVE_GRAMS = 1200;

	public Warhead {
		if (type == null) type = WarheadType.HE;
		tnt = clampTnt(tnt);
		creativePower = creativePower <= 0 ? 0 : Math.min(CREATIVE_MAX_POWER, creativePower);
	}

	/** A crafted warhead with this much TNT (clamped to 1..8). */
	public static Warhead of(WarheadType type, int tnt) {
		return new Warhead(type, tnt, 0);
	}

	/** A creative warhead with this blast power (clamped to 1..500). */
	public static Warhead creative(WarheadType type, int power) {
		return new Warhead(type, MIN_TNT, Math.max(1, power));
	}

	public static int clampTnt(int tnt) {
		return Math.max(MIN_TNT, Math.min(MAX_TNT, tnt));
	}

	public boolean isCreative() {
		return creativePower > 0;
	}

	/** Blast power: 2 per TNT, or the creative setting. */
	public int power() {
		return isCreative() ? creativePower : tnt * POWER_PER_TNT;
	}

	/** Weight in grams. */
	public double grams() {
		return isCreative() ? CREATIVE_GRAMS : tnt * GRAMS_PER_TNT;
	}

	/** What it counts against a frame's payload limit: creative warheads count nothing. */
	public double limitGrams() {
		return isCreative() ? 0 : grams();
	}

	/** "HE 900G", as the OSD shows it. */
	public String osdName() {
		return type.osdName + " " + Math.round(grams()) + "G";
	}
}
