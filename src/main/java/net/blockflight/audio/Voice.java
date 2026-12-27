package net.blockflight.audio;

import java.util.ArrayDeque;
import java.util.Iterator;
import org.jspecify.annotations.Nullable;

/**
 * A sound the game plays: what its OpenAL source has been told, and how far it has played by that. The game's sound thread tells it, a recording's thread reads it.
 * All times are {@link System#nanoTime()}.
 */
public final class Voice {
	/** Pieces of a stream that have been played are kept this long (seconds), for a recording that's a little behind. */
	private static final double KEPT = 2;

	private @Nullable Pcm whole;
	/** The pieces of a long sound that's decoded while it plays (music), and how many frames came before the first of them. */
	private @Nullable ArrayDeque<Pcm> pieces;
	private long before;

	private float gain = 1;
	private float pitch = 1;
	private boolean looping;
	private boolean relative;
	private double x;
	private double y;
	private double z;
	/** Blocks until it's silent, or 0: as loud everywhere. */
	private float range;

	private boolean started;
	private long startNanos;
	private boolean paused;
	private boolean stopped;
	private long stopNanos;
	/** Frames played at {@link #sinceNanos}. */
	private double played;
	private long sinceNanos;

	// ------------------------------------------------------------------ what the game does with it

	public synchronized void attach(@Nullable Pcm sound) {
		whole = sound;
	}

	/** The next piece of a stream. */
	public synchronized void append(@Nullable Pcm piece, long now) {
		if (piece == null) return;
		if (pieces == null) pieces = new ArrayDeque<>();
		pieces.add(piece);
		double heard = played(now) - KEPT * piece.rate;
		for (Pcm first; (first = pieces.peek()) != null && before + first.frames < heard; before += first.frames) pieces.remove();
	}

	public synchronized void play(long now) {
		if (started && !paused) return;
		if (started) {
			unpause(now);
			return;
		}
		started = true;
		startNanos = now;
		sinceNanos = now;
	}

	public synchronized void pause(long now) {
		if (!started || paused) return;
		played = played(now);
		paused = true;
	}

	public synchronized void unpause(long now) {
		if (!paused) return;
		paused = false;
		sinceNanos = now;
	}

	public synchronized void stop(long now) {
		if (stopped) return;
		stopped = true;
		stopNanos = now;
	}

	public synchronized void pitch(float value, long now) {
		if (value == pitch) return;
		played = played(now);
		sinceNanos = now;
		pitch = value;
	}

	public synchronized void gain(float value) {
		gain = value;
	}

	public synchronized void looping(boolean value) {
		looping = value;
	}

	public synchronized void relative(boolean value) {
		relative = value;
	}

	public synchronized void position(double px, double py, double pz) {
		x = px;
		y = py;
		z = pz;
	}

	/** @param blocks until it's silent, or 0 for a sound that's as loud everywhere */
	public synchronized void range(float blocks) {
		range = blocks;
	}

	// ------------------------------------------------------------------ what a recording needs

	/** How many frames it has played by now. */
	private double played(long now) {
		return !started || paused ? played : played + Math.max(0, now - sinceNanos) / 1e9 * rate() * pitch;
	}

	private int rate() {
		return whole != null ? whole.rate : pieces != null && !pieces.isEmpty() ? pieces.peek().rate : 0;
	}

	/** How it is now. */
	record State(@Nullable Pcm sound, Pcm @Nullable [] pieces, long before, int rate, int channels, float gain, float pitch, boolean looping, boolean relative, double x,
		double y, double z, float range, long startNanos, boolean paused, boolean stopped, long stopNanos, double played) {
	}

	/** Null while it hasn't started, or has nothing to play. played: at {@code when}. */
	synchronized @Nullable State state(long when) {
		int rate = rate();
		if (!started || rate == 0) return null;
		Pcm any = whole != null ? whole : pieces.peek();
		Pcm[] list = null;
		if (whole == null) {
			list = new Pcm[pieces.size()];
			int i = 0;
			for (Iterator<Pcm> it = pieces.iterator(); it.hasNext(); ) list[i++] = it.next();
		}
		return new State(whole, list, before, rate, any.channels, gain, pitch, looping, relative, x, y, z, range, startNanos, paused, stopped, stopNanos, played(when));
	}
}
