package net.blockflight.video;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/**
 * Minimal QuickTime (.mov) muxer for a video track whose samples are independent images
 * (Motion-JPEG, fourcc {@code jpeg} "Photo - JPEG"), and a sound track with plain 16-bit stereo samples if there's any sound.
 * Samples are streamed into {@code mdat}; the {@code moov} index is written on {@link #close()}. Pictures and sound may come from different threads.
 *
 * <p>Sample durations are in units of 1/{@code timescale} s, so a constant-frame-rate video with
 * timescale = fps can stretch a frame over several frame slots without storing it twice.
 */
public final class MovWriter implements Closeable {
	/** Movie-level timescale (mvhd/tkhd), as most muxers use. */
	private static final int MOVIE_TIMESCALE = 1000;

	private final FileChannel out;
	private final int width;
	private final int height;
	private final int timescale;
	private final String fourcc;
	private final String compressorName;
	private final long mdatStart;
	private long position;

	private long[] offsets = new long[1024];
	private int[] sizes = new int[1024];
	private int[] durations = new int[1024];
	private int count;
	private boolean closed;

	/** Frames of sound a second, and how many there are. */
	private int soundRate;
	private long soundFrames;
	/** Where each piece of sound is, and how many frames it has. */
	private long[] soundOffsets = new long[256];
	private int[] soundSizes = new int[256];
	private int soundCount;

	public MovWriter(Path path, int width, int height, int timescale) throws IOException {
		this(path, width, height, timescale, "jpeg", "Photo - JPEG");
	}

	public MovWriter(Path path, int width, int height, int timescale, String fourcc, String compressorName) throws IOException {
		if (width <= 0 || height <= 0 || width > 0xFFFF || height > 0xFFFF) throw new IllegalArgumentException("Bad size " + width + "x" + height);
		if (timescale <= 0) throw new IllegalArgumentException("Bad timescale " + timescale);
		if (fourcc.length() != 4) throw new IllegalArgumentException("fourcc must be 4 chars");
		this.width = width;
		this.height = height;
		this.timescale = timescale;
		this.fourcc = fourcc;
		this.compressorName = compressorName;
		this.out = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);

		Box ftyp = new Box("ftyp");
		ftyp.fourcc("qt  ");
		ftyp.u32(0x00000200);
		ftyp.fourcc("qt  ");
		writeFully(ftyp.bytes());

		mdatStart = position;
		// 64-bit "largesize" mdat header (size field = 1); the real size is patched in on close.
		ByteBuffer hdr = ByteBuffer.allocate(16);
		hdr.putInt(1).put(ascii("mdat")).putLong(0);
		writeFully(hdr.array());
	}

	/** Appends one sample (a complete image) shown for {@code duration} timescale units. */
	public void addSample(byte[] data, int duration) throws IOException {
		addSample(data, 0, data.length, duration);
	}

	public synchronized void addSample(byte[] data, int off, int len, int duration) throws IOException {
		if (closed) throw new IOException("closed");
		if (duration <= 0) throw new IllegalArgumentException("duration must be > 0");
		if (count == offsets.length) {
			int n = count * 2;
			offsets = Arrays.copyOf(offsets, n);
			sizes = Arrays.copyOf(sizes, n);
			durations = Arrays.copyOf(durations, n);
		}
		offsets[count] = position;
		sizes[count] = len;
		durations[count] = duration;
		count++;
		writeFully(ByteBuffer.wrap(data, off, len));
	}

	/** Appends sound: 16-bit stereo, little-endian. It starts with the first picture. The more at once, the shorter the index. */
	public synchronized void addSound(byte[] pcm, int len, int rate) throws IOException {
		if (closed) throw new IOException("closed");
		if (len <= 0) return;
		if (soundCount == soundOffsets.length) {
			soundOffsets = Arrays.copyOf(soundOffsets, soundCount * 2);
			soundSizes = Arrays.copyOf(soundSizes, soundCount * 2);
		}
		soundRate = rate;
		soundOffsets[soundCount] = position;
		soundSizes[soundCount] = len / 4;
		soundCount++;
		soundFrames += len / 4;
		writeFully(ByteBuffer.wrap(pcm, 0, len));
	}

	/** Total length in timescale units. */
	public synchronized long totalDuration() {
		long d = 0;
		for (int i = 0; i < count; i++) d += durations[i];
		return d;
	}

	/** Writes the index and closes the file. The file is only playable after this. */
	@Override
	public synchronized void close() throws IOException {
		if (closed) return;
		closed = true;
		try {
			long mdatSize = position - mdatStart;
			ByteBuffer size = ByteBuffer.allocate(8).putLong(0, mdatSize);
			out.write(size, mdatStart + 8);
			writeFully(moov());
		} finally {
			out.close();
		}
	}

	// ------------------------------------------------------------------ moov

	private byte[] moov() throws IOException {
		long mediaDuration = totalDuration();
		long movieDuration = mediaDuration * MOVIE_TIMESCALE / timescale;

		Box mvhd = new Box("mvhd");
		mvhd.u32(0); // version + flags
		mvhd.u32(0).u32(0); // creation / modification time
		mvhd.u32(MOVIE_TIMESCALE);
		long soundDuration = soundCount == 0 ? 0 : soundFrames * MOVIE_TIMESCALE / soundRate;
		mvhd.u32(Math.max(movieDuration, soundDuration));
		mvhd.u32(0x00010000); // preferred rate 1.0
		mvhd.u16(0x0100); // preferred volume 1.0
		mvhd.zeros(10);
		matrix(mvhd);
		mvhd.zeros(24); // preview time/duration, poster time, selection time/duration, current time
		mvhd.u32(soundCount == 0 ? 2 : 3); // next track id

		Box tkhd = new Box("tkhd");
		tkhd.u32(0x0000000F); // version 0, flags: enabled | in movie | in preview | in poster
		tkhd.u32(0).u32(0);
		tkhd.u32(1); // track id
		tkhd.u32(0);
		tkhd.u32(movieDuration);
		tkhd.zeros(8);
		tkhd.u16(0).u16(0).u16(0).u16(0); // layer, alternate group, volume, reserved
		matrix(tkhd);
		tkhd.u32((long) width << 16);
		tkhd.u32((long) height << 16);

		Box mdhd = new Box("mdhd");
		mdhd.u32(0);
		mdhd.u32(0).u32(0);
		mdhd.u32(timescale);
		mdhd.u32(mediaDuration);
		mdhd.u16(0x55C4); // language "und"
		mdhd.u16(0); // quality

		Box hdlr = handler("mhlr", "vide", "VideoHandler");

		Box vmhd = new Box("vmhd");
		vmhd.u32(0x00000001);
		vmhd.u16(0x0040); // graphics mode: dither copy
		vmhd.u16(0x8000).u16(0x8000).u16(0x8000);

		Box entry = new Box(fourcc);
		entry.zeros(6);
		entry.u16(1); // data reference index
		entry.u16(0).u16(0); // version, revision
		entry.fourcc("FPVM"); // vendor
		entry.u32(0); // temporal quality
		entry.u32(0x200); // spatial quality: codecNormalQuality
		entry.u16(width).u16(height);
		entry.u32(0x00480000).u32(0x00480000); // 72 dpi
		entry.u32(0); // data size
		entry.u16(1); // frames per sample
		byte[] name = compressorName.getBytes(StandardCharsets.US_ASCII);
		int nameLen = Math.min(31, name.length);
		entry.u8(nameLen);
		entry.raw(name, 0, nameLen);
		entry.zeros(31 - nameLen);
		entry.u16(24); // depth
		entry.u16(0xFFFF); // color table id: none
		Box stsd = new Box("stsd");
		stsd.u32(0).u32(1).child(entry);

		Box stts = new Box("stts");
		stts.u32(0);
		int runs = 0;
		ByteArrayOutputStream runBytes = new ByteArrayOutputStream();
		DataOutputStream rb = new DataOutputStream(runBytes);
		for (int i = 0; i < count; ) {
			int j = i;
			while (j < count && durations[j] == durations[i]) j++;
			rb.writeInt(j - i);
			rb.writeInt(durations[i]);
			runs++;
			i = j;
		}
		stts.u32(runs);
		stts.raw(runBytes.toByteArray(), 0, runBytes.size());

		Box stsc = new Box("stsc");
		stsc.u32(0).u32(1);
		stsc.u32(1).u32(1).u32(1); // first chunk 1: one sample per chunk, description 1

		Box stsz = new Box("stsz");
		stsz.u32(0).u32(0).u32(count);
		for (int i = 0; i < count; i++) stsz.u32(sizes[i]);

		Box co64 = new Box("co64");
		co64.u32(0).u32(count);
		for (int i = 0; i < count; i++) co64.u64(offsets[i]);

		Box stbl = new Box("stbl").child(stsd).child(stts).child(stsc).child(stsz).child(co64);
		Box minf = new Box("minf").child(vmhd).child(handler("dhlr", "alis", "DataHandler")).child(dataInThisFile()).child(stbl);
		Box mdia = new Box("mdia").child(mdhd).child(hdlr).child(minf);
		Box trak = new Box("trak").child(tkhd).child(mdia);
		Box moov = new Box("moov").child(mvhd).child(trak);
		if (soundCount > 0) moov.child(soundTrack(soundDuration));
		return moov.bytes();
	}

	private static Box dataInThisFile() {
		Box alis = new Box("alis");
		alis.u32(0x00000001); // self reference: media is in this file
		Box dref = new Box("dref");
		dref.u32(0).u32(1).child(alis);
		return new Box("dinf").child(dref);
	}

	private Box soundTrack(long movieDuration) {
		Box tkhd = new Box("tkhd");
		tkhd.u32(0x0000000F);
		tkhd.u32(0).u32(0);
		tkhd.u32(2); // track id
		tkhd.u32(0);
		tkhd.u32(movieDuration);
		tkhd.zeros(8);
		tkhd.u16(0).u16(0).u16(0x0100).u16(0); // layer, alternate group, volume 1.0, reserved
		matrix(tkhd);
		tkhd.u32(0).u32(0);

		Box mdhd = new Box("mdhd");
		mdhd.u32(0);
		mdhd.u32(0).u32(0);
		mdhd.u32(soundRate);
		mdhd.u32(soundFrames);
		mdhd.u16(0x55C4);
		mdhd.u16(0);

		Box smhd = new Box("smhd");
		smhd.u32(0).u16(0).u16(0); // balance: middle

		Box entry = new Box("sowt"); // plain samples, little-endian
		entry.zeros(6);
		entry.u16(1); // data reference index
		entry.u16(0).u16(0).u32(0); // version, revision, vendor
		entry.u16(2).u16(16); // channels, bits
		entry.u16(0).u16(0); // compression id, packet size
		entry.u32((long) soundRate << 16);
		Box stsd = new Box("stsd");
		stsd.u32(0).u32(1).child(entry);

		Box stts = new Box("stts");
		stts.u32(0).u32(1).u32(soundFrames).u32(1);

		// Runs of pieces that are equally long.
		Box runs = new Box("runs");
		int entries = 0;
		for (int i = 0; i < soundCount; i++) {
			if (i > 0 && soundSizes[i] == soundSizes[i - 1]) continue;
			runs.u32(i + 1).u32(soundSizes[i]).u32(1);
			entries++;
		}
		Box stsc = new Box("stsc");
		stsc.u32(0).u32(entries).content(runs);

		Box stsz = new Box("stsz");
		stsz.u32(0).u32(4).u32(soundFrames); // every frame has 4 bytes

		Box co64 = new Box("co64");
		co64.u32(0).u32(soundCount);
		for (int i = 0; i < soundCount; i++) co64.u64(soundOffsets[i]);

		Box stbl = new Box("stbl").child(stsd).child(stts).child(stsc).child(stsz).child(co64);
		Box minf = new Box("minf").child(smhd).child(handler("dhlr", "alis", "DataHandler")).child(dataInThisFile()).child(stbl);
		Box mdia = new Box("mdia").child(mdhd).child(handler("mhlr", "soun", "SoundHandler")).child(minf);
		return new Box("trak").child(tkhd).child(mdia);
	}

	private static Box handler(String type, String subtype, String name) {
		Box b = new Box("hdlr");
		b.u32(0);
		b.fourcc(type).fourcc(subtype);
		b.u32(0).u32(0).u32(0); // manufacturer, flags, flags mask
		byte[] n = name.getBytes(StandardCharsets.US_ASCII);
		b.u8(n.length); // QuickTime: Pascal string
		b.raw(n, 0, n.length);
		return b;
	}

	private static void matrix(Box b) {
		b.u32(0x00010000).u32(0).u32(0);
		b.u32(0).u32(0x00010000).u32(0);
		b.u32(0).u32(0).u32(0x40000000);
	}

	private void writeFully(byte[] b) throws IOException {
		writeFully(ByteBuffer.wrap(b));
	}

	private void writeFully(ByteBuffer b) throws IOException {
		while (b.hasRemaining()) {
			position += out.write(b);
		}
	}

	private static byte[] ascii(String s) {
		return s.getBytes(StandardCharsets.US_ASCII);
	}

	/** Atom builder: 32-bit size + type + payload (children appended as payload). */
	private static final class Box {
		private final String type;
		private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
		private final DataOutputStream data = new DataOutputStream(buf);

		Box(String type) {
			this.type = type;
		}

		Box u8(int v) {
			try {
				data.writeByte(v);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return this;
		}

		Box u16(int v) {
			try {
				data.writeShort(v);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return this;
		}

		Box u32(long v) {
			try {
				data.writeInt((int) v);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return this;
		}

		Box u64(long v) {
			try {
				data.writeLong(v);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return this;
		}

		Box fourcc(String s) {
			return raw(ascii(s), 0, 4);
		}

		Box zeros(int n) {
			return raw(new byte[n], 0, n);
		}

		Box raw(byte[] b, int off, int len) {
			buf.write(b, off, len);
			return this;
		}

		/** What another one has in it, without that one's header. */
		Box content(Box c) {
			byte[] b = c.buf.toByteArray();
			return raw(b, 0, b.length);
		}

		Box child(Box c) {
			byte[] b = c.bytes();
			return raw(b, 0, b.length);
		}

		byte[] bytes() {
			byte[] payload = buf.toByteArray();
			ByteBuffer bb = ByteBuffer.allocate(8 + payload.length);
			bb.putInt(8 + payload.length).put(ascii(type)).put(payload);
			return bb.array();
		}
	}
}
