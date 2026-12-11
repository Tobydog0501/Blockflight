package net.blockflight.client.record;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.blockflight.Blockflight;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
import net.blockflight.video.FfmpegEncoder;
import net.blockflight.video.FfmpegLocator;
import net.blockflight.video.MjpegMovEncoder;
import net.blockflight.video.PixelFormat;
import net.blockflight.video.VideoEncoder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * In-game DVR. Records the game view to a video file while the RECORD switch/key is on (or, optionally,
 * while the quad is armed).
 *
 * <p>Timing: the video has a constant frame rate. Each rendered frame belongs to slot
 * {@code floor(seconds * fps)}; only the first rendered frame of each slot is grabbed. Slots without a
 * frame repeat the previous one (see {@link VideoEncoder}).
 */
public final class Recorder {
	private static final Recorder INSTANCE = new Recorder();
	/** Keep recording this long after disarming when auto-recording. */
	private static final long AUTO_TAIL_NANOS = TimeUnit.SECONDS.toNanos(2);
	/** Memory budget for raw frames waiting to be encoded. */
	private static final long FRAME_POOL_BYTES = 256L << 20;
	private static final int READBACK_SLOTS = 3;

	private enum State { IDLE, RECORDING, STOPPING }

	private State state = State.IDLE;
	private boolean want;
	/** Set when starting failed; cleared once the switch/key goes off, so we don't retry every frame. */
	private boolean blocked;
	private long lastArmedNanos = Long.MIN_VALUE;

	/** Volatile: the read-back worker checks it (see {@link #deliver}). */
	private volatile @Nullable VideoEncoder<?> encoder;
	private @Nullable FrameGrabber grabber;
	/** Closed grabbers whose last frames are still being read back; pumped every frame until they're freed. */
	private final List<FrameGrabber> retiring = new ArrayList<>();
	private final ConcurrentLinkedQueue<byte[]> pool = new ConcurrentLinkedQueue<>();
	private final AtomicInteger pooled = new AtomicInteger();
	private volatile int poolMax;
	private volatile int frameBytes;
	/**
	 * Whether returned frame buffers go back into the pool: only while recording. A finished recording's buffers are
	 * dropped, so they don't sit in memory (up to 16 frames) until the next recording.
	 */
	private volatile boolean poolOpen;
	private boolean captureAfterGui;
	private int fps;
	private long startNanos;
	private long lastSlot;
	private long endSlot;
	private int stopFrames;
	private final AtomicInteger dropped = new AtomicInteger();
	private String formatLabel = "";
	private @Nullable Path lastSaved;
	/** Encoders still finishing their file in the background. */
	private final Set<VideoEncoder<?>> finishing = ConcurrentHashMap.newKeySet();

	private Recorder() {
	}

	public static Recorder get() {
		return INSTANCE;
	}

	/** Starts looking for ffmpeg in the background so the first recording doesn't wait for it. */
	public static void init() {
		FfmpegLocator.locate(ClientConfig.get().recording.ffmpegPath);
	}

	public boolean isRecording() {
		return state == State.RECORDING;
	}

	/** The most recent successfully saved video (null if none yet this session). */
	public @Nullable Path lastSaved() {
		return lastSaved;
	}

	/** Seconds since recording started (0 when idle). */
	public double elapsedSeconds() {
		return state == State.IDLE ? 0 : (System.nanoTime() - startNanos) / 1e9;
	}

	// ------------------------------------------------------------------ client tick

	/** Decides whether we should be recording. Call every client tick, after the bindings were updated. */
	public void tick(Minecraft mc) {
		boolean inWorld = mc.level != null && mc.player != null;
		ClientConfig.Recording cfg = ClientConfig.get().recording;
		boolean auto = false;
		if (cfg.autoRecordWhenArmed) {
			FpvSession s = FpvSession.get();
			long now = System.nanoTime();
			if (s.active() && s.state().armed) {
				lastArmedNanos = now;
				auto = true;
			} else {
				auto = lastArmedNanos != Long.MIN_VALUE && now - lastArmedNanos < AUTO_TAIL_NANOS;
			}
		}
		boolean w = inWorld && (Bindings.isOn(Action.RECORD) || auto);
		if (!w) blocked = false;
		want = w && !blocked;
		if (!inWorld) {
			Bindings.clearToggle(Action.RECORD);
		}
	}

	// ------------------------------------------------------------------ render thread

	/**
	 * Called twice per rendered frame: before the GUI is drawn ({@code afterGui = false}, clean picture) and
	 * after it ({@code afterGui = true}, with OSD/HUD).
	 */
	public void onFrame(RenderTarget target, boolean afterGui) {
		if (!retiring.isEmpty()) {
			for (FrameGrabber g : retiring) g.pump();
			retiring.removeIf(FrameGrabber::isDestroyed);
		}
		switch (state) {
			case IDLE -> {
				if (want && !afterGui) start(target);
			}
			case RECORDING -> {
				VideoEncoder<?> enc = encoder;
				if (!want || enc == null || enc.error() != null) {
					beginStop();
				} else if (afterGui == captureAfterGui) {
					capture(target);
				}
			}
			case STOPPING -> {
				if (grabber != null) grabber.pump();
				if (afterGui && (grabber == null || grabber.inFlight() == 0 || ++stopFrames > 30)) {
					finishInBackground();
				}
			}
		}
	}

	private void start(RenderTarget target) {
		Minecraft mc = Minecraft.getInstance();
		ClientConfig.Recording cfg = ClientConfig.get().recording;
		try {
			int[] size = outputSize(target.width, target.height, cfg.resolution);
			int w = size[0];
			int h = size[1];
			Path dir = mc.gameDirectory.toPath().resolve("fpv_recordings");
			Files.createDirectories(dir);

			FfmpegLocator.Found ffmpeg = chooseFfmpeg(cfg);
			String ext = ffmpeg != null ? "mp4" : "mov";
			Path file = uniqueFile(dir, Util.getFilenameFormattedDateTime(), ext);
			fps = cfg.fps;
			// ffmpeg gets NV12 made on the GPU (3/8 of the bytes, no CPU color conversion); the built-in
			// MJPEG encoder needs RGBA. RGBA is also the fallback if the conversion shader doesn't work here.
			grabber = null;
			if (ffmpeg != null) {
				try {
					grabber = new FrameGrabber(w, h, READBACK_SLOTS, PixelFormat.NV12);
				} catch (RuntimeException e) {
					Blockflight.LOGGER.warn("FPV recorder: GPU color conversion unavailable, sending RGBA to ffmpeg", e);
				}
			}
			if (grabber == null) {
				grabber = new FrameGrabber(w, h, READBACK_SLOTS, PixelFormat.RGBA);
			}
			PixelFormat pixels = grabber.format();
			frameBytes = pixels.frameBytes(w, h);
			poolMax = (int) Math.max(4, Math.min(16, FRAME_POOL_BYTES / frameBytes));
			pool.clear();
			pooled.set(0);
			poolOpen = true;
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
				encoder = new FfmpegEncoder(ffmpeg.path(), args, w, h, fps, pixels, file, dir.resolve("ffmpeg.log"), 60_000, this::recycle);
			} else {
				MjpegMovEncoder.checkAvailable();
				encoder = new MjpegMovEncoder(w, h, fps, file, (float) cfg.jpegQuality, MjpegMovEncoder.defaultThreads(), this::recycle);
				formatLabel = "MOV";
			}
		} catch (Exception | LinkageError e) {
			Blockflight.LOGGER.warn("FPV recorder: could not start", e);
			poolOpen = false;
			pool.clear();
			if (encoder != null) encoder.close(0, 5000);
			encoder = null;
			if (grabber != null) grabber.close();
			grabber = null;
			failStart(e.getMessage() == null ? e.toString() : e.getMessage());
			return;
		}
		captureAfterGui = cfg.recordOsd;
		startNanos = System.nanoTime();
		lastSlot = -1;
		dropped.set(0);
		stopFrames = 0;
		state = State.RECORDING;
		String info = formatLabel + " " + grabber.width() + "x" + grabber.height() + " " + fps + "fps";
		Blockflight.LOGGER.info("FPV recorder: recording {} ({} frames) to {}", info, grabber.format().ffmpegName, encoder.file);
		if (!FpvSession.lookingThroughGoggles()) {
			// In the goggles the OSD shows REC instead (an action-bar line would end up in OSD recordings).
			//? if >=26.1 {
			mc.gui.hud.setOverlayMessage(Component.literal("● REC  " + info).withStyle(ChatFormatting.RED), false);
			//?} else {
			/*mc.gui.setOverlayMessage(Component.literal("● REC  " + info).withStyle(ChatFormatting.RED), false);
			*///?}
		}
	}

	/** The ffmpeg to use, or null for the built-in MOV encoder. Throws if MP4 was forced but there's no ffmpeg. */
	private static FfmpegLocator.@Nullable Found chooseFfmpeg(ClientConfig.Recording cfg) throws IOException {
		if (cfg.format == ClientConfig.Recording.Format.MOV_BUILTIN) return null;
		var search = FfmpegLocator.locate(cfg.ffmpegPath);
		Optional<FfmpegLocator.Found> found;
		if (cfg.format == ClientConfig.Recording.Format.MP4_FFMPEG) {
			try {
				found = search.get(10, TimeUnit.SECONDS);
			} catch (Exception e) {
				found = Optional.empty();
			}
			if (found.isEmpty()) {
				throw new IOException("ffmpeg not found. Install it, set \"ffmpegPath\" in config/blockflight/client.json, or pick the MOV format.");
			}
		} else {
			found = search.getNow(Optional.empty());
		}
		return found.orElse(null);
	}

	private void failStart(String reason) {
		blocked = true;
		want = false;
		Bindings.clearToggle(Action.RECORD);
		chat(Component.literal("Recording failed: " + reason).withStyle(ChatFormatting.RED));
	}

	private void capture(RenderTarget target) {
		long slot = (long) ((System.nanoTime() - startNanos) * (double) fps / 1e9);
		if (slot <= lastSlot) return;
		lastSlot = slot;
		VideoEncoder<?> enc = encoder;
		FrameGrabber g = grabber;
		if (enc == null || g == null) return;
		PixelFormat pixels = g.format();
		if (!g.grab(target, data -> deliver(enc, pixels, data, slot))) {
			dropped.incrementAndGet();
		}
	}

	/** Read-back callback (worker thread): copies the frame into a pooled buffer (top row first) and hands it to the encoder. */
	private void deliver(VideoEncoder<?> enc, PixelFormat pixels, ByteBuffer data, long slot) {
		if (enc != encoder) return;
		byte[] frame = pool.poll();
		if (frame == null) {
			if (pooled.get() >= poolMax) {
				dropped.incrementAndGet();
				return;
			}
			pooled.incrementAndGet();
			frame = new byte[frameBytes];
		}
		if (pixels == PixelFormat.NV12) {
			// Already top-down (the shader flipped it).
			data.get(0, frame, 0, frame.length);
		} else {
			int row = enc.width * 4;
			int h = enc.height;
			for (int y = 0; y < h; y++) {
				data.get((h - 1 - y) * row, frame, y * row, row);
			}
		}
		if (!enc.offer(frame, slot)) {
			recycle(frame);
			dropped.incrementAndGet();
		}
	}

	private void recycle(byte[] frame) {
		if (poolOpen && frame.length == frameBytes) pool.offer(frame);
	}

	private void beginStop() {
		long now = (long) ((System.nanoTime() - startNanos) * (double) fps / 1e9);
		endSlot = Math.max(lastSlot + 1, now);
		state = State.STOPPING;
		stopFrames = 0;
	}

	private void finishInBackground() {
		VideoEncoder<?> enc = encoder;
		FrameGrabber g = grabber;
		if (g != null) {
			Blockflight.LOGGER.info("FPV recorder: stopped ({}); {} frames grabbed, {} dropped, {} ms render thread per frame",
				formatLabel, g.grabbed(), dropped.get(), String.format(java.util.Locale.ROOT, "%.2f", g.renderMillisPerFrame()));
			g.close();
			if (!g.isDestroyed()) retiring.add(g);
		}
		grabber = null;
		encoder = null;
		state = State.IDLE;
		poolOpen = false;
		pool.clear();
		if (enc == null) return;
		int lost = dropped.get();
		long end = endSlot;
		finishing.add(enc);
		Thread t = new Thread(() -> {
			try {
				enc.close(end, 120_000);
				Minecraft.getInstance().execute(() -> report(enc, lost));
			} finally {
				finishing.remove(enc);
			}
		}, "FPV recorder finish");
		t.setDaemon(true);
		t.start();
	}

	private void report(VideoEncoder<?> enc, int lost) {
		Throwable err = enc.error();
		if (err != null) {
			String hint = enc instanceof FfmpegEncoder ? " (see fpv_recordings/ffmpeg.log)" : "";
			chat(Component.literal("Recording failed: " + err.getMessage() + hint).withStyle(ChatFormatting.RED));
			return;
		}
		lastSaved = enc.file;
		long secs = enc.lengthSlots() / enc.fps;
		MutableComponent link = Component.literal(enc.file.getFileName().toString())
			.withStyle(ChatFormatting.UNDERLINE)
			//? if >=1.21.11 {
			.withStyle(s -> s.withClickEvent(new ClickEvent.OpenFile(enc.file.toAbsolutePath().toString())));
			//?} else {
			/*.withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, enc.file.toAbsolutePath().toString())));
			*///?}
		MutableComponent msg = Component.literal("Saved recording ").append(link)
			.append(String.format(" (%d:%02d, %dx%d %dfps)", secs / 60, secs % 60, enc.width, enc.height, enc.fps));
		if (lost > 0) {
			msg.append(Component.literal("  " + lost + " frames dropped - try a lower resolution or frame rate").withStyle(ChatFormatting.YELLOW));
		}
		chat(msg);
	}

	private static void chat(Component c) {
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		if (mc.gui != null && mc.gui.hud != null) {
			mc.gui.hud.getChat().addClientSystemMessage(c);
		//?} else {
		/*if (mc.gui != null) {
			mc.gui.getChat().addMessage(c);
		*///?}
		}
	}

	/** Game is closing: finish the file now (frames still on the GPU are lost). */
	public void shutdown() {
		for (FrameGrabber g : retiring) g.closeNow();
		retiring.clear();
		if (state != State.IDLE) {
			if (state == State.RECORDING) beginStop();
			VideoEncoder<?> enc = encoder;
			if (grabber != null) grabber.closeNow();
			grabber = null;
			encoder = null;
			state = State.IDLE;
			poolOpen = false;
			pool.clear();
			if (enc != null) enc.close(endSlot, 15_000);
		}
		for (VideoEncoder<?> enc : finishing) {
			enc.close(0, 15_000);
		}
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * Video size for the chosen resolution, same aspect ratio as the window. The width is a multiple of 8 so rows of
	 * the one-byte NV12 planes need no padding on read-back; the height is even (NV12 halves it).
	 */
	static int[] outputSize(int windowW, int windowH, ClientConfig.Recording.Resolution res) {
		int w = Math.max(2, windowW);
		int h = Math.max(2, windowH);
		if (res.height > 0 && res.height != h) {
			w = (int) Math.round(w * (double) res.height / h);
			h = res.height;
		}
		if (w > 4096) {
			h = (int) Math.round(h * 4096.0 / w);
			w = 4096;
		}
		return new int[] {Math.max(8, w & ~7), h & ~1};
	}

	private static Path uniqueFile(Path dir, String base, String ext) {
		Path p = dir.resolve(base + "." + ext);
		for (int i = 2; Files.exists(p); i++) {
			p = dir.resolve(base + "_" + i + "." + ext);
		}
		return p;
	}
}
