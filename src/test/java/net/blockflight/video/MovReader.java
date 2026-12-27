package net.blockflight.video;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Test helper: parses the parts of a .mov that {@link MovWriter} produces. */
final class MovReader {
	final List<String> topLevel = new ArrayList<>();
	int width;
	int height;
	int timescale;
	long mediaDuration;
	String fourcc;
	final List<Long> offsets = new ArrayList<>();
	final List<Integer> sizes = new ArrayList<>();
	final List<Integer> durations = new ArrayList<>();
	/** The sound track: its kind (null: none), rate, length in frames, and all its samples one after the other. */
	String soundFourcc;
	int soundRate;
	long soundFrames;
	byte[] sound;
	final byte[] file;

	private int track;
	private final List<int[]> soundRuns = new ArrayList<>();
	private final List<Long> soundOffsets = new ArrayList<>();

	MovReader(Path path) throws IOException {
		file = Files.readAllBytes(path);
		ByteBuffer b = ByteBuffer.wrap(file);
		parse(b, 0, file.length, true);
		if (soundFourcc != null) readSound();
	}

	private void readSound() {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		for (int i = 0; i < soundOffsets.size(); i++) {
			int frames = 0;
			for (int[] run : soundRuns) if (i + 1 >= run[0]) frames = run[1];
			out.write(file, (int) (long) soundOffsets.get(i), frames * 4);
		}
		sound = out.toByteArray();
	}

	/** Reads a box of the second track. */
	private void soundBox(ByteBuffer b, String type, int body) {
		switch (type) {
			case "mdhd" -> {
				soundRate = b.getInt(body + 12);
				soundFrames = Integer.toUnsignedLong(b.getInt(body + 16));
			}
			case "stsd" -> {
				soundFourcc = new String(file, body + 12, 4, StandardCharsets.US_ASCII);
				int entry = body + 8;
				if (b.getShort(entry + 24) != 2 || b.getShort(entry + 26) != 16 || (b.getInt(entry + 32) >>> 16) != 48000) throw new IllegalStateException("not 16-bit stereo at 48 kHz");
			}
			case "stts" -> {
				if (b.getInt(body + 4) != 1 || b.getInt(body + 12) != 1) throw new IllegalStateException("every frame lasts one unit");
				if (Integer.toUnsignedLong(b.getInt(body + 8)) != soundFrames) throw new IllegalStateException("stts doesn't say how long the sound is");
			}
			case "stsc" -> {
				for (int i = 0; i < b.getInt(body + 4); i++) soundRuns.add(new int[] {b.getInt(body + 8 + i * 12), b.getInt(body + 12 + i * 12)});
			}
			case "stsz" -> {
				if (b.getInt(body + 4) != 4 || Integer.toUnsignedLong(b.getInt(body + 8)) != soundFrames) throw new IllegalStateException("stsz of the sound");
			}
			case "co64" -> {
				for (int i = 0; i < b.getInt(body + 4); i++) soundOffsets.add(b.getLong(body + 8 + i * 8));
			}
			default -> {
			}
		}
	}

	byte[] sample(int i) {
		int off = (int) (long) offsets.get(i);
		byte[] out = new byte[sizes.get(i)];
		System.arraycopy(file, off, out, 0, out.length);
		return out;
	}

	private void parse(ByteBuffer b, int start, int end, boolean top) {
		int p = start;
		while (p + 8 <= end) {
			long size = Integer.toUnsignedLong(b.getInt(p));
			String type = new String(file, p + 4, 4, StandardCharsets.US_ASCII);
			int header = 8;
			if (size == 1) {
				size = b.getLong(p + 8);
				header = 16;
			}
			if (size < header || p + size > end) throw new IllegalStateException("Bad box " + type + " size " + size + " at " + p);
			if (top) topLevel.add(type);
			int body = p + header;
			int boxEnd = (int) (p + size);
			if (type.equals("trak")) track++;
			if (track == 2 && !List.of("trak", "mdia", "minf", "stbl").contains(type)) {
				soundBox(b, type, body);
				p = boxEnd;
				continue;
			}
			switch (type) {
				case "moov", "trak", "mdia", "minf", "stbl" -> parse(b, body, boxEnd, false);
				case "tkhd" -> {
					width = b.getInt(body + 76) >>> 16;
					height = b.getInt(body + 80) >>> 16;
				}
				case "mdhd" -> {
					timescale = b.getInt(body + 12);
					mediaDuration = Integer.toUnsignedLong(b.getInt(body + 16));
				}
				case "stsd" -> fourcc = new String(file, body + 12, 4, StandardCharsets.US_ASCII);
				case "stts" -> {
					int n = b.getInt(body + 4);
					for (int i = 0; i < n; i++) {
						int count = b.getInt(body + 8 + i * 8);
						int dur = b.getInt(body + 12 + i * 8);
						for (int k = 0; k < count; k++) durations.add(dur);
					}
				}
				case "stsz" -> {
					int n = b.getInt(body + 8);
					for (int i = 0; i < n; i++) sizes.add(b.getInt(body + 12 + i * 4));
				}
				case "co64" -> {
					int n = b.getInt(body + 4);
					for (int i = 0; i < n; i++) offsets.add(b.getLong(body + 8 + i * 8));
				}
				default -> {
				}
			}
			p = boxEnd;
		}
		if (p != end) throw new IllegalStateException("Trailing bytes in box ending at " + end);
	}
}
