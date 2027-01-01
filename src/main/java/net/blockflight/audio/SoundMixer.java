package net.blockflight.audio;

import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Mixes the game's sounds for the views of a recording, each with ears of its own. It does what OpenAL does for the player: a sound gets quieter in a straight line
 * until it's silent at its range, comes from the side it's on, and is played as fast as its pitch says. Sounds in stereo, like music, are the same everywhere.
 * Not for more than one thread.
 */
public final class SoundMixer {
	/** Frames a second in the videos. */
	public static final int RATE = 48000;
	/** How long (frames) a sound that's stopped takes to fade, so that it doesn't click. */
	private static final int FADE = RATE / 250;
	/** The most frames mixed at once. */
	private static final int BLOCK = RATE / 20;
	/** Up to here nothing is changed; what's louder is pressed together, so that it stays below 1. */
	private static final float KNEE = 0.7F;

	/**
	 * A sound that only one view hears, or each differently: the motors of a drone.
	 *
	 * @param key what it is; the same one in the next moment goes on where it was
	 * @param range blocks until it's silent, or 0: as loud everywhere
	 * @param treble what's left of its high tones, 0..1
	 */
	public record Solo(Object key, Pcm sound, double x, double y, double z, float range, float gain, float pitch, float treble) {
	}

	/** What one view hears at a moment: with which ears, and which solos (they loop). */
	public record Hearing(Ears ears, List<Solo> solos) {
	}

	/** Where a sound is, and how loud it was for each view when it was last mixed. */
	private static final class Playing {
		double at;
		boolean fresh = true;
		final float[] left;
		final float[] right;
		/** Only solos have one. */
		@Nullable Treble treble;

		Playing(int views) {
			left = new float[views];
			right = new float[views];
		}
	}

	private final int views;
	private final Map<Voice, Playing> voices = new IdentityHashMap<>();
	private final List<Map<Object, Playing>> solos = new ArrayList<>();
	private final float[][] left;
	private final float[][] right;
	private float[][] source = new float[2][BLOCK * 2];

	public SoundMixer(int views) {
		this.views = views;
		left = new float[views][BLOCK];
		right = new float[views][BLOCK];
		for (int i = 0; i < views; i++) solos.add(new HashMap<>());
	}

	/** Where the mixed sound goes: {@code frames} frames of 16-bit stereo, little-endian. */
	public interface Out {
		void write(int view, byte[] pcm, int length);
	}

	/**
	 * Mixes the next {@code frames} frames, which is what was to be heard from {@code from} to {@code to} (System.nanoTime).
	 *
	 * @param playing all sounds the game plays
	 * @param except sounds that aren't mixed: the ones the solos stand for
	 * @param loudness what every sound's volume is multiplied by
	 */
	public void mix(int frames, long from, long to, Collection<Voice> playing, Set<Pcm> except, float loudness, List<Hearing> hearings, Out out) {
		for (int done = 0; done < frames; ) {
			int n = Math.min(BLOCK, frames - done);
			long a = from + (to - from) * done / frames;
			long b = from + (to - from) * (done + n) / frames;
			block(n, a, b, playing, except, loudness, hearings);
			for (int v = 0; v < views; v++) {
				byte[] pcm = bytes(left[v], right[v], n);
				out.write(v, pcm, pcm.length);
			}
			done += n;
		}
	}

	private void block(int n, long from, long to, Collection<Voice> playing, Set<Pcm> except, float loudness, List<Hearing> hearings) {
		for (int v = 0; v < views; v++) {
			java.util.Arrays.fill(left[v], 0, n, 0);
			java.util.Arrays.fill(right[v], 0, n, 0);
		}
		for (Voice voice : playing) voices.computeIfAbsent(voice, x -> new Playing(views));
		for (Iterator<Map.Entry<Voice, Playing>> it = voices.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Voice, Playing> e = it.next();
			if (!voice(e.getKey(), e.getValue(), n, from, to, except, loudness, hearings) && !playing.contains(e.getKey())) it.remove();
		}
		for (int v = 0; v < views; v++) {
			Hearing h = hearings.get(v);
			Map<Object, Playing> known = solos.get(v);
			for (Solo s : h.solos) {
				if (s.sound.frames == 0) continue;
				Playing p = known.computeIfAbsent(s.key, x -> new Playing(views));
				if (p.treble == null) p.treble = new Treble();
				p.treble.set(s.treble, RATE);
				float[] sides = sides(h.ears, s.x, s.y, s.z, s.range, s.gain, false);
				double step = s.pitch * s.sound.rate / RATE;
				read(s.sound, null, 0, s.sound.channels, true, p.at, n * step);
				add(v, p, 0, n, step, s.sound.channels, sides);
				p.at = (p.at + n * step) % s.sound.frames;
				p.fresh = false;
			}
			known.keySet().removeIf(key -> h.solos.stream().noneMatch(s -> s.key.equals(key)));
		}
	}

	/** Adds one of the game's sounds. False once it's over. */
	private boolean voice(Voice voice, Playing p, int n, long from, long to, Set<Pcm> except, float loudness, List<Hearing> hearings) {
		Voice.State s = voice.state(from);
		if (s == null || s.sound() != null && except.contains(s.sound())) return false;
		if (s.startNanos() >= to) return true;
		if (s.stopped() && s.stopNanos() <= from) return false;
		if (s.paused()) return true;
		int first = 0;
		if (p.fresh) {
			// It began in this block, or was there already when the recording started.
			if (s.startNanos() > from) {
				first = (int) Math.min(n - 1, (s.startNanos() - from) * n / Math.max(1, to - from));
			} else {
				p.at = s.played();
			}
		}
		int last = n;
		if (s.stopped() && s.stopNanos() < to) last = (int) Math.max(first + 1, (s.stopNanos() - from) * n / Math.max(1, to - from));
		long length = s.sound() != null ? s.sound().frames : ends(s);
		if (length <= 0) return false;
		if (s.looping() && s.sound() != null) p.at %= length;
		else if (p.at >= length) return s.sound() == null; // (more of a stream may come)
		double step = s.pitch() * (double) s.rate() / RATE;
		int count = last - first;
		read(s.sound(), s.pieces(), s.before(), s.channels(), s.looping(), p.at, count * step);
		boolean ending = last < n;
		for (int v = 0; v < views; v++) {
			float[] sides = sides(hearings.get(v).ears, s.x(), s.y(), s.z(), s.range(), s.gain() * loudness, s.relative());
			if (ending) {
				int fade = Math.min(FADE, count);
				add(v, p, first, first + count - fade, step, s.channels(), sides);
				skip = (count - fade) * step;
				add(v, p, first + count - fade, last, step, s.channels(), new float[2]);
				skip = 0;
			} else {
				add(v, p, first, last, step, s.channels(), sides);
			}
		}
		p.at += count * step;
		p.fresh = false;
		return !ending;
	}

	private static long ends(Voice.State s) {
		long end = s.before();
		for (Pcm piece : s.pieces()) end += piece.frames;
		return end;
	}

	/** How loud it is for these ears, left and right. */
	private static float[] sides(Ears ears, double x, double y, double z, float range, float gain, boolean relative) {
		double loud = gain;
		double side = 0;
		if (relative) {
			side = Math.max(-1, Math.min(1, x));
		} else if (range > 0) {
			loud *= Math.max(0, 1 - ears.distance(x, y, z) / range);
			side = ears.side(x, y, z);
		}
		double angle = (side + 1) * Math.PI / 4;
		return new float[] {(float) (loud * Math.cos(angle)), (float) (loud * Math.sin(angle))};
	}

	// ------------------------------------------------------------------ samples

	/** Where in {@link #source} the sound begins that's added next (frames of the sound). */
	private double skip;
	private double fraction;

	/** Reads what's needed to play {@code length} frames of a sound from {@code at} on, and one more before and two after them, into {@link #source}. */
	private void read(@Nullable Pcm sound, Pcm @Nullable [] pieces, long before, int channels, boolean loop, double at, double length) {
		long first = (long) Math.floor(at) - 1;
		int count = (int) Math.ceil(length) + 5;
		fraction = at - Math.floor(at);
		if (source[0].length < count) source = new float[2][count * 2];
		for (int c = 0; c < channels; c++) {
			float[] to = source[c];
			if (sound != null) {
				int frames = sound.frames;
				ShortBuffer samples = sound.samples();
				for (int i = 0; i < count; i++) {
					long f = first + i;
					if (loop && frames > 0) f = Math.floorMod(f, (long) frames);
					to[i] = f >= 0 && f < frames ? sound.at(samples, (int) f, c) : 0;
				}
			} else {
				long start = before;
				java.util.Arrays.fill(to, 0, count, 0);
				for (Pcm piece : pieces) {
					int i0 = (int) Math.max(0, start - first);
					int i1 = (int) Math.min(count, start + piece.frames - first);
					ShortBuffer samples = piece.samples();
					for (int i = i0; i < i1; i++) to[i] = piece.at(samples, (int) (first + i - start), Math.min(c, piece.channels - 1));
					start += piece.frames;
				}
			}
		}
	}

	/** Adds {@link #source} to a view's sound from frame {@code from} to {@code to}, as loud as it was at first and as {@code sides} say at the end. */
	private void add(int view, Playing p, int from, int to, double step, int channels, float[] sides) {
		int n = to - from;
		if (n <= 0) return;
		float l1 = sides[0];
		float r1 = sides[1];
		if (channels == 2) {
			// Nothing comes from a side: both channels as they are.
			float whole = (float) Math.hypot(l1, r1);
			l1 = whole;
			r1 = whole;
		}
		float l0 = p.fresh ? l1 : p.left[view];
		float r0 = p.fresh ? r1 : p.right[view];
		p.left[view] = l1;
		p.right[view] = r1;
		if (l0 == 0 && r0 == 0 && l1 == 0 && r1 == 0) return;
		float[] a = source[0];
		float[] b = source[channels - 1];
		float[] outL = left[view];
		float[] outR = right[view];
		double at = fraction + skip;
		Treble treble = channels == 1 ? p.treble : null;
		for (int i = 0; i < n; i++) {
			double q = at + i * step;
			int k = (int) q;
			float t = (float) (q - k);
			float g = (i + 1F) / n;
			float x = smooth(a, k, t);
			if (treble != null) x = treble.next(x);
			float y = a == b ? x : smooth(b, k, t);
			outL[from + i] += x * (l0 + (l1 - l0) * g);
			outR[from + i] += y * (r0 + (r1 - r0) * g);
		}
	}

	/** Between the samples k + 1 and k + 2, on a curve through those around them. */
	private static float smooth(float[] s, int k, float t) {
		float p0 = s[k];
		float p1 = s[k + 1];
		float p2 = s[k + 2];
		float p3 = s[k + 3];
		return p1 + 0.5F * t * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)));
	}

	private static byte[] bytes(float[] l, float[] r, int n) {
		byte[] out = new byte[n * 4];
		for (int i = 0; i < n; i++) {
			int a = Math.round(press(l[i]) * 32767);
			int b = Math.round(press(r[i]) * 32767);
			out[4 * i] = (byte) a;
			out[4 * i + 1] = (byte) (a >> 8);
			out[4 * i + 2] = (byte) b;
			out[4 * i + 3] = (byte) (b >> 8);
		}
		return out;
	}

	/** Many loud sounds at once are more than a file can hold: the peaks get rounder instead of being cut off. */
	static float press(float v) {
		float a = Math.abs(v);
		if (a <= KNEE) return v;
		float over = (a - KNEE) / (1 - KNEE);
		return Math.copySign(KNEE + (1 - KNEE) * (float) Math.tanh(over), v);
	}
}
