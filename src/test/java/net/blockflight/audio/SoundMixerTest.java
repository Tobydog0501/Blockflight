package net.blockflight.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntToDoubleFunction;
import javax.sound.sampled.AudioFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The sound of recordings: how loud a sound is and from which side, its pitch, loops, streams, when it starts and ends, and that the sound is as long as the video. */
class SoundMixerTest {
	private static final long MS = 1_000_000;
	/** At the origin, looking north (-z): the right ear points east. */
	private static final Ears HERE = new Ears(0, 0, 0, 1, 0, 0);

	private final Set<Voice> playing = ConcurrentHashMap.newKeySet();

	private static Pcm sound(int frames, int channels, int rate, IntToDoubleFunction... wave) {
		ByteBuffer b = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < frames; i++) for (int c = 0; c < channels; c++) b.putShort((short) Math.round(wave[c].applyAsDouble(i) * 32767));
		b.flip();
		return Pcm.of(b, new AudioFormat(rate, 16, channels, true, false));
	}

	private static Pcm sine(double hz, double seconds, int rate, double loud) {
		return sound((int) (seconds * rate), 1, rate, i -> loud * Math.sin(2 * Math.PI * hz * i / rate));
	}

	private Voice voice(Pcm sound, double x, double y, double z, float range) {
		Voice v = new Voice();
		v.attach(sound);
		v.position(x, y, z);
		v.range(range);
		playing.add(v);
		return v;
	}

	/** What each view hears, left and right by turns. */
	private float[][] mix(int frames, long from, long to, SoundMixer mixer, List<SoundMixer.Hearing> hearings) {
		ByteArrayOutputStream[] out = new ByteArrayOutputStream[hearings.size()];
		for (int i = 0; i < out.length; i++) out[i] = new ByteArrayOutputStream();
		mixer.mix(frames, from, to, playing, Set.of(), 1, hearings, (v, pcm, n) -> out[v].write(pcm, 0, n));
		float[][] all = new float[out.length][];
		for (int v = 0; v < out.length; v++) {
			ByteBuffer b = ByteBuffer.wrap(out[v].toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
			all[v] = new float[b.remaining() / 2];
			for (int i = 0; i < all[v].length; i++) all[v][i] = b.getShort() / 32767F;
			assertEquals(frames * 2, all[v].length);
		}
		return all;
	}

	private float[] second(Ears ears) {
		return mix(48000, 0, 1000 * MS, new SoundMixer(1), List.of(new SoundMixer.Hearing(ears, List.of())))[0];
	}

	private static double rms(float[] lr, int side, int from, int to) {
		double s = 0;
		for (int i = from; i < to; i++) s += lr[2 * i + side] * lr[2 * i + side];
		return Math.sqrt(s / (to - from));
	}

	/** How strong this tone is in it (its amplitude). */
	private static double tone(float[] lr, int side, int from, int to, double hz) {
		double re = 0;
		double im = 0;
		for (int i = from; i < to; i++) {
			double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * (i - from) / (to - from));
			re += w * lr[2 * i + side] * Math.cos(2 * Math.PI * hz * i / 48000);
			im += w * lr[2 * i + side] * Math.sin(2 * Math.PI * hz * i / 48000);
		}
		return 4 * Math.hypot(re, im) / (to - from);
	}

	@Test
	void quieterInAStraightLineAndFromItsSide() {
		Voice v = voice(sine(500, 3, 44100, 0.5), 0, 0, -16, 64);
		v.play(0);
		float[] ahead = second(HERE);
		// Three quarters of its loudness, shared between both ears.
		assertEquals(0.5 * 0.75 * Math.sqrt(0.5), tone(ahead, 0, 9600, 38400, 500), 0.004);
		assertEquals(rms(ahead, 0, 9600, 38400), rms(ahead, 1, 9600, 38400), 1e-4);
		// The same with the right ear, and then the left one, towards it.
		assertEquals(0.375, tone(second(new Ears(0, 0, 0, 0, 0, -1)), 1, 9600, 38400, 500), 0.004);
		assertTrue(rms(second(new Ears(0, 0, 0, 0, 0, -1)), 0, 9600, 38400) < 1e-3);
		assertTrue(rms(second(new Ears(0, 0, 0, 0, 0, 1)), 1, 9600, 38400) < 1e-3);
		// Out of range there's nothing, and without a range it's as loud everywhere.
		assertEquals(0, rms(second(new Ears(0, 0, 60, 1, 0, 0)), 0, 0, 48000), 1e-6);
		v.range(0);
		assertEquals(0.5 * Math.sqrt(0.5), tone(second(new Ears(0, 0, 500, 1, 0, 0)), 0, 9600, 38400, 500), 0.004);
	}

	@Test
	void eachViewHasItsOwnEars() {
		voice(sine(500, 3, 48000, 0.5), 0, 0, 0, 100).play(0);
		float[][] two = mix(48000, 0, 1000 * MS, new SoundMixer(2),
			List.of(new SoundMixer.Hearing(HERE, List.of()), new SoundMixer.Hearing(new Ears(80, 0, 0, 1, 0, 0), List.of())));
		double near = Math.hypot(rms(two[0], 0, 4800, 48000), rms(two[0], 1, 4800, 48000));
		double far = Math.hypot(rms(two[1], 0, 4800, 48000), rms(two[1], 1, 4800, 48000));
		assertEquals(0.2, far / near, 0.01, "80 of 100 blocks away: a fifth as loud");
	}

	@Test
	void loopsGoOnWithoutAClickAndPitchMakesThemHigher() {
		// 100 whole periods, so that the end fits the beginning.
		Voice v = voice(sound(9600, 1, 48000, i -> 0.5 * Math.sin(2 * Math.PI * 100 * i / 9600)), 0, 0, -1, 0);
		v.looping(true);
		v.pitch(1.5F, 0);
		v.play(0);
		float[] out = second(HERE);
		assertEquals(0.5 * Math.sqrt(0.5), tone(out, 0, 4800, 43200, 750), 0.004, "500 Hz at 1.5 times the speed");
		double steepest = 0;
		for (int i = 1; i < 48000; i++) steepest = Math.max(steepest, Math.abs(out[2 * i] - out[2 * i - 2]));
		assertTrue(steepest < 1.05 * 0.5 * Math.sqrt(0.5) * 2 * Math.PI * 750 / 48000, "no click: " + steepest);
	}

	@Test
	void soundsStartAndEndWhenTheyDoInTheGame() {
		Voice v = voice(sound(4800, 1, 48000, i -> 0.5), 0, 0, -1, 0);
		v.play(300 * MS);
		float[] out = second(HERE);
		assertEquals(0, rms(out, 0, 0, 14390), 1e-6, "silent until it starts");
		assertEquals(0.5 * Math.sqrt(0.5), rms(out, 0, 14410, 19190), 0.004, "then it's there");
		assertEquals(0, rms(out, 0, 19210, 48000), 1e-6, "a tenth of a second later it's over");
	}

	/** The mixer reads a long sound while a short one begins and ends. */
	@Test
	void aShortSoundIsntLostWhenTheMixerIsLate() {
		Voices game = new Voices();
		game.hold();
		SoundMixer mixer = new SoundMixer(1);
		List<SoundMixer.Hearing> here = List.of(new SoundMixer.Hearing(HERE, List.of()));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		mixer.mix(4800, 0, 100 * MS, game.all(), Set.of(), 1, here, (v, pcm, n) -> out.write(pcm, 0, n));
		Voice step = new Voice();
		step.attach(sine(1000, 0.036, 48000, 0.5));
		game.play(step, 120 * MS);
		game.end(step, 170 * MS);
		mixer.mix(9600, 100 * MS, 300 * MS, game.all(), Set.of(), 1, here, (v, pcm, n) -> out.write(pcm, 0, n));
		ByteBuffer b = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
		float[] heard = new float[b.remaining() / 2];
		for (int i = 0; i < heard.length; i++) heard[i] = b.getShort() / 32767F;
		assertTrue(rms(heard, 0, 5800, 7400) > 0.1, "it's in the recording, at 120 ms");
		assertEquals(0, rms(heard, 0, 0, 5700), 1e-6, "and not before");
		assertEquals(0, rms(heard, 0, 7600, 14400), 1e-6, "nor after");

		Voice later = new Voice();
		game.play(later, 6000 * MS);
		assertEquals(List.of(later), List.copyOf(game.all()), "one that ended long ago is forgotten");
		game.end(later, 6100 * MS);
		assertEquals(1, game.all().size());
		assertTrue(game.release() && game.all().isEmpty(), "and all that have ended, once nothing is recorded");
		game.play(step, 6200 * MS);
		game.end(step, 6300 * MS);
		assertTrue(game.all().isEmpty(), "without a recording none is kept");
	}

	@Test
	void stoppedSoundsFadeAndPausedOnesWait() {
		Voice v = voice(sine(1000, 5, 48000, 0.5), 0, 0, -1, 0);
		v.play(0);
		v.stop(500 * MS);
		float[] out = second(HERE);
		assertTrue(rms(out, 0, 4800, 23700) > 0.2);
		assertEquals(0, rms(out, 0, 24010, 48000), 1e-6);

		// It has played for a second before the recording starts, 0.4 of them paused.
		playing.clear();
		Voice w = voice(sound(480000, 1, 48000, i -> i / 480000.0), 0, 0, -1, 0);
		w.play(0);
		w.pause(300 * MS);
		w.unpause(700 * MS);
		float[] later = mix(4800, 1000 * MS, 1100 * MS, new SoundMixer(1), List.of(new SoundMixer.Hearing(HERE, List.of())))[0];
		assertEquals(0.6 / 10, later[2 * 10] / Math.sqrt(0.5), 0.0005, "it's where it was in the game");
	}

	@Test
	void musicIsTheSameOnBothSidesHoweverOneTurns() {
		Voice v = new Voice();
		v.relative(true);
		// In pieces, as the game decodes it: each goes on where the last one ended.
		for (int k = 0; k < 4; k++) {
			int start = k * 12000;
			v.append(sound(12000, 2, 48000, i -> 0.5 * Math.sin(2 * Math.PI * 440 * (start + i) / 48000), i -> 0.25 * Math.sin(2 * Math.PI * 880 * (start + i) / 48000)), 0);
		}
		playing.add(v);
		v.play(0);
		float[] out = second(new Ears(1000, 0, 0, 0, 0, 1));
		assertEquals(0.5, tone(out, 0, 0, 47000, 440), 0.004, "the left channel");
		assertEquals(0.25, tone(out, 1, 0, 47000, 880), 0.004, "the right one");
		double steepest = 0;
		for (int i = 1; i < 47000; i++) steepest = Math.max(steepest, Math.abs(out[2 * i] - out[2 * i - 2]));
		assertTrue(steepest < 1.05 * 0.5 * 2 * Math.PI * 440 / 48000, "no gap between the pieces: " + steepest);
	}

	@Test
	void solosAreForOneViewAndTheGamesOwnAreLeftOut() {
		Pcm motor = sound(9600, 1, 48000, i -> 0.5 * Math.sin(2 * Math.PI * 100 * i / 9600));
		Voice v = voice(motor, 0, 0, -1, 0);
		v.looping(true);
		v.play(0);
		SoundMixer mixer = new SoundMixer(2);
		List<SoundMixer.Hearing> hearings = List.of(new SoundMixer.Hearing(HERE, List.of(new SoundMixer.Solo("a", motor, 0, 0, -10, 20, 0.8F, 1.2F, 1))),
			new SoundMixer.Hearing(HERE, List.of()));
		List<float[]> out = new ArrayList<>(List.of(new float[96000], new float[96000]));
		int[] at = {0, 0};
		for (int k = 0; k < 10; k++) {
			mixer.mix(4800, k * 100 * MS, (k + 1) * 100 * MS, playing, Set.of(motor), 1, hearings, (view, pcm, n) -> {
				ByteBuffer b = ByteBuffer.wrap(pcm, 0, n).order(ByteOrder.LITTLE_ENDIAN);
				while (b.hasRemaining()) out.get(view)[at[view]++] = b.getShort() / 32767F;
			});
		}
		assertEquals(0.5 * 0.8 * 0.5 * Math.sqrt(0.5), tone(out.get(0), 0, 4800, 43200, 600), 0.004, "the first view hears it at its own pitch, without a break");
		assertEquals(0, rms(out.get(1), 0, 0, 48000), 1e-6, "the other one nothing");
	}

	/** What's left of a tone of this pitch in a solo that has {@code treble} of its high tones left. */
	private double left(double hz, float treble) {
		Pcm tone = sound(48000, 1, 48000, i -> 0.3 * Math.sin(2 * Math.PI * hz * i / 48000));
		return tone(mix(48000, 0, 1000 * MS, new SoundMixer(1), List.of(new SoundMixer.Hearing(HERE,
			List.of(new SoundMixer.Solo("a", tone, 0, 0, -1, 0, 1, 1, treble)))))[0], 0, 9600, 38400, hz) / (0.3 * Math.sqrt(0.5));
	}

	@Test
	void solosLoseTheirHighTones() {
		for (double hz : new double[] {200, 1000, 5000, 12000}) assertEquals(1, left(hz, 1), 0.01, "nothing is taken off at " + hz);
		assertEquals(0.35, left(5000, 0.35F), 0.01, "as OpenAL means it: the number is for 5000 Hz");
		assertTrue(left(300, 0.35F) > 0.97, "low tones stay");
		assertTrue(left(1000, 0.12F) > 0.85);
		assertTrue(left(12000, 0.35F) < 0.17);
		double last = 1;
		for (double hz = 500; hz < 16000; hz *= 1.5) {
			double now = left(hz, 0.12F);
			assertTrue(now < last, "less and less of it: " + hz);
			last = now;
		}
	}

	@Test
	void tooMuchAtOnceIsPressedTogether() {
		for (int i = 0; i < 12; i++) voice(sine(300 + 50 * i, 3, 48000, 0.8), 0, 0, -1, 0).play(0);
		float most = 0;
		for (float s : second(HERE)) most = Math.max(most, Math.abs(s));
		assertTrue(most > 0.95 && most <= 1, "loud, but not cut off: " + most);
		assertEquals(0.5F, SoundMixer.press(0.5F));
		assertEquals(-SoundMixer.press(0.9F), SoundMixer.press(-0.9F));
	}

	/** Frames as uneven as they are in the game, one freeze that the videos leave out, and one view that ends early. */
	@Test
	void theSoundIsAsLongAsTheVideo(@TempDir Path dir) throws Exception {
		Path a = dir.resolve("a.wav");
		Path b = dir.resolve("b.wav");
		Voice v = voice(sine(500, 60, 48000, 0.3), 0, 0, -1, 0);
		long start = System.nanoTime() - 20_000 * MS; // (all of it is in the past: nothing has to wait)
		v.play(start);
		SoundTrack track = new SoundTrack(playing, Set.of(), List.of(new WavWriter(a, SoundMixer.RATE), new WavWriter(b, SoundMixer.RATE)), () -> { });
		List<SoundMixer.Hearing> hearings = List.of(new SoundMixer.Hearing(HERE, List.of()), new SoundMixer.Hearing(HERE, List.of()));
		java.util.Random random = new java.util.Random(4);
		long now = start;
		double film = 0;
		while (film < 5) {
			track.moment(now, film, 1, hearings);
			double dt = 0.002 + random.nextDouble() * 0.05;
			boolean frozen = film > 2 && now - start < 6000 * MS;
			now += (long) ((frozen ? dt + 7 : dt) * 1e9);
			film += dt;
			if (film > 3 && film < 3.06) track.end(1, film);
		}
		track.end(0, film + 1 / 60.0);
		track.close();
		assertNull(track.await(0, 10_000));
		assertNull(track.await(1, 10_000));
		long frames = (Files.size(a) - 44) / 4;
		assertEquals(Math.round((film + 1 / 60.0) * SoundMixer.RATE), frames, "to the frame");
		assertTrue(Files.size(b) < Files.size(a) * 0.65, "the other one ended early");
		ByteBuffer h = ByteBuffer.wrap(Files.readAllBytes(a)).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(frames * 4, Integer.toUnsignedLong(h.getInt(40)));
		assertEquals(48000, h.getInt(24));
		// It's there all the time, also around the freeze.
		for (int s = 0; s < 49; s++) {
			double sum = 0;
			for (int i = 0; i < 4800; i++) sum += Math.pow(h.getShort(44 + (s * 4800 + i) * 4) / 32767.0, 2);
			assertEquals(0.3 * 0.5, Math.sqrt(sum / 4800), 0.01, "tenth " + s);
		}
	}

	/** The videos begin a moment before the first screen frame is drawn. What's played later has to come at its time all the same. */
	@Test
	void theFirstPictureIsLate(@TempDir Path dir) throws Exception {
		Path a = dir.resolve("a.wav");
		long start = System.nanoTime() - 20_000 * MS;
		voice(sine(500, 0.2, 48000, 0.5), 0, 0, -1, 0).play(start + 1000 * MS);
		SoundTrack track = new SoundTrack(playing, Set.of(), List.of(new WavWriter(a, SoundMixer.RATE)), () -> { });
		for (int i = 0; i <= 30; i++) track.moment(start + (300 + i * 50) * MS, 0.3 + i * 0.05, 1, List.of(new SoundMixer.Hearing(HERE, List.of())));
		track.end(0, 1.8);
		track.close();
		assertNull(track.await(0, 10_000));
		ByteBuffer h = ByteBuffer.wrap(Files.readAllBytes(a)).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(Math.round(1.8 * SoundMixer.RATE), (h.capacity() - 44) / 4);
		int first = 0;
		while (Math.abs(h.getShort(44 + first * 4)) < 300) first++;
		assertEquals(48_000, first, 48, "one second after the recording began is one second into the video");
	}

	/** Whatever goes wrong in there, the videos get finished. */
	@Test
	void aBrokenSoundDoesntHoldUpTheVideo(@TempDir Path dir) throws Exception {
		Set<Voice> broken = new java.util.AbstractSet<>() {
			@Override
			public java.util.Iterator<Voice> iterator() {
				throw new IllegalStateException("broken");
			}

			@Override
			public int size() {
				return 1;
			}
		};
		Path file = dir.resolve("a.wav");
		java.util.concurrent.CountDownLatch over = new java.util.concurrent.CountDownLatch(1);
		SoundTrack track = new SoundTrack(broken, Set.of(), List.of(new WavWriter(file, SoundMixer.RATE)), over::countDown);
		long past = System.nanoTime() - 5000 * MS;
		for (int i = 0; i < 5; i++) track.moment(past + i * 100 * MS, i * 0.1, 1, List.of(new SoundMixer.Hearing(HERE, List.of())));
		track.end(0, 0.5);
		track.close();
		assertTrue(track.await(0, 5000).getMessage().contains("broken"));
		assertTrue(Files.exists(file));
		assertTrue(over.await(5, java.util.concurrent.TimeUnit.SECONDS), "whoever holds the sounds is told in any case");
		// And one whose file can't be written any more.
		SoundTrack full = new SoundTrack(playing, Set.of(), List.of(new SoundTrack.Sink() {
			@Override
			public void write(byte[] pcm, int length) throws java.io.IOException {
				throw new java.io.IOException("disk full");
			}

			@Override
			public void close() {
			}
		}), () -> { });
		for (int i = 0; i < 5; i++) full.moment(past + i * 100 * MS, i * 0.1, 1, List.of(new SoundMixer.Hearing(HERE, List.of())));
		full.end(0, 0.5);
		full.close();
		assertEquals("disk full", full.await(0, 5000).getMessage());
	}

	/** The samples of a sound from a file are read again for a recording, and only then. */
	@Test
	void samplesAreReadAgain() {
		int[] reads = {0};
		Pcm kept = sine(440, 0.5, 44100, 0.5);
		Pcm sound = sine(440, 0.5, 44100, 0.5);
		sound.letGo();
		assertTrue(sound.loaded(), "not from a file: they can't be read again");
		sound.from(() -> {
			reads[0]++;
			return sine(440, 0.5, 44100, 0.5);
		});
		assertTrue(!sound.loaded() && sound.hasFile() && sound.frames == kept.frames && sound.rate == 44100, "it still knows how long it is");
		for (int i = 0; i < 1000; i++) assertEquals(kept.at(kept.samples(), i, 0), sound.at(sound.samples(), i, 0));
		assertEquals(1, reads[0], "once is enough");
		sound.letGo();
		assertTrue(!sound.loaded());
		assertEquals(kept.at(kept.samples(), 77, 0), sound.at(sound.samples(), 77, 0));
		assertEquals(2, reads[0]);
	}

	/** Another mod may play a sound in another form than the file has it (in mono, so that it comes from somewhere), and the file may be gone by now. */
	@Test
	void anotherFileThanBefore() {
		Pcm mono = sound(100, 1, 48000, i -> 0.25);
		mono.from(() -> sound(100, 2, 48000, i -> 0.5, i -> 0));
		assertEquals(0.25, mono.at(mono.samples(), 50, 0), 1e-3, "both sides together");
		Pcm stereo = sound(100, 2, 48000, i -> 0.5, i -> 0.5);
		stereo.from(() -> sound(60, 1, 48000, i -> 0.5));
		assertEquals(0.5, stereo.at(stereo.samples(), 59, 1), 1e-3);
		assertEquals(0, stereo.at(stereo.samples(), 60, 1), "shorter now: silence after it");
		Pcm gone = sound(100, 1, 48000, i -> 0.5);
		gone.from(() -> {
			throw new java.io.IOException("no such file");
		});
		assertEquals(0, gone.at(gone.samples(), 50, 0));
		Pcm slower = sound(100, 1, 48000, i -> 0.5);
		slower.from(() -> sound(100, 1, 22050, i -> 0.5));
		assertEquals(0, slower.at(slower.samples(), 50, 0), "at another speed it would be wrong");
	}
}
