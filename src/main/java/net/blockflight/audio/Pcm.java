package net.blockflight.audio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import javax.sound.sampled.AudioFormat;
import org.jspecify.annotations.Nullable;

/** A decoded sound, or a piece of one: 16-bit samples, those of a frame's channels next to each other. It's the game's own memory, not a copy. */
public final class Pcm {
	private final ShortBuffer samples;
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

	/** A sample, -1..1. */
	float at(int frame, int channel) {
		return samples.get(frame * channels + channel) / 32768F;
	}
}
