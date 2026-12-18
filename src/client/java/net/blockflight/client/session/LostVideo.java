package net.blockflight.client.session;

/**
 * The goggles' "video lost" screen: when the drone you fly or watch is destroyed (shot down, blown up, its warhead
 * went off), the picture is nothing but static for a second, then the goggles come off.
 */
public final class LostVideo {
	public static final long DURATION_NANOS = 1_000_000_000L;
	private static long since;

	private LostVideo() {
	}

	/** Starts the static (if it isn't showing already). */
	public static void start() {
		if (!showing()) {
			since = System.nanoTime();
		}
	}

	/** Whether the static is showing: less than a second since {@link #start()}. */
	public static boolean showing() {
		if (since != 0 && System.nanoTime() - since >= DURATION_NANOS) {
			since = 0;
		}
		return since != 0;
	}

	public static void clear() {
		since = 0;
	}
}
