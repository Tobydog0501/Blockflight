package net.blockflight.video;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import net.blockflight.audio.SoundMixer;
import net.blockflight.audio.SoundTrack;

/**
 * Built-in encoder that needs nothing installed: every frame becomes a JPEG (encoded in parallel),
 * stored in a QuickTime .mov as "Photo - JPEG". Plays in VLC/QuickTime/mpv and imports into editors;
 * files are large (roughly 1-2 GB per minute at 1080p60).
 */
public final class MjpegMovEncoder extends VideoEncoder<byte[]> {
	private final MovWriter mov;
	private final float quality;
	private final ThreadLocal<Worker> workers;

	public static int defaultThreads() {
		return Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 2));
	}

	public MjpegMovEncoder(int width, int height, int fps, Path file, float quality, int threads, Consumer<byte[]> recycle) throws IOException {
		super(width, height, fps, file, recycle, threads * 2 + 2, pool(threads));
		this.quality = Math.max(0.1F, Math.min(1.0F, quality));
		this.workers = ThreadLocal.withInitial(Worker::new);
		this.mov = new MovWriter(file, width, height, fps);
		start();
	}

	/** Fails fast (e.g. a Java runtime without the java.desktop module) before any recording starts. */
	public static void checkAvailable() throws IOException {
		try {
			if (!ImageIO.getImageWritersByFormatName("jpeg").hasNext()) {
				throw new IOException("No JPEG encoder in this Java runtime");
			}
		} catch (LinkageError e) {
			throw new IOException("No JPEG encoder in this Java runtime", e);
		}
	}

	private static ExecutorService pool(int threads) {
		AtomicInteger n = new AtomicInteger();
		return Executors.newFixedThreadPool(Math.max(1, threads), r -> {
			Thread t = new Thread(r, "FPV recorder JPEG " + n.incrementAndGet());
			t.setDaemon(true);
			t.setPriority(Thread.NORM_PRIORITY - 1);
			return t;
		});
	}

	@Override
	protected byte[] prepare(byte[] rgba) throws IOException {
		Worker w = workers.get();
		try {
			return w.encode(rgba);
		} finally {
			recycle.accept(rgba);
		}
	}

	@Override
	protected void write(byte[] jpeg, int slots) throws IOException {
		mov.addSample(jpeg, slots);
	}

	@Override
	protected void finish() throws IOException {
		mov.close();
	}

	/** Where the video's sound goes. It has to be complete before the video is closed. */
	public SoundTrack.Sink sound() {
		return new SoundTrack.Sink() {
			/** Half a second at once. */
			private final byte[] piece = new byte[SoundMixer.RATE / 2 * 4];
			private int filled;

			@Override
			public void write(byte[] pcm, int length) throws IOException {
				for (int at = 0; at < length; ) {
					int n = Math.min(piece.length - filled, length - at);
					System.arraycopy(pcm, at, piece, filled, n);
					filled += n;
					at += n;
					if (filled == piece.length) close();
				}
			}

			@Override
			public void close() throws IOException {
				mov.addSound(piece, filled, SoundMixer.RATE);
				filled = 0;
			}
		};
	}

	/** Per-thread image + JPEG writer, reused for every frame. */
	private final class Worker {
		private final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
		private final byte[] bgr = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
		private final ImageWriter writer;
		private final ImageWriteParam param;
		private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(width * height / 4);

		Worker() {
			Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("jpeg");
			if (!it.hasNext()) throw new IllegalStateException("No JPEG encoder in this Java runtime");
			writer = it.next();
			param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality);
		}

		byte[] encode(byte[] rgba) throws IOException {
			int n = width * height;
			for (int i = 0, s = 0, d = 0; i < n; i++, s += 4, d += 3) {
				bgr[d] = rgba[s + 2];
				bgr[d + 1] = rgba[s + 1];
				bgr[d + 2] = rgba[s];
			}
			bytes.reset();
			try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
				writer.setOutput(out);
				writer.write(null, new IIOImage(image, null, null), param);
			}
			return bytes.toByteArray();
		}
	}
}
