package net.blockflight.audio;

/**
 * How a drone's sound gets to somebody's ears, so that they can tell where it is: the farther away the quieter, duller from behind, as the ears themselves are in
 * the way, and both quieter and duller from behind a wall. (From which side it comes is up to OpenAL.)
 */
public final class Outdoors {
	/** So many blocks away it's half as loud, twice as many further a quarter. (Its range takes some more, and silences it at the end.) */
	private static final double HALF = 16;
	/**
	 * What's left of the high tones: straight from behind, and from behind a wall. That's far above {@link #TREBLE_HZ}; the filter begins gently, so that at 5 kHz half of it (in dB)
	 * is gone. From behind it's a bit more than real ears do, since those also have the small movements of a head to go by.
	 */
	private static final double BEHIND = 0.08;
	private static final double WALL_TREBLE = 0.12;
	/** How loud it still is straight from behind. */
	private static final double BACK = 0.8;
	/** How loud it still is from behind a wall: low tones bend round it. */
	private static final double WALL = 0.55;
	/** Where the high tones begin: OpenAL's filters have it there. */
	static final double TREBLE_HZ = 5000;
	/** How much of a change is taken on in a tick: the sound must not jump when somebody turns round. */
	private static final double PACE = 0.35;

	private boolean fresh = true;
	private double loud = 1;
	private double treble = 1;

	/**
	 * Once a tick.
	 *
	 * @param distance to the ears, in blocks
	 * @param ahead 1 if they face it, 0 if it's square to that, -1 straight behind
	 * @param covered 0..1, how much of it is behind something solid
	 */
	public void tick(double distance, double ahead, double covered) {
		double behind = smooth((1 - ahead) / 2);
		double l = 1 / (1 + distance / HALF) * between(1, WALL, covered) * between(1, BACK, behind);
		double t = between(1, BEHIND, behind) * between(1, WALL_TREBLE, covered);
		double pace = fresh ? 1 : PACE;
		fresh = false;
		loud += (l - loud) * pace;
		treble += (t - treble) * pace;
	}

	/** What its volume is multiplied by. */
	public double loud() {
		return loud;
	}

	/** What's left of its high tones, 0..1. */
	public double treble() {
		return treble;
	}

	private static double between(double a, double b, double t) {
		return a + (b - a) * Math.max(0, Math.min(1, t));
	}

	private static double smooth(double t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}
}
