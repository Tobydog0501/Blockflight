package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.Rates;
//? if <26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.blockflight.video.FfmpegLocator;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Factories for the physics and camera/OSD settings screens. */
public final class SettingsScreens {
	private SettingsScreens() {
	}

	public static Screen physics(Screen parent) {
		return new SettingsScreen(Component.literal("Physics - " + ProfileStore.active().name), parent, SettingsScreens::physicsSettings,
			ProfileStore::saveActive, 150) {
			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				DroneProfile p = ProfileStore.active();
				int line = y + 4;
				//? if >=26.1 {
				g.text(font, "Live numbers", x, line, 0xFFFFD060, true);
				//?} else {
				/*g.drawString(font, "Live numbers", x, line, 0xFFFFD060, true);
				*///?}
				line += 14;
				line = stat(g, x, line, "Thrust/weight", String.format("%.1f : 1", p.thrustToWeight()));
				line = stat(g, x, line, "Hover throttle", String.format("%.0f%%", 100 * DronePhysics.hoverMotorFraction(p)));
				double k = p.airFriction * DronePhysics.DRAG_SCALE;
				double fall = Math.sqrt(p.massKg() * p.gravity / Math.max(1e-6, k * p.topDrag));
				line = stat(g, x, line, "Free-fall speed", String.format("%.0f km/h", fall * 3.6));
				double thrust = p.maxThrustNewtons() * (1 - p.propEfficiencyFalloff * 0.6);
				double top = Math.sqrt(thrust / Math.max(1e-6, k * (p.topDrag + 1) / 2));
				line = stat(g, x, line, "Approx. top speed", String.format("%.0f km/h", top * 3.6));
				line = stat(g, x, line, "Max roll rate", String.format("%.0f deg/s", Rates.maxRate(p.rateType, p.rollRates)));
				line += 8;
				//? if >=26.1 {
				g.textWithWordWrap(font, Component.literal(
				//?} else {
				/*g.drawWordWrap(font, Component.literal(
				*///?}
					"Air friction slows the quad overall. Air grip resists sliding sideways, so the quad carves. "
						+ "Top drag is air pushing through the props (affects falling and dives). "
						+ "Prop efficiency falloff is how much thrust you lose at high speed."), x, line, w, 0xFF909090);
			}

			//? if >=26.1 {
			private int stat(GuiGraphicsExtractor g, int x, int y, String k, String v) {
				g.text(font, k, x, y, 0xFFB0B0B0, true);
				g.text(font, v, x + 150 - font.width(v), y, 0xFFFFFFFF, true);
			//?} else {
			/*private int stat(GuiGraphics g, int x, int y, String k, String v) {
				g.drawString(font, k, x, y, 0xFFB0B0B0, true);
				g.drawString(font, v, x + 150 - font.width(v), y, 0xFFFFFFFF, true);
			*///?}
				return y + 12;
			}
		};
	}

	private static List<Setting> physicsSettings() {
		DroneProfile p = ProfileStore.active();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Drone"));
		s.add(new Setting.Number("Weight", () -> p.massGrams, v -> p.massGrams = v, 20, 2000, 1, "%.0f g", "All-up weight including battery."));
		s.add(new Setting.Number("Thrust per motor", () -> p.motorThrustGrams, v -> p.motorThrustGrams = v, 10, 3000, 5, "%.0f g"));
		s.add(new Setting.Number("Motor response", () -> p.motorResponseMs, v -> p.motorResponseMs = v, 5, 200, 1, "%.0f ms"));
		s.add(new Setting.Number("Rotation response", () -> p.angularResponseMs, v -> p.angularResponseMs = v, 5, 150, 1, "%.0f ms",
			"How fast the quad reaches the rotation rate you command (lower = snappier)."));
		s.add(new Setting.Number("Prop pitch speed", () -> p.propPitchSpeed, v -> p.propPitchSpeed = v, 5, 100, 1, "%.0f m/s"));
		s.add(new Setting.Number("Prop efficiency falloff", () -> p.propEfficiencyFalloff, v -> p.propEfficiencyFalloff = v, 0, 0.95, 0.01, "%.2f"));
		s.add(new Setting.Number("Air friction", () -> p.airFriction, v -> p.airFriction = v, 0.02, 3, 0.01, "%.2f"));
		s.add(new Setting.Number("Air grip", () -> p.airGrip, v -> p.airGrip = v, 0.5, 4, 0.05, "%.2f"));
		s.add(new Setting.Number("Top drag", () -> p.topDrag, v -> p.topDrag = v, 0.5, 5, 0.05, "%.2f"));
		s.add(new Setting.Header("Collisions"));
		s.add(new Setting.Number("Hitbox size", () -> p.hitboxSize, v -> p.hitboxSize = v, 0.05, 0.6, 0.01, "%.2f m"));
		s.add(new Setting.Number("Bounciness", () -> p.bounciness, v -> p.bounciness = v, 0, 0.9, 0.01, "%.2f"));
		s.add(new Setting.Number("Crash threshold", () -> p.crashThreshold, v -> p.crashThreshold = v, 2, 60, 0.5, "%.1f m/s",
			"Impacts faster than this disarm the quad."));
		s.add(new Setting.Toggle("Invincible", () -> p.invincible, v -> p.invincible = v, "Never crash/disarm on impact."));
		s.add(new Setting.Toggle("Waterproof", () -> p.waterproof, v -> p.waterproof = v));
		s.add(new Setting.Header("World"));
		s.add(new Setting.Number("Gravity", () -> p.gravity, v -> p.gravity = v, 0, 30, 0.01, "%.2f m/s²"));
		s.add(new Setting.Number("Prop wash", () -> p.propWash, v -> p.propWash = v, 0, 1, 0.01, "%.2f",
			"Wobble when descending through your own prop wash."));
		s.add(new Setting.Header("Angle mode (self-level)"));
		s.add(new Setting.Number("Max angle", () -> p.maxAngle, v -> p.maxAngle = v, 10, 85, 1, "%.0f°"));
		s.add(new Setting.Number("Self-level strength", () -> p.selfLevelStrength, v -> p.selfLevelStrength = v, 1, 15, 0.1, "%.1f"));
		return s;
	}

	public static Screen camera(Screen parent) {
		return new SettingsScreen(Component.literal("Camera"), parent, SettingsScreens::cameraSettings, () -> {
			ProfileStore.saveActive();
			ClientConfig.save();
		}, 0);
	}

	private static List<Setting> cameraSettings() {
		DroneProfile p = ProfileStore.active();
		ClientConfig c = ClientConfig.get();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Camera (" + p.name + ")"));
		s.add(new Setting.Number("Camera angle", () -> p.cameraAngle, v -> p.cameraAngle = v, -10, 80, 1, "%.0f°", "Camera uptilt. More angle = faster forward flight."));
		s.add(new Setting.Number("Field of view", () -> p.fov, v -> p.fov = v, 60, 170, 1, "%.0f°", "Horizontal FOV of the FPV camera."));
		s.add(new Setting.Number("Camera vibration", () -> p.cameraShake, v -> p.cameraShake = v, 0, 1, 0.01, "%.2f"));
		s.add(new Setting.Header("View"));
		s.add(new Setting.Choice<>("Camera view", List.of(ClientConfig.CameraView.values()), () -> c.cameraView, v -> c.cameraView = v,
			v -> switch (v) {
				case FPV -> "FPV";
				case CHASE -> "Chase";
				case LINE_OF_SIGHT -> "Line of sight";
			}, false));
		s.add(new Setting.Choice<>("Vision", List.of(ClientConfig.Vision.values()), () -> c.vision, v -> c.vision = v,
			v -> v.displayName, false));
		s.add(new Setting.Header("Drone type"));
		s.add(new Setting.Choice<>("Fly as", List.of(ClientConfig.DroneType.values()), () -> c.droneType, v -> c.droneType = v,
			v -> v.displayName, false));
		s.add(new Setting.Toggle("Freecam: ghost through blocks", () -> c.freecamGhost, v -> c.freecamGhost = v,
			"Freecam passes through terrain instead of colliding (and never crashes)."));
		s.add(new Setting.Header("Video link"));
		s.add(new Setting.Number("Signal loss", () -> c.signalLoss * 100, v -> c.signalLoss = v / 100, 0, 100, 5, "%.0f%%",
			"How much distance and terrain weaken the video link. 0% = perfect signal everywhere (no static, LQ 100)."));
		s.add(new Setting.Toggle("Terrain blocks signal", () -> c.signalObstruction, v -> c.signalObstruction = v));
		s.add(new Setting.Choice<>("At range limit", List.of(ClientConfig.RangeEdge.values()), () -> c.rangeEdge, v -> c.rangeEdge = v,
			v -> v.displayName, false));
		s.add(new Setting.Header("Pilot"));
		s.add(new Setting.Toggle("Exit goggles when hurt", () -> c.exitWhenHurt, v -> c.exitWhenHurt = v));
		return s;
	}

	public static Screen recording(Screen parent) {
		return new SettingsScreen(Component.literal("Recording (DVR)"), parent, SettingsScreens::recordingSettings, ClientConfig::save, 170) {
			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				ClientConfig.Recording r = ClientConfig.get().recording;
				FfmpegLocator.locate(r.ffmpegPath);
				var found = FfmpegLocator.result();
				int line = y + 4;
				//? if >=26.1 {
				g.text(font, "ffmpeg", x, line, 0xFFFFD060, true);
				//?} else {
				/*g.drawString(font, "ffmpeg", x, line, 0xFFFFD060, true);
				*///?}
				line += 14;
				String status;
				int color;
				if (found == null) {
					status = "Searching...";
					color = 0xFFB0B0B0;
				} else if (found.isPresent()) {
					status = "Found " + found.get().version() + " - " + (r.ffmpegArgs.isBlank()
						? found.get().encoderName(r.hardwareEncoder) : "custom args");
					color = 0xFF70FF70;
				} else {
					status = "Not found";
					color = r.format == ClientConfig.Recording.Format.MP4_FFMPEG ? 0xFFFF7070 : 0xFFFFD060;
				}
				//? if >=26.1 {
				g.text(font, status, x, line, color, true);
				//?} else {
				/*g.drawString(font, status, x, line, color, true);
				*///?}
				line += 12;
				String result = switch (r.format) {
					case MOV_BUILTIN -> "Records built-in MOV.";
					case MP4_FFMPEG -> found != null && found.isEmpty() ? "MP4 needs ffmpeg!" : "Records MP4 (H.264).";
					case AUTO -> found != null && found.isPresent() ? "Records MP4 (H.264)." : "Records built-in MOV.";
				};
				//? if >=26.1 {
				g.text(font, result, x, line, 0xFFFFFFFF, true);
				//?} else {
				/*g.drawString(font, result, x, line, 0xFFFFFFFF, true);
				*///?}
				line += 18;
				//? if >=26.1 {
				g.textWithWordWrap(font, Component.literal(
				//?} else {
				/*g.drawWordWrap(font, Component.literal(
				*///?}
					"Bind \"Record video\" to a radio switch in Switch Bindings, or press J. "
						+ "Videos go to the fpv_recordings folder. "
						+ "Built-in MOV needs nothing installed but files are big. "
						+ "MP4 uses the graphics card's encoder (NVENC/AMF/QuickSync) when ffmpeg supports it. "
						+ "Set \"ffmpegPath\" / \"ffmpegArgs\" in config/blockflight/client.json for a custom ffmpeg."), x, line, w, 0xFF909090);
			}
		};
	}

	private static List<Setting> recordingSettings() {
		ClientConfig.Recording r = ClientConfig.get().recording;
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Video"));
		s.add(new Setting.Choice<>("Format", List.of(ClientConfig.Recording.Format.values()), () -> r.format, v -> r.format = v,
			v -> v.displayName, false));
		s.add(new Setting.Choice<>("Resolution", List.of(ClientConfig.Recording.Resolution.values()), () -> r.resolution,
			v -> r.resolution = v, v -> v.displayName, false));
		s.add(new Setting.Choice<>("Frame rate", List.of(30, 60), () -> r.fps, v -> r.fps = v, v -> v + " fps", false));
		s.add(new Setting.Toggle("Record OSD", () -> r.recordOsd, v -> r.recordOsd = v,
			"On: the video shows the OSD, like analog DVR. Off: clean camera footage, like HD goggles."));
		s.add(new Setting.Toggle("GPU encoder", () -> r.hardwareEncoder, v -> r.hardwareEncoder = v,
			"MP4: use the graphics card's video encoder (NVENC/AMF/QuickSync) when ffmpeg supports it. Much less CPU load "
				+ "than x264, so the game keeps its frame rate."));
		s.add(new Setting.Number("MOV quality", () -> r.jpegQuality * 100, v -> r.jpegQuality = v / 100, 50, 100, 1, "%.0f%%",
			"JPEG quality of the built-in MOV encoder. Higher = sharper and bigger files."));
		s.add(new Setting.Header("Start"));
		s.add(new Setting.Toggle("Auto-record when armed", () -> r.autoRecordWhenArmed, v -> r.autoRecordWhenArmed = v,
			"Records while the quad is armed, and 2 seconds after disarming."));
		s.add(new Setting.Button("Open recordings folder", () -> {
			java.nio.file.Path dir = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("fpv_recordings");
			try {
				java.nio.file.Files.createDirectories(dir);
			} catch (java.io.IOException ignored) {
				// opening will show the error
			}
			//? if >=26.1 {
			com.mojang.blaze3d.Blaze3D.openPath(dir);
			//?} else {
			/*net.minecraft.util.Util.getPlatform().openPath(dir);
			*///?}
		}));
		return s;
	}
}
