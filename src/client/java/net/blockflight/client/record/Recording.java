package net.blockflight.client.record;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import net.blockflight.Blockflight;
import net.blockflight.audio.SoundMixer;
import net.blockflight.audio.SoundTrack;
import net.blockflight.audio.WavWriter;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
import net.blockflight.video.FfmpegEncoder;
import net.blockflight.video.FfmpegLocator;
import net.blockflight.video.MjpegMovEncoder;
import net.blockflight.video.PixelFormat;
import net.blockflight.video.VideoEncoder;
import org.jspecify.annotations.Nullable;

/**
 * One video file of a recording: copies the pictures it's given off the graphics card and hands them to its encoder. {@link Recorder} makes one per
 * filmed view, all on the same clock, so the files stay in sync.
 */
final class Recording {
	/** Memory budget for raw frames waiting to be encoded, for all files of a recording together. */
	private static final long FRAME_POOL_BYTES = 256L << 20;
	/** And for the frames on their way from the graphics card. */
	private static final long READBACK_BYTES = 128L << 20;

	/** The view it films, or null: whatever the screen shows. */
	final ClientConfig.@Nullable CameraView view;
	/** Its camera, for the pictures that have to be drawn for it (null if it films the screen). */
	final @Nullable ExtraView extra;
	/** Include the OSD and the rest of the HUD. Only what a pilot sees in the goggles has one. */
	final boolean withHud;
	final VideoEncoder<?> encoder;
	/** E.g. "MP4 NVENC". */
	final String formatLabel;
	/** No more pictures: its encoder failed, or its view can't be drawn. The other files go on. */
	boolean ended;
	/** It ended because its view couldn't be drawn. */
	boolean undrawable;

	/** Where ffmpeg is, for an MP4, and the file its sound is written to until it's put into the video. */
	private final @Nullable String ffmpeg;
	private final Path wav;
	/** What went wrong with the sound: the video is fine without it. */
	@Nullable IOException soundError;

	private final FrameGrabber grabber;
	private final ConcurrentLinkedQueue<byte[]> pool = new ConcurrentLinkedQueue<>();
	private final AtomicInteger pooled = new AtomicInteger();
	private final int poolMax;
	private final int frameBytes;
	/**
	 * Whether pictures are still taken over, and returned frame buffers go back into the pool: only while recording. A finished recording's
	 * buffers are dropped, so they don't sit in memory until the game's next cleanup. Volatile: the read-back worker checks it.
	 */
	private volatile boolean open = true;
	private long lastSlot = -1;
	/** Video frames that got no picture, because all read-back buffers were on their way, or because the encoder was too slow. */
	private int late;
	private final AtomicInteger dropped = new AtomicInteger();
	private int drawn;
	private long drawNanos;

	/**
	 * @param files how many files the recording has, to share out memory and processor threads
	 * @param ffmpeg null: the built-in MOV encoder
	 */
	Recording(ClientConfig.@Nullable CameraView view, int w, int h, ClientConfig.Recording cfg, FfmpegLocator.@Nullable Found ffmpeg, Path file, int files)
		throws IOException {
		this.view = view;
		this.ffmpeg = ffmpeg == null ? null : ffmpeg.path();
		String name = file.getFileName().toString();
		wav = file.resolveSibling(name.substring(0, name.lastIndexOf('.')) + ".wav");
		extra = view == null ? null : new ExtraView(view);
		withHud = cfg.recordOsd && (view == null || view == ClientConfig.CameraView.FPV);

		// ffmpeg gets NV12 made on the GPU (3/8 of the bytes, no CPU color conversion); the built-in
		// MJPEG encoder needs RGBA. RGBA is also the fallback if the conversion shader doesn't work here.
		FrameGrabber g = null;
		if (ffmpeg != null) {
			try {
				g = new FrameGrabber(w, h, readbackSlots(w, h, PixelFormat.NV12, files), PixelFormat.NV12);
			} catch (RuntimeException e) {
				Blockflight.LOGGER.warn("FPV recorder: GPU color conversion unavailable, sending RGBA to ffmpeg", e);
			}
		}
		grabber = g != null ? g : new FrameGrabber(w, h, readbackSlots(w, h, PixelFormat.RGBA, files), PixelFormat.RGBA);
		PixelFormat pixels = grabber.format();
		frameBytes = pixels.frameBytes(w, h);
		poolMax = (int) Math.max(4, Math.min(16, FRAME_POOL_BYTES / files / frameBytes));
		try {
			if (ffmpeg != null) {
				String args;
				if (!cfg.ffmpegArgs.isBlank()) {
					args = cfg.ffmpegArgs;
					formatLabel = "MP4";
				} else if (cfg.hardwareEncoder && ffmpeg.hw() != null) {
					args = ffmpeg.hw().args;
					formatLabel = "MP4 " + ffmpeg.hw().displayName;
				} else {
					args = FfmpegEncoder.DEFAULT_ARGS;
					formatLabel = "MP4 x264";
				}
				encoder = new FfmpegEncoder(ffmpeg.path(), args, w, h, cfg.fps, pixels, file, log(file), 60_000, this::recycle);
			} else {
				MjpegMovEncoder.checkAvailable();
				int threads = Math.max(1, (MjpegMovEncoder.defaultThreads() + files - 1) / files);
				encoder = new MjpegMovEncoder(w, h, cfg.fps, file, (float) cfg.jpegQuality, threads, this::recycle);
				formatLabel = "MOV";
			}
		} catch (IOException | RuntimeException | LinkageError e) {
			grabber.close();
			throw e;
		}
	}

	/** Where its sound goes: into the MOV file right away, or beside an MP4 until that's finished. */
	SoundTrack.Sink openSound() throws IOException {
		return encoder instanceof MjpegMovEncoder mov ? mov.sound() : new WavWriter(wav, SoundMixer.RATE);
	}

	/** After its sound and its pictures are complete: puts the sound of an MP4 into it. */
	void joinSound() {
		if (ffmpeg == null || !Files.exists(wav)) return;
		try {
			if (encoder.error() != null) {
				Files.delete(wav);
			} else if (soundError == null) {
				FfmpegEncoder.join(ffmpeg, encoder.file, wav, log(encoder.file), 300_000);
			}
		} catch (IOException e) {
			Blockflight.LOGGER.warn("FPV recorder: could not put {} into {}", wav.getFileName(), encoder.file.getFileName(), e);
			soundError = e;
		}
	}

	/** The file with its sound, if that's still beside the video. */
	@Nullable Path soundFile() {
		return Files.exists(wav) ? wav : null;
	}

	/**
	 * How many frames may be on their way from the graphics card at once. Usually it's a frame or two behind, but more if it can't keep up, and then every screen frame
	 * goes into the video.
	 */
	private static int readbackSlots(int w, int h, PixelFormat pixels, int files) {
		return (int) Math.max(3, Math.min(8, READBACK_BYTES / files / pixels.frameBytes(w, h)));
	}

	/** Where ffmpeg's messages go: every ffmpeg needs a file of its own. */
	private Path log(Path file) {
		return file.resolveSibling("ffmpeg" + suffix(view) + ".log");
	}

	/** What the name of a view's file ends with. */
	static String suffix(ClientConfig.@Nullable CameraView view) {
		return view == null ? "" : switch (view) {
			case FPV -> "_fpv";
			case CHASE -> "_chase";
			case LINE_OF_SIGHT -> "_line-of-sight";
		};
	}

	/** Whether pictures have to be drawn for it now. Otherwise the screen has what it films (or there is nothing to film but the screen). */
	boolean needsDrawing() {
		if (extra == null || ended) return false;
		FpvSession session = FpvSession.get();
		if (session.active()) return extra.view != ClientConfig.get().cameraView || extra.zooms();
		return ExtraViews.staying() && extra.canStay();
	}

	/** Takes over the picture in {@code target} for a video frame, if it doesn't have one yet. */
	void capture(RenderTarget target, long slot) {
		if (ended || slot <= lastSlot) return;
		// The first picture counts from the very start, or the files wouldn't be in sync.
		long at = lastSlot < 0 ? 0 : slot;
		lastSlot = slot;
		if (!grabber.grab(target, data -> deliver(data, at))) late++;
	}

	/** Read-back callback (worker thread): copies the frame into a pooled buffer (top row first) and hands it to the encoder. */
	private void deliver(ByteBuffer data, long slot) {
		if (!open) return;
		byte[] frame = pool.poll();
		if (frame == null) {
			if (pooled.get() >= poolMax) {
				dropped.incrementAndGet();
				return;
			}
			pooled.incrementAndGet();
			frame = new byte[frameBytes];
		}
		if (grabber.format() == PixelFormat.NV12) {
			// Already top-down (the shader flipped it).
			data.get(0, frame, 0, frame.length);
		} else {
			int row = encoder.width * 4;
			int h = encoder.height;
			for (int y = 0; y < h; y++) {
				data.get((h - 1 - y) * row, frame, y * row, row);
			}
		}
		if (!encoder.offer(frame, slot)) {
			recycle(frame);
			dropped.incrementAndGet();
		}
	}

	private void recycle(byte[] frame) {
		if (open) pool.offer(frame);
	}

	/** Notes that a picture was drawn for it, and how long that kept the render thread busy. */
	void drew(long nanos) {
		drawn++;
		drawNanos += nanos;
	}

	/** Keeps the pictures that are still on their way from the graphics card moving. */
	void pump() {
		grabber.pump();
	}

	boolean settled() {
		return grabber.inFlight() == 0;
	}

	int dropped() {
		return late + dropped.get();
	}

	/** Lets go of the graphics card's part. The grabbers that aren't free yet go to {@code retiring}: they have to be pumped until they are. */
	void release(List<FrameGrabber> retiring) {
		Blockflight.LOGGER.info("FPV recorder: stopped {} ({}); {} frames grabbed, {} dropped by the encoder, {} by the graphics card, {} ms render thread per frame{}",
			encoder.file.getFileName(), formatLabel, grabber.grabbed(), dropped.get(), late, ms(grabber.renderMillisPerFrame()),
			drawn == 0 ? "" : "; " + drawn + " pictures drawn for it, " + ms(drawNanos / 1e6 / drawn) + " ms render thread each");
		open = false;
		pool.clear();
		grabber.close();
		if (!grabber.isDestroyed()) retiring.add(grabber);
	}

	/** The game is closing: lets go of everything at once (frames still on the graphics card are lost). */
	void releaseNow() {
		grabber.closeNow();
		open = false;
		pool.clear();
	}

	/** The recording didn't start after all: leaves no file behind. */
	void abandon(List<FrameGrabber> retiring) {
		release(retiring);
		encoder.close(0, 5000);
		try {
			Files.deleteIfExists(encoder.file);
			if (ffmpeg != null) Files.deleteIfExists(wav);
		} catch (IOException e) {
			Blockflight.LOGGER.debug("FPV recorder: could not delete {}", encoder.file, e);
		}
	}

	private static String ms(double millis) {
		return String.format(Locale.ROOT, "%.2f", millis);
	}

	@Override
	public String toString() {
		return formatLabel + " " + encoder.width + "x" + encoder.height + " " + encoder.fps + "fps, " + grabber.format().ffmpegName + " frames, to " + encoder.file;
	}
}
