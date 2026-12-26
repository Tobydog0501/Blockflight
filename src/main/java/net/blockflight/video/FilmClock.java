package net.blockflight.video;

/**
 * The time of a recording, for all of its files together. When the game freezes, because a world is loading or its window is minimized, only the first two seconds of
 * that count, or the videos would show the same picture for minutes. That's cut here and not by each encoder, so the files stay equally long and in sync, also when
 * one of the encoders falls behind.
 *
 * <p>All times are in nanoseconds, like {@link System#nanoTime()}.
 */
public final class FilmClock {
	/** How much of a freeze counts. */
	static final long LONGEST_FREEZE = 2_000_000_000L;

	private final int fps;
	private long start;
	private long last;

	/**
	 * @param fps the frame rate of the videos
	 * @param now when the recording starts
	 */
	public FilmClock(int fps, long now) {
		this.fps = fps;
		start = now;
		last = now;
	}

	/** Seconds since the recording started. The clock has to be asked for every screen frame: it takes the game for frozen when nobody does for a while. */
	public double seconds(long now) {
		return passed(now) / 1e9;
	}

	/** The video frame that it's time for. */
	public long slot(long now) {
		return (long) (passed(now) * (double) fps / 1e9);
	}

	private long passed(long now) {
		long silence = now - last;
		if (silence > LONGEST_FREEZE) start += silence - LONGEST_FREEZE;
		if (silence > 0) last = now;
		return now - start;
	}
}
