package net.blockflight.client.config;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.blockflight.rc.SwitchMode;
import org.jspecify.annotations.Nullable;

/** Client preferences, in config/blockflight/client.json. OSD look/layout lives in {@link OsdStore}. */
public final class ClientConfig {
	public enum CameraView { FPV, CHASE, LINE_OF_SIGHT }

	/** What you fly: a real (server) drone entity, or a client-only camera rig. */
	public enum DroneType {
		ENTITY("Drone entity"), FREECAM("Freecam");

		public final String displayName;

		DroneType(String displayName) {
			this.displayName = displayName;
		}
	}

	/** How the drone sees in the dark. */
	public enum Vision {
		/** Like the player sees. */
		NORMAL("Normal"),
		/** Gamma 100: everything fully lit. Client-only, so it works on any server and in Freecam. */
		FULL_BRIGHT("Full bright (gamma 100)"),
		/** A real light that moves with the drone (invisible light blocks). Needs the mod on the server and a drone entity. */
		DRONE_LIGHT("Drone light (server)");

		public final String displayName;

		Vision(String displayName) {
			this.displayName = displayName;
		}
	}

	private static ClientConfig instance = new ClientConfig();

	public int version = 2;
	/** GLFW/SDL GUID of the selected controller ("" = auto-detect). */
	public String controllerGuid = "";
	public String activeProfile = "5\" Freestyle";
	public DroneType droneType = DroneType.ENTITY;
	/** Freecam passes through blocks instead of colliding. */
	public boolean freecamGhost = false;
	public CameraView cameraView = CameraView.FPV;
	/** Full bright, a light on the drone, or neither. */
	public Vision vision = Vision.NORMAL;
	/** What happens when the drone reaches the edge of the usable range. */
	public enum RangeEdge {
		FAILSAFE("Failsafe (disarm)"), WALL("Stop at edge");

		public final String displayName;

		RangeEdge(String displayName) {
			this.displayName = displayName;
		}
	}

	/** Blocks between pilot and drone weaken the video signal. */
	public boolean signalObstruction = true;
	/** How strongly distance and terrain weaken the video link, 0..1 (0 = perfect signal). */
	public double signalLoss = 1.0;
	public RangeEdge rangeEdge = RangeEdge.FAILSAFE;
	/** Leave FPV automatically when the pilot's body takes damage. */
	public boolean exitWhenHurt = false;
	public Recording recording = new Recording();
	/** Hold/Toggle for radio bindings, by action name. Only actions changed from their default are listed. */
	public Map<String, SwitchMode> radioModes = new HashMap<>();
	/** Hold/Toggle for keyboard keys, by action name. Only actions changed from their default are listed. */
	public Map<String, SwitchMode> keyModes = new HashMap<>();

	/** DVR settings. */
	public static final class Recording {
		public enum Format {
			AUTO("Auto (MP4 if ffmpeg found)"), MP4_FFMPEG("MP4 (ffmpeg)"), MOV_BUILTIN("MOV (built-in)");

			public final String displayName;

			Format(String displayName) {
				this.displayName = displayName;
			}
		}

		public enum Resolution {
			WINDOW("Window size", 0), P1080("1080p", 1080), P720("720p", 720);

			public final String displayName;
			/** Output height in pixels; 0 = same as the window. */
			public final int height;

			Resolution(String displayName, int height) {
				this.displayName = displayName;
				this.height = height;
			}
		}

		public Format format = Format.AUTO;
		public Resolution resolution = Resolution.P1080;
		public int fps = 60;
		/** Include the OSD (and the rest of the HUD) in the video, like analog DVR. Off = clean HD-style footage. */
		public boolean recordOsd = false;
		/** Record automatically while the quad is armed (stops 2 s after disarming). */
		public boolean autoRecordWhenArmed = false;
		/** Built-in MOV only: JPEG quality 0.1..1. */
		public double jpegQuality = 0.85;
		/** Full path to ffmpeg (or its folder); "" = search PATH and the usual install folders. */
		public String ffmpegPath = "";
		/** Output options passed to ffmpeg after the input; "" = automatic (hardware encoder if found, else libx264). */
		public String ffmpegArgs = "";
		/** Automatic ffmpeg args: use the graphics card's H.264 encoder (NVENC/AMF/QuickSync/VideoToolbox) if it works. */
		public boolean hardwareEncoder = true;

		void sanitize() {
			if (format == null) format = Format.AUTO;
			if (resolution == null) resolution = Resolution.P1080;
			fps = fps <= 30 ? 30 : 60;
			jpegQuality = Double.isFinite(jpegQuality) ? Math.max(0.1, Math.min(1.0, jpegQuality)) : 0.85;
			if (ffmpegPath == null) ffmpegPath = "";
			// Up to 0.2.0 the libx264 default was written out; treat it as automatic so the hardware encoder can be used.
			if (ffmpegArgs == null || ffmpegArgs.trim().equals(net.blockflight.video.FfmpegEncoder.DEFAULT_ARGS)) ffmpegArgs = "";
			ffmpegArgs = ffmpegArgs.trim();
		}
	}

	public static ClientConfig get() {
		return instance;
	}

	private static Path path() {
		return Json.dir().resolve("client.json");
	}

	public static void load() {
		Path path = path();
		ClientConfig c = Json.read(path, ClientConfig.class);
		if (c != null) {
			if (c.cameraView == null) c.cameraView = CameraView.FPV;
			if (c.vision == null) c.vision = Vision.NORMAL;
			if (c.droneType == null) c.droneType = DroneType.ENTITY;
			if (c.rangeEdge == null) c.rangeEdge = RangeEdge.FAILSAFE;
			c.signalLoss = Double.isFinite(c.signalLoss) ? Math.max(0, Math.min(1, c.signalLoss)) : 1.0;
			if (c.controllerGuid == null) c.controllerGuid = "";
			if (c.activeProfile == null) c.activeProfile = "5\" Freestyle";
			if (c.recording == null) c.recording = new Recording();
			c.recording.sanitize();
			// Unknown mode names come back as null.
			if (c.radioModes == null) c.radioModes = new HashMap<>();
			if (c.keyModes == null) c.keyModes = new HashMap<>();
			c.radioModes.values().removeIf(m -> m == null);
			c.keyModes.values().removeIf(m -> m == null);
			instance = c;
		}
		OsdStore.load(Json.readTree(path));
		instance.version = 2;
		save();
	}

	public static void save() {
		Json.write(path(), instance);
	}

	/** Reads a boolean from an old client.json, for migrating settings that moved elsewhere. */
	static boolean legacy(@Nullable JsonObject raw, String key, boolean fallback) {
		if (raw == null || !raw.has(key)) return fallback;
		try {
			return raw.get(key).getAsBoolean();
		} catch (RuntimeException e) {
			return fallback;
		}
	}
}
