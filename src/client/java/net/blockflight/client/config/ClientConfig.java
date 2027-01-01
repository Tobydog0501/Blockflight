package net.blockflight.client.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.blockflight.config.Json;
import net.blockflight.rc.SwitchMode;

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
		/** Real light where the camera points (invisible light blocks). Needs the mod on the server and a drone entity. */
		DRONE_LIGHT("Flashlight (server)");

		public final String displayName;

		Vision(String displayName) {
			this.displayName = displayName;
		}
	}

	/** Where your ears are while looking through the goggles. */
	public enum Hearing {
		/** At the camera: the drone (or the chase camera behind it). */
		DRONE("Drone"),
		/** At your body: your own drone fades out as it flies away, like flying line of sight. */
		PILOT("Pilot (your body)");

		public final String displayName;

		Hearing(String displayName) {
			this.displayName = displayName;
		}
	}

	/** The camera that follows the drone. */
	public static final class ChaseCamera {
		/** How far behind the drone (blocks). */
		public double distance = 1.8;
		/** How far above it (blocks). */
		public double height = 0.6;
		/** How softly it turns with the drone: the time (s) it takes to make up 63 % of a turn. */
		public double turnSeconds = 0.1;

		void sanitize() {
			distance = clamp(distance, 0.8, 10, 1.8);
			height = clamp(height, 0, 5, 0.6);
			turnSeconds = clamp(turnSeconds, 0, 1.5, 0.1);
		}
	}

	private static ClientConfig instance = new ClientConfig();

	public int version = 3;
	/** GLFW/SDL GUID of the selected controller ("" = auto-detect). */
	public String controllerGuid = "";
	public String activeProfile = "5\" Freestyle";
	public DroneType droneType = DroneType.ENTITY;
	/** Freecam passes through blocks instead of colliding. */
	public boolean freecamGhost = false;
	public CameraView cameraView = CameraView.FPV;
	/** Where the chase camera flies, on the screen and in recordings. */
	public ChaseCamera chase = new ChaseCamera();
	/** Full bright, a flashlight on the drone, or neither. */
	public Vision vision = Vision.NORMAL;
	/** Hear the world from the drone or from your body while flying. */
	public Hearing hearing = Hearing.DRONE;
	/** What happens when the drone reaches the edge of the usable range. */
	public enum RangeEdge {
		FAILSAFE("Failsafe"), WALL("Stop at edge");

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
	/** The edge of the picture turns red when it does. */
	public boolean hitWarning = true;
	/** Keyboard and mouse in angle mode: how far the drone turns and tilts, 1 = by as many degrees as the mouse would turn the player's view. */
	public double mouseSensitivity = 1.0;
	/** Pushing the mouse forward tilts the drone back. */
	public boolean mouseInverted = false;

	/** What the quad does when the link fails (range edge with Failsafe, radio unplugged). A jammer always disarms. */
	public enum FailsafeProcedure {
		DROP("Drop (disarm)"), GPS_RESCUE("GPS Rescue (fly home)");

		public final String displayName;

		FailsafeProcedure(String displayName) {
			this.displayName = displayName;
		}
	}

	public FailsafeProcedure failsafe = FailsafeProcedure.GPS_RESCUE;
	/** GPS Rescue flies home at least this high above the launch point (m), and higher over terrain. */
	public double rescueAltitude = 30;
	/** GPS Rescue ground speed (m/s). */
	public double rescueSpeed = 12;
	/** GPS Rescue descent speed (m/s). */
	public double rescueDescentSpeed = 2;
	/**
	 * Video channel 0..7 (R1..R8): what your drone transmits on and what your goggles receive when watching others.
	 * -1 = not chosen yet (a random one is picked on first launch, so players rarely share one).
	 */
	public int videoChannel = -1;
	/** A drone whose channel somebody else near it is on goes to a free one. */
	public boolean freeChannel = true;
	public WindSettings wind = new WindSettings();

	/** Wind and weather (see net.blockflight.physics.Wind). */
	public static final class WindSettings {
		public boolean enabled = true;
		/** 0..2, 1 = default (about 2.5 m/s at 10 m on an average day). */
		public double strength = 1.0;
		/** 0..1 */
		public double gusts = 0.5;
		/** Rain and thunder make it windier. */
		public boolean weather = true;

		void sanitize() {
			strength = Double.isFinite(strength) ? Math.max(0, Math.min(2, strength)) : 1.0;
			gusts = Double.isFinite(gusts) ? Math.max(0, Math.min(1, gusts)) : 0.5;
		}
	}
	public Recording recording = new Recording();
	/** At each start, ask GitHub for the newest version of the mod and tell the player if it's newer. Off: nobody is asked. */
	public boolean updateNotice = true;
	/** "Don't tell me again until the next version": nothing is said about this version of the mod, or an older one. */
	public String skippedUpdate = "";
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
		/** The views to film, each into a file of its own, whatever the screen shows. None: what's on the screen, in one file. */
		public List<CameraView> views = new ArrayList<>();
		/** The line-of-sight video zooms in on the drone. */
		public boolean zoomLineOfSight = true;
		/** Include the OSD (and the rest of the HUD) in the video, like analog DVR. Off = clean HD-style footage. */
		public boolean recordOsd = false;
		/** The videos have sound: each view hears from its own camera. */
		public boolean sound = true;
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
			List<CameraView> chosen = new ArrayList<>();
			for (CameraView v : CameraView.values()) {
				if (views != null && views.contains(v)) chosen.add(v); // (each once; unknown names come back as null)
			}
			views = chosen;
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
			if (c.chase == null) c.chase = new ChaseCamera();
			c.chase.sanitize();
			if (c.vision == null) c.vision = Vision.NORMAL;
			if (c.hearing == null) c.hearing = Hearing.DRONE;
			if (c.droneType == null) c.droneType = DroneType.ENTITY;
			if (c.rangeEdge == null) c.rangeEdge = RangeEdge.FAILSAFE;
			c.signalLoss = Double.isFinite(c.signalLoss) ? Math.max(0, Math.min(1, c.signalLoss)) : 1.0;
			c.mouseSensitivity = clamp(c.mouseSensitivity, 0.1, 4, 1);
			if (c.controllerGuid == null) c.controllerGuid = "";
			if (c.activeProfile == null) c.activeProfile = "5\" Freestyle";
			if (c.recording == null) c.recording = new Recording();
			c.recording.sanitize();
			if (c.failsafe == null) c.failsafe = FailsafeProcedure.GPS_RESCUE;
			c.rescueAltitude = clamp(c.rescueAltitude, 5, 120, 30);
			c.rescueSpeed = clamp(c.rescueSpeed, 3, 30, 12);
			c.rescueDescentSpeed = clamp(c.rescueDescentSpeed, 0.5, 6, 2);
			if (c.wind == null) c.wind = new WindSettings();
			c.wind.sanitize();
			if (c.skippedUpdate == null) c.skippedUpdate = "";
			// Unknown mode names come back as null.
			if (c.radioModes == null) c.radioModes = new HashMap<>();
			if (c.keyModes == null) c.keyModes = new HashMap<>();
			c.radioModes.values().removeIf(m -> m == null);
			c.keyModes.values().removeIf(m -> m == null);
			instance = c;
		}
		OsdStore.load();
		if (instance.videoChannel < 0 || instance.videoChannel > 7) {
			instance.videoChannel = new java.util.Random().nextInt(8);
		}
		instance.version = 3;
		save();
	}

	public static void save() {
		Json.write(path(), instance);
	}

	private static double clamp(double v, double min, double max, double fallback) {
		return Double.isFinite(v) ? Math.max(min, Math.min(max, v)) : fallback;
	}
}
