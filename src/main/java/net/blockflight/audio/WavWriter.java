package net.blockflight.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** A WAV file with 16-bit stereo sound, written while it's recorded. */
public final class WavWriter implements SoundTrack.Sink {
	private static final int HEADER = 44;

	private final FileChannel out;
	private final int rate;
	private final ByteBuffer buffer = ByteBuffer.allocateDirect(1 << 16);
	private long bytes;

	public WavWriter(Path path, int rate) throws IOException {
		this.rate = rate;
		out = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
		out.write(header(0));
	}

	private ByteBuffer header(long data) {
		// (A file of more than 4 GB, six hours, says it has as much as it can say.)
		int size = (int) Math.min(data, 0xFFFFFFFFL - HEADER);
		ByteBuffer b = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN);
		b.put(ascii("RIFF")).putInt(size + HEADER - 8).put(ascii("WAVE"));
		b.put(ascii("fmt ")).putInt(16).putShort((short) 1).putShort((short) 2).putInt(rate).putInt(rate * 4).putShort((short) 4).putShort((short) 16);
		b.put(ascii("data")).putInt(size);
		return b.flip();
	}

	private static byte[] ascii(String s) {
		return s.getBytes(StandardCharsets.US_ASCII);
	}

	@Override
	public void write(byte[] pcm, int length) throws IOException {
		for (int at = 0; at < length; ) {
			int n = Math.min(buffer.remaining(), length - at);
			buffer.put(pcm, at, n);
			at += n;
			if (!buffer.hasRemaining()) flush();
		}
		bytes += length;
	}

	private void flush() throws IOException {
		buffer.flip();
		while (buffer.hasRemaining()) out.write(buffer);
		buffer.clear();
	}

	@Override
	public void close() throws IOException {
		try {
			flush();
			out.write(header(bytes), 0);
		} finally {
			out.close();
		}
	}
}
