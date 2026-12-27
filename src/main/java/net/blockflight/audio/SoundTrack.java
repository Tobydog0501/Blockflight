package net.blockflight.audio;

import java.io.Closeable;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/**
 * The sound of a recording: mixes what each of its views hears on a thread of its own, exactly as long as the videos are. The render thread says for every screen
 * frame what time it is in the videos and where the ears are.
 */
public final class SoundTrack {
	/** Where the sound of one view goes. */
	public interface Sink extends Closeable {
		void write(byte[] pcm, int length) throws IOException;
	}

	/** How far behind the game it mixes, so that everything that happened until then is known. */
	private static final long DELAY = 80_000_000L;
	/** Shorter bits (frames) are mixed together with the next. */
	private static final int LEAST = SoundMixer.RATE / 100;
	/** What a screen frame can take at most beyond its time in the videos: more, and the videos have left something out. */
	private static final double CUT = 1.05;

	private sealed interface Item {
	}

	private record Moment(long nanos, double film, float loudness, List<SoundMixer.Hearing> hearings) implements Item {
	}

	/** This view's video ends at {@code film}. */
	private record End(int view, double film) implements Item {
	}

	private final Collection<Voice> playing;
	private final Set<Pcm> except;
	private final List<Sink> sinks;
	private final SoundMixer mixer;
	private final LinkedBlockingQueue<Item> queue = new LinkedBlockingQueue<>();
	private final CountDownLatch[] done;
	private final @Nullable IOException[] errors;
	private final long[] written;
	private final Runnable after;
	private final Thread thread;
	private volatile boolean ending;

	/**
	 * @param playing all sounds the game plays, may change at any time
	 * @param except sounds that are left out, may change at any time
	 * @param sinks one for each view
	 * @param after run (on its own thread) when it doesn't need any sound any more
	 */
	public SoundTrack(Collection<Voice> playing, Set<Pcm> except, List<Sink> sinks, Runnable after) {
		this.after = after;
		this.playing = playing;
		this.except = except;
		this.sinks = List.copyOf(sinks);
		int n = sinks.size();
		mixer = new SoundMixer(n);
		done = new CountDownLatch[n];
		for (int i = 0; i < n; i++) done[i] = new CountDownLatch(1);
		errors = new IOException[n];
		written = new long[n];
		thread = new Thread(this::run, "FPV recorder sound");
		thread.setDaemon(true);
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		thread.start();
	}

	/**
	 * One screen frame.
	 *
	 * @param film seconds since the videos began
	 * @param loudness what the game's volumes are multiplied by
	 */
	public void moment(long nanos, double film, float loudness, List<SoundMixer.Hearing> hearings) {
		if (!ending) queue.add(new Moment(nanos, film, loudness, hearings));
	}

	/** A view's video is this long. Its sound is finished in the background. */
	public void end(int view, double film) {
		queue.add(new End(view, film));
	}

	/** No more moments will come. Call after the last {@link #end}. (Never interrupt the thread: that would close the file it's writing to.) */
	public void close() {
		ending = true;
		for (int v = 0; v < sinks.size(); v++) queue.add(new End(v, 0)); // whatever wasn't ended yet
	}

	/** Waits until a view's sound is finished after {@link #end}, and says what went wrong, if something did. */
	public @Nullable IOException await(int view, long timeoutMs) {
		try {
			if (!done[view].await(timeoutMs, TimeUnit.MILLISECONDS)) return new IOException("the sound wasn't finished in time");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new IOException("interrupted", e);
		}
		return errors[view];
	}

	private void run() {
		try {
			mixAll();
		} catch (RuntimeException e) {
			// The videos go on without it, and the pilot is told.
			for (int v = 0; v < sinks.size(); v++) {
				if (done[v].getCount() > 0 && errors[v] == null) errors[v] = new IOException("mixing failed (" + e + ")", e);
			}
		} finally {
			for (int v = 0; v < sinks.size(); v++) if (done[v].getCount() > 0) finish(v, null, 0);
			after.run();
		}
	}

	private void mixAll() {
		Moment last = null;
		int open = sinks.size();
		while (open > 0) {
			Item item;
			try {
				item = queue.take();
				if (item instanceof Moment m) {
					long early = m.nanos + DELAY - System.nanoTime();
					if (early > 0 && !ending) TimeUnit.NANOSECONDS.sleep(early);
				}
			} catch (InterruptedException e) {
				break;
			}
			if (item instanceof Moment m) {
				// The videos may have begun a while before the first screen frame. That's part of them, or all of the sound would come too early.
				if (last == null) last = new Moment(m.nanos - Math.round(m.film * 1e9), 0, m.loudness, m.hearings);
				last = mix(last, m);
			} else if (item instanceof End e) {
				if (done[e.view].getCount() == 0) continue;
				finish(e.view, last, e.film);
				open--;
			}
		}
	}

	private static long frames(double film) {
		return Math.round(film * SoundMixer.RATE);
	}

	/** Mixes from one moment to the next. Returns the one to go on from. */
	private Moment mix(Moment a, Moment b) {
		int n = (int) (frames(b.film) - frames(a.film));
		if (n < LEAST) {
			// (The later one's ears count, from the earlier one's time on.)
			return new Moment(a.nanos, a.film, b.loudness, b.hearings);
		}
		long shown = (long) ((b.film - a.film) * 1e9);
		long from = b.nanos - a.nanos > shown * CUT ? b.nanos - shown : a.nanos;
		mixer.mix(n, from, b.nanos, playing, except, b.loudness, b.hearings, this::write);
		return b;
	}

	private void write(int view, byte[] pcm, int length) {
		if (done[view].getCount() == 0 || errors[view] != null) return;
		try {
			sinks.get(view).write(pcm, length);
			written[view] += length / 4;
		} catch (IOException e) {
			errors[view] = e;
		}
	}

	/** Silence for what's missing to the end of the video (a frame or two), then the file is done. */
	private void finish(int view, @Nullable Moment last, double film) {
		try {
			long missing = frames(film) - written[view];
			if (last != null && errors[view] == null && missing > 0) {
				byte[] silence = new byte[(int) Math.min(missing, SoundMixer.RATE) * 4];
				for (; missing > 0; missing -= silence.length / 4) write(view, silence, (int) Math.min(silence.length, missing * 4));
			}
			sinks.get(view).close();
		} catch (IOException e) {
			if (errors[view] == null) errors[view] = e;
		} finally {
			done[view].countDown();
		}
	}
}
