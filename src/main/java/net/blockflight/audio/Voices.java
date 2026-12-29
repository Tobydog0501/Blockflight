package net.blockflight.audio;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The sounds the game plays. While something is recorded, those that have ended stay for a while: a mixer that's held up by reading a long sound would never hear of
 * a short one that began and ended meanwhile (a chicken's step lasts 36 ms).
 */
public final class Voices {
	/** How long (ns) one that has ended stays. No file takes that long to read. */
	private static final long KEPT = 5_000_000_000L;

	private record Ended(Voice voice, long nanos) {
	}

	private final Set<Voice> all = ConcurrentHashMap.newKeySet();
	/** The first to have ended first. */
	private final ArrayDeque<Ended> ended = new ArrayDeque<>();
	private int recordings;

	/** All of them. It changes while one looks at it. */
	public Collection<Voice> all() {
		return Collections.unmodifiableSet(all);
	}

	public synchronized void play(Voice voice, long now) {
		voice.play(now);
		all.add(voice);
		forget(now);
	}

	public synchronized void end(Voice voice, long now) {
		voice.stop(now);
		if (recordings == 0) all.remove(voice);
		else if (all.contains(voice)) ended.add(new Ended(voice, now));
		forget(now);
	}

	private void forget(long now) {
		while (!ended.isEmpty() && (recordings == 0 || now - ended.peek().nanos > KEPT)) all.remove(ended.remove().voice);
	}

	/** A recording starts. */
	public synchronized void hold() {
		recordings++;
	}

	/** A recording needs no sounds any more. True if it was the last one. */
	public synchronized boolean release() {
		boolean last = --recordings == 0;
		if (last) forget(0);
		return last;
	}
}
