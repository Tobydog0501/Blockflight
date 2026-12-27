package net.blockflight.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import javax.sound.sampled.AudioFormat;
import org.jspecify.annotations.Nullable;

/**
 * A decoded sound, or a piece of one: 16-bit samples, those of a frame's channels next to each other. It's the game's own memory, not a copy. The game lets go of
 * them once OpenAL has them, and so does this if it knows the file: then they're only there while a recording needs them.
 */
public final class Pcm {
	/** Decodes a sound's file again. */
	public interface File {
		@Nullable Pcm read() throws IOException;
	}

	private volatile @Nullable ShortBuffer samples;
	private volatile @Nullable File file;
	public final int channels;
	/** Frames a second. */
	public final int rate;
	public final int frames;

	private Pcm(ShortBuffer samples, int channels, int rate) {
		this.samples = samples;
		this.channels = channels;
		this.rate = rate;
		this.frames = samples.remaining() / channels;
	}

	/** Null for a kind of sound that Minecraft doesn't have. */
	public static @Nullable Pcm of(@Nullable ByteBuffer data, AudioFormat format) {
		int channels = format.getChannels();
		if (data == null || format.getSampleSizeInBits() != 16 || channels < 1 || channels > 2 || !(format.getSampleRate() > 0)) {
			return null;
		}
		return new Pcm(data.duplicate().order(format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).asShortBuffer(), channels, Math.round(format.getSampleRate()));
	}

	/** Which file it's from: so its samples needn't be kept. */
	public synchronized void from(File where) {
		if (file != null) return;
		file = where;
		samples = null;
	}

	public boolean hasFile() {
		return file != null;
	}

	/** Lets go of the samples, if they can be read again. */
	public synchronized void letGo() {
		if (file != null) samples = null;
	}

	/** Whether its samples are in memory. */
	public boolean loaded() {
		return samples != null;
	}

	/** Its samples, from the file if they aren't there. */
	ShortBuffer samples() {
		ShortBuffer s = samples;
		return s != null ? s : read();
	}

	private synchronized ShortBuffer read() {
		ShortBuffer s = samples;
		File f = file;
		if (s != null || f == null) return s != null ? s : ShortBuffer.allocate(frames * channels);
		try {
			Pcm again = f.read();
			s = again == null ? null : like(again);
		} catch (IOException e) {
			// The resource pack may be gone. The video goes on without this sound.
		}
		if (s == null) s = ShortBuffer.allocate(frames * channels);
		samples = s;
		return s;
	}

	/** The other one's samples, as long and with as many channels as this has: another mod may have changed the sound for OpenAL after it was read. */
	private @Nullable ShortBuffer like(Pcm other) {
		ShortBuffer from = other.samples;
		if (from == null || other.rate != rate) return null;
		if (other.channels == channels && other.frames >= frames) return from;
		ShortBuffer to = ShortBuffer.allocate(frames * channels);
		for (int i = 0; i < Math.min(frames, other.frames); i++) {
			for (int c = 0; c < channels; c++) {
				int v = from.get(i * other.channels + Math.min(c, other.channels - 1));
				if (channels < other.channels) v = (v + from.get(i * other.channels + 1)) / 2;
				to.put(i * channels + c, (short) v);
			}
		}
		return to;
	}

	/** One of its {@link #samples()}, -1..1. */
	float at(ShortBuffer samples, int frame, int channel) {
		return samples.get(frame * channels + channel) / 32768F;
	}
}
