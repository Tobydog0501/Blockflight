package net.blockflight.client.record;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Monitor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.blockflight.Blockflight;
import net.blockflight.audio.SoundTrack;
import net.blockflight.client.BlockflightClient;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.video.FfmpegEncoder;
import net.blockflight.video.FfmpegLocator;
import net.blockflight.video.FilmClock;
import net.blockflight.video.VideoEncoder;
import net.blockflight.video.ViewTurns;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * In-game DVR. Records while the RECORD switch/key is on (or, optionally, while the quad is armed): what the screen shows, or each of the
 * camera views chosen in the settings into a file of its own (see {@link Recording} and {@link ExtraViews}).
 *
 * <p>Timing: the videos have a constant frame rate. Each rendered frame belongs to slot
 * {@code floor(seconds * fps)}; only the first rendered frame of each slot is grabbed. Slots without a
 * frame repeat the previous one (see {@link VideoEncoder}).
 */
public final class Recorder {
	private static final Recorder INSTANCE = new Recorder();
	/** Keep recording this long after disarming when auto-recording. */
	private static final long AUTO_TAIL_NANOS = TimeUnit.SECONDS.toNanos(2);

	private enum State { IDLE, RECORDING, STOPPING }

	private State state = State.IDLE;
	private boolean want;
	/** Set when recording failed; cleared once the switch/key goes off, so we don't retry every frame. */
	private boolean blocked;
	private long lastArmedNanos = Long.MIN_VALUE;

	/** The files of the recording that's running, one for each filmed view. */
	private List<Recording> recordings = List.of();
	/** Which of them get a picture of their own next. */
	private @Nullable ViewTurns turns;
	/** Closed grabbers whose last frames are still being read back; pumped every frame until they're freed. */
	private final List<FrameGrabber> retiring = new ArrayList<>();
	private int fps;
	/** What time it is in the videos. */
	private @Nullable FilmClock clock;
	/** What they hear, or null: the videos have no sound. */
	private @Nullable FilmSound sound;
	private long endSlot;
	private int stopFrames;
	private @Nullable Path lastSaved;
	private List<Path> lastFiles = List.of();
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

	/** The sound of the recording that's running, or null. */
	public @Nullable FilmSound sound() {
		return sound;
	}

	/** The most recent successfully saved video (null if none yet this session). If there were several, the first of them. */
	public @Nullable Path lastSaved() {
		return lastSaved;
	}

	/** All files of the most recent recording that was saved, in the order of the views. */
	public List<Path> lastFiles() {
		return lastFiles;
	}

	/** Seconds since recording started (0 when idle). */
	public double elapsedSeconds() {
		return clock == null ? 0 : clock.seconds(System.nanoTime());
	}

	/** The game was too slow to draw every picture of the outside views, so they get fewer of them for the rest of this recording. */
	public boolean reduced() {
		return turns != null && turns.reduced();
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
				// The end of the drone belongs in the video.
				auto |= state == State.RECORDING && ExtraViews.staying() && recordings.stream().anyMatch(Recording::needsDrawing);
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

	/** Called right before the game draws the screen: draws the pictures of the views that it won't show. */
	public void beforeScreen(RenderTarget target) {
		if (ExtraViews.drawing()) {
			return;
		}
		ExtraViews.loadShaders();
		if (state != State.RECORDING || turns == null) {
			return;
		}
		boolean[] needed = new boolean[recordings.size()];
		for (int i = 0; i < needed.length; i++) needed[i] = recordings.get(i).needsDrawing();
		for (int i : turns.next(elapsedSeconds(), needed)) {
			// The drone flies on in between: each picture shows it where it is now.
			BlockflightClient.onFrame();
			Recording r = recordings.get(i);
			if (!r.needsDrawing()) continue;
			long slot = slot();
			turns.drew(i, elapsedSeconds());
			long t0 = System.nanoTime();
			try {
				ExtraViews.draw(r.extra, () -> r.capture(target, slot));
			} catch (RuntimeException | LinkageError e) {
				Blockflight.LOGGER.error("FPV recorder: could not draw the {} view", r.view, e);
				r.undrawable = true;
				r.ended = true;
			}
			r.drew(System.nanoTime() - t0);
		}
	}

	/**
	 * Called twice per frame on the screen: before the GUI is drawn ({@code afterGui = false}, clean picture) and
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
				endFailed();
				if (!want || recordings.isEmpty()) {
					beginStop();
					return;
				}
				if (!afterGui && sound != null && clock != null) {
					long now = System.nanoTime();
					sound.frame(now, clock.seconds(now));
				}
				long slot = slot();
				for (Recording r : recordings) {
					if (r.withHud == afterGui && !r.needsDrawing()) r.capture(target, slot);
				}
			}
			case STOPPING -> {
				for (Recording r : recordings) r.pump();
				if (afterGui && (recordings.stream().allMatch(Recording::settled) || ++stopFrames > 30)) {
					finishInBackground(recordings);
					recordings = List.of();
					turns = null;
					clock = null;
					state = State.IDLE;
				}
			}
		}
	}

	/** The outside cameras that filmed the drone off the screen need their own picture from now on: the screen goes back to the pilot. */
	void droneLost() {
		FpvCamera screen = FpvCamera.screen;
		for (Recording r : recordings) {
			if (screen != null && r.extra != null && r.view == ClientConfig.get().cameraView && !r.extra.zooms()) r.extra.takeOver(screen);
		}
	}

	private long slot() {
		return clock == null ? 0 : clock.slot(System.nanoTime());
	}

	private void start(RenderTarget target) {
		Minecraft mc = Minecraft.getInstance();
		ClientConfig.Recording cfg = ClientConfig.get().recording;
		List<Recording> started = new ArrayList<>();
		List<SoundTrack.Sink> sinks = new ArrayList<>();
		try {
			int[] size = outputSize(target.width, target.height, cfg.resolution);
			Path dir = mc.gameDirectory.toPath().resolve("fpv_recordings");
			Files.createDirectories(dir);

			FfmpegLocator.Found ffmpeg = chooseFfmpeg(cfg);
			String ext = ffmpeg != null ? "mp4" : "mov";
			fps = cfg.fps;
			List<ClientConfig.CameraView> views = cfg.views.isEmpty() ? Collections.singletonList(null) : cfg.views;
			String name = uniqueName(dir, Util.getFilenameFormattedDateTime(), views, ext);
			for (ClientConfig.CameraView view : views) {
				Path file = dir.resolve(name + Recording.suffix(view) + "." + ext);
				Recording r = new Recording(view, size[0], size[1], cfg, ffmpeg, file, views.size());
				started.add(r);
				if (cfg.sound) sinks.add(r.openSound());
				Blockflight.LOGGER.info("FPV recorder: recording {}{}", r, cfg.sound ? "" : ", without sound");
			}
		} catch (Exception | LinkageError e) {
			Blockflight.LOGGER.warn("FPV recorder: could not start", e);
			for (SoundTrack.Sink s : sinks) {
				try {
					s.close();
				} catch (IOException ignored) {
					// its file goes with the video
				}
			}
			for (Recording r : started) r.abandon(retiring);
			failStart(e.getMessage() == null ? e.toString() : e.getMessage());
			return;
		}
		recordings = started;
		sound = sinks.isEmpty() ? null : new FilmSound(started, sinks);
		turns = new ViewTurns(started.size(), fps, mostFrames(mc));
		clock = new FilmClock(fps, System.nanoTime());
		stopFrames = 0;
		state = State.RECORDING;
		if (!FpvSession.lookingThroughGoggles()) {
			// In the goggles the OSD shows REC instead (an action-bar line would end up in OSD recordings).
			Recording r = started.get(0);
			String info = r.formatLabel + " " + r.encoder.width + "x" + r.encoder.height + " " + fps + "fps" + (started.size() > 1 ? "  " + started.size() + " views" : "");
			//? if >=26.1 {
			mc.gui.hud.setOverlayMessage(Component.literal("● REC  " + info).withStyle(ChatFormatting.RED), false);
			//?} else {
			/*mc.gui.setOverlayMessage(Component.literal("● REC  " + info).withStyle(ChatFormatting.RED), false);
			*///?}
		}
	}

	/** The most frames a second that the screen can have with the player's video settings. */
	private static double mostFrames(Minecraft mc) {
		double most = mc.options.framerateLimit().get();
		if (mc.options.enableVsync().get()) {
			Monitor monitor = mc.getWindow().findBestMonitor();
			//? if >=26.1 {
			double refresh = monitor == null ? 0 : monitor.currentMode().getRefreshRate();
			//?} else {
			/*double refresh = monitor == null ? 0 : monitor.getCurrentMode().getRefreshRate();
			*///?}
			if (refresh > 0) most = Math.min(most, refresh);
		}
		return most;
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
				throw new IOException("ffmpeg not found. Install it, set its path in K > Recording, or pick the MOV format.");
			}
		} else {
			found = search.getNow(Optional.empty());
		}
		return found.orElse(null);
	}

	private void failStart(String reason) {
		block();
		Gfx.chat(Component.literal("Recording failed: " + reason).withStyle(ChatFormatting.RED));
	}

	/** No more recording until the switch or key is used again. */
	private void block() {
		blocked = true;
		want = false;
		Bindings.clearToggle(Action.RECORD);
	}

	/** Finishes the files that can't go on. The others do. */
	private void endFailed() {
		List<Recording> failed = new ArrayList<>();
		boolean[] fine = new boolean[recordings.size()];
		for (int i = 0; i < fine.length; i++) {
			Recording r = recordings.get(i);
			if (r.encoder.error() != null) r.ended = true;
			fine[i] = !r.ended;
			if (r.ended) failed.add(r);
		}
		if (failed.isEmpty()) {
			return;
		}
		endSlot = slot() + 1;
		if (failed.size() == recordings.size()) {
			block(); // all of them: it would only happen again
			return;
		}
		List<Recording> rest = new ArrayList<>(recordings);
		rest.removeAll(failed);
		finishInBackground(failed);
		recordings = rest;
		turns = turns.keep(fine);
	}

	private void beginStop() {
		endSlot = slot() + 1; // the frame that's running still counts, in every file
		state = State.STOPPING;
		stopFrames = 0;
	}

	private void finishInBackground(List<Recording> done) {
		boolean less = reduced();
		long end = endSlot;
		FilmSound heard = endSound(done, done.size() == recordings.size());
		AtomicInteger left = new AtomicInteger(done.size());
		for (Recording r : done) {
			r.release(retiring);
			finishing.add(r.encoder);
			Thread t = new Thread(() -> {
				try {
					// A MOV file has to have all of its sound before it's closed.
					if (heard != null) r.soundError = heard.await(r, 30_000);
					r.encoder.close(end, 120_000);
					if (heard != null) r.joinSound();
				} finally {
					finishing.remove(r.encoder);
					if (left.decrementAndGet() == 0) Minecraft.getInstance().execute(() -> report(done, less));
				}
			}, "FPV recorder finish");
			t.setDaemon(true);
			t.start();
		}
	}

	/** These videos are as long as they'll be, and so is their sound. all: the whole recording ends. Returns what's still finishing it. */
	private @Nullable FilmSound endSound(List<Recording> done, boolean all) {
		FilmSound s = sound;
		if (s == null) return null;
		for (Recording r : done) s.end(r, endSlot / (double) fps);
		if (all) {
			s.close();
			sound = null;
		}
		return s;
	}

	/** Tells the pilot which files there are, with links to them. */
	private void report(List<Recording> done, boolean less) {
		List<Recording> saved = new ArrayList<>();
		int lost = 0;
		for (Recording r : done) {
			String which = r.view == null ? "" : " (" + name(r.view) + ")";
			Throwable err = r.encoder.error();
			if (err != null) {
				String hint = r.encoder instanceof FfmpegEncoder ? " (see fpv_recordings/ffmpeg" + Recording.suffix(r.view) + ".log)" : "";
				Gfx.chat(Component.literal("Recording failed" + which + ": " + err.getMessage() + hint).withStyle(ChatFormatting.RED));
				continue;
			}
			if (r.undrawable) {
				Gfx.chat(Component.literal("Recording ended early" + which + ": this view couldn't be drawn (see logs/latest.log)").withStyle(ChatFormatting.RED));
			}
			if (r.soundError != null) {
				Path file = r.soundFile();
				Gfx.chat(Component.literal("The sound couldn't be put into the video" + which + ": " + r.soundError.getMessage()
					+ (file == null ? "" : ". It's beside it, as " + file.getFileName())).withStyle(ChatFormatting.YELLOW));
			}
			saved.add(r);
			lost += r.dropped();
		}
		if (saved.isEmpty()) {
			return;
		}
		VideoEncoder<?> first = saved.get(0).encoder;
		lastFiles = saved.stream().map(r -> r.encoder.file).toList();
		lastSaved = first.file;
		long secs = first.lengthSlots() / first.fps;
		MutableComponent msg = Component.literal(saved.size() == 1 ? "Saved recording " : "Saved " + saved.size() + " recordings: ");
		for (int i = 0; i < saved.size(); i++) {
			if (i > 0) msg.append(", ");
			Recording r = saved.get(i);
			msg.append(link(r.encoder.file, saved.size() == 1 ? r.encoder.file.getFileName().toString() : name(r.view)));
		}
		msg.append(String.format(" (%d:%02d, %dx%d %dfps)", secs / 60, secs % 60, first.width, first.height, first.fps));
		if (less) {
			msg.append(Component.literal("  The game was too slow for all views at " + first.fps + " pictures a second: the ones not on your screen have up to "
				+ ViewTurns.LESS_FPS + ".").withStyle(ChatFormatting.YELLOW));
		}
		if (lost > 0) {
			msg.append(Component.literal("  " + lost + " frames dropped - try a lower resolution or frame rate").withStyle(ChatFormatting.YELLOW));
		}
		Gfx.chat(msg);
	}

	/** A view's name in a sentence. */
	private static String name(ClientConfig.@Nullable CameraView view) {
		return view == null ? "screen" : switch (view) {
			case FPV -> "FPV";
			case CHASE -> "chase";
			case LINE_OF_SIGHT -> "line of sight";
		};
	}

	private static Component link(Path file, String text) {
		return Component.literal(text)
			.withStyle(ChatFormatting.UNDERLINE)
			//? if >=1.21.11 {
			.withStyle(s -> s.withClickEvent(new ClickEvent.OpenFile(file.toAbsolutePath().toString())));
			//?} else {
			/*.withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file.toAbsolutePath().toString())));
			*///?}
	}

	/** Game is closing: finish the files now (frames still on the GPU are lost). */
	public void shutdown() {
		List<Recording> closingRecordings = List.of();
		for (FrameGrabber g : retiring) g.closeNow();
		retiring.clear();
		if (state != State.IDLE) {
			if (state == State.RECORDING) beginStop();
			List<Recording> last = recordings;
			FilmSound heard = endSound(last, true);
			recordings = List.of();
			turns = null;
			clock = null;
			state = State.IDLE;
			for (Recording r : last) {
				r.releaseNow();
				if (heard != null) r.soundError = heard.await(r, 5_000);
				finishing.add(r.encoder);
			}
			closingRecordings = heard == null ? List.of() : last;
		}
		// All at the same time, so that it doesn't take longer for several.
		long end = endSlot;
		List<Thread> closing = new ArrayList<>();
		for (VideoEncoder<?> enc : finishing) {
			Thread t = new Thread(() -> enc.close(end, 15_000), "FPV recorder finish");
			t.setDaemon(true);
			t.start();
			closing.add(t);
		}
		try {
			for (Thread t : closing) t.join(15_000);
			for (Recording r : closingRecordings) r.joinSound();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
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

	/** A name that none of the files has yet, so that the ones of a recording always go together. */
	private static String uniqueName(Path dir, String base, List<ClientConfig.CameraView> views, String ext) {
		String name = base;
		for (int i = 2; taken(dir, name, views, ext); i++) {
			name = base + "_" + i;
		}
		return name;
	}

	private static boolean taken(Path dir, String name, List<ClientConfig.CameraView> views, String ext) {
		for (ClientConfig.CameraView view : views) {
			if (Files.exists(dir.resolve(name + Recording.suffix(view) + "." + ext))) return true;
		}
		return false;
	}
}
