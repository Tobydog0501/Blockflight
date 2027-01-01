package net.blockflight.payload;

/** A Dummy Payload: as heavy as a warhead and in its place, to practise with. It's filled with sand, can't be armed and never goes off. */
public final class DummyPayload {
	/** How much sand it can be crafted with: each weighs what one TNT does in a warhead. */
	public static final int MIN_SAND = Warhead.MIN_TNT;
	public static final int MAX_SAND = Warhead.MAX_TNT;

	private DummyPayload() {
	}

	public static int clamp(int sand) {
		return Math.max(MIN_SAND, Math.min(MAX_SAND, sand));
	}

	/** Weight in grams: 300 to 2400. */
	public static double grams(int sand) {
		return clamp(sand) * Warhead.GRAMS_PER_TNT;
	}
}
