package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.session.Conditions;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.LinkedMast;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads;
import net.blockflight.physics.Battery;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import org.joml.Vector3d;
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
				Gfx.text(g, font, "Live numbers", x, line, 0xFFFFD060, true);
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
				Gfx.wrap(g, font, Component.literal(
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
		// Drone entities fly their frame's hardware (3", 5", 7", 10", set in Server Rules): these only change Freecam.
		s.add(new Setting.Header("Drone (Freecam only)"));
		s.add(new Setting.Number("Weight", () -> p.massGrams, v -> p.massGrams = v, 20, 3000, 1, "%.0f g",
			"All-up weight including battery. Drone entities fly their frame's hardware, which the server sets (Server Rules)."));
		s.add(new Setting.Number("Thrust per motor", () -> p.motorThrustGrams, v -> p.motorThrustGrams = v, 10, 5000, 5, "%.0f g"));
		s.add(new Setting.Number("Motor response", () -> p.motorResponseMs, v -> p.motorResponseMs = v, 5, 200, 1, "%.0f ms"));
		s.add(new Setting.Number("Rotation response", () -> p.angularResponseMs, v -> p.angularResponseMs = v, 5, 150, 1, "%.0f ms",
			"How fast the quad reaches the rotation rate you command (lower = snappier)."));
		s.add(new Setting.Number("Prop pitch speed", () -> p.propPitchSpeed, v -> p.propPitchSpeed = v, 5, 100, 1, "%.0f m/s"));
		s.add(new Setting.Number("Prop efficiency falloff", () -> p.propEfficiencyFalloff, v -> p.propEfficiencyFalloff = v, 0, 0.95, 0.01, "%.2f"));
		s.add(new Setting.Number("Air friction", () -> p.airFriction, v -> p.airFriction = v, 0.02, 3, 0.01, "%.2f"));
		s.add(new Setting.Number("Air grip", () -> p.airGrip, v -> p.airGrip = v, 0.5, 4, 0.05, "%.2f"));
		s.add(new Setting.Number("Top drag", () -> p.topDrag, v -> p.topDrag = v, 0.5, 5, 0.05, "%.2f"));
		s.add(new Setting.Header("Collisions (Freecam only)"));
		s.add(new Setting.Number("Collision size", () -> p.hitboxSize, v -> p.hitboxSize = v, 0.05, 0.6, 0.01, "%.2f m"));
		s.add(new Setting.Number("Bounciness", () -> p.bounciness, v -> p.bounciness = v, 0, 0.9, 0.01, "%.2f"));
		s.add(new Setting.Number("Crash threshold", () -> p.crashThreshold, v -> p.crashThreshold = v, 2, 60, 0.5, "%.1f m/s",
			"Impacts faster than this disarm the quad."));
		s.add(new Setting.Toggle("Invincible", () -> p.invincible, v -> p.invincible = v, "Never crash/disarm on impact."));
		s.add(new Setting.Toggle("Waterproof", () -> p.waterproof, v -> p.waterproof = v));
		s.add(new Setting.Header("World (Freecam only)"));
		s.add(new Setting.Number("Gravity", () -> p.gravity, v -> p.gravity = v, 0, 30, 0.01, "%.2f m/s²"));
		s.add(new Setting.Number("Prop wash", () -> p.propWash, v -> p.propWash = v, 0, 1, 0.01, "%.2f",
			"Wobble when descending through your own prop wash."));
		s.add(new Setting.Header("Angle mode (self-level)"));
		s.add(new Setting.Number("Max angle", () -> p.maxAngle, v -> p.maxAngle = v, 10, 85, 1, "%.0f°"));
		s.add(new Setting.Number("Self-level strength", () -> p.selfLevelStrength, v -> p.selfLevelStrength = v, 1, 15, 0.1, "%.1f"));
		ClientConfig c = ClientConfig.get();
		s.add(new Setting.Header("Keyboard + mouse (angle mode)"));
		s.add(new Setting.Number("Mouse sensitivity", () -> c.mouseSensitivity * 100, v -> c.mouseSensitivity = v / 100, 10, 400, 5, "%.0f%%",
			"How far the mouse turns and tilts the drone. 100% = by as many degrees as it would turn your view in the game. "
				+ "For pilots without a radio, who have picked Keyboard + mouse in Calibration."));
		s.add(new Setting.Toggle("Invert mouse tilt", () -> c.mouseInverted, v -> c.mouseInverted = v,
			"Off: pushing the mouse forward tilts the drone forward, and it flies ahead. On: the other way round."));
		return s;
	}

	public static Screen camera(Screen parent) {
		// saveActive() writes client.json too (camera view, vision, video link settings).
		return new SettingsScreen(Component.literal("Camera"), parent, SettingsScreens::cameraSettings, ProfileStore::saveActive, 0);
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
		s.add(new Setting.Header("Chase camera"));
		s.add(new Setting.Number("Distance", () -> c.chase.distance, v -> c.chase.distance = v, 0.8, 10, 0.1, "%.1f blocks",
			"How far behind the drone, on your screen and in recordings."));
		s.add(new Setting.Number("Height", () -> c.chase.height, v -> c.chase.height = v, 0, 5, 0.1, "%.1f blocks", "How far above the drone."));
		s.add(new Setting.Number("Turn softness", () -> c.chase.turnSeconds, v -> c.chase.turnSeconds = v, 0, 1.5, 0.05, "%.2f s",
			"How long it takes to swing round behind the drone when it turns. More = calmer."));
		s.add(new Setting.Header("Eyes and ears"));
		s.add(new Setting.Choice<>("Vision", List.of(ClientConfig.Vision.values()), () -> c.vision, v -> c.vision = v,
			v -> v.displayName, false,
			"Full bright: only you see it, works anywhere. Flashlight: real light where the camera points, which everyone "
				+ "sees. It needs a drone entity on a server with Blockflight."));
		s.add(new Setting.Choice<>("Hear from", List.of(ClientConfig.Hearing.values()), () -> c.hearing, v -> c.hearing = v,
			v -> v.displayName, false,
			"Where your ears are while looking through the goggles. Drone: you hear what the drone hears. Pilot: you hear "
				+ "from your body, so your own drone fades out as it flies away, like flying line of sight."));
		s.add(new Setting.Header("Freecam"));
		s.add(new Setting.Toggle("Ghost through blocks", () -> c.freecamGhost, v -> c.freecamGhost = v,
			"Freecam passes through terrain instead of colliding (and never crashes)."));
		s.add(new Setting.Header("Pilot"));
		s.add(new Setting.Toggle("Hit warning", () -> c.hitWarning, v -> c.hitWarning = v,
			"The edge of the picture turns red for a moment when somebody or something hurts your body, more so the more it hurts."));
		s.add(new Setting.Toggle("Exit goggles when hurt", () -> c.exitWhenHurt, v -> c.exitWhenHurt = v));
		return s;
	}

	// ------------------------------------------------------------------ Battery & Props

	public static Screen battery(Screen parent) {
		return new SettingsScreen(Component.literal("Battery & Props - " + ProfileStore.active().name), parent,
			SettingsScreens::batterySettings, ProfileStore::saveActive, 160) {
			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				DroneProfile p = ProfileStore.active();
				int line = y + 4;
				Gfx.text(g, font, "Live numbers", x, line, 0xFFFFD060, true);
				line += 14;
				if (!p.batteryEnabled) {
					Gfx.text(g, font, "Battery off: endless flight.", x, line, 0xFFB0B0B0, true);
					line += 12;
				} else {
					double hover = Battery.hoverCurrent(p);
					line = stat(g, font, x, line, w, "Full pack", String.format("%.1f V", p.batteryCells * Battery.cellVoltage(1.0)));
					line = stat(g, font, x, line, w, "Hover current", String.format("%.1f A", hover));
					line = stat(g, font, x, line, w, "Hover time", String.format("%.1f min", Battery.minutesAt(p, hover)));
					line = stat(g, font, x, line, w, "Full throttle", String.format("%.0f A", Battery.current(p, 1)));
					FpvSession session = FpvSession.get();
					if (session.active()) {
						DroneState st = session.state();
						line += 4;
						Gfx.text(g, font, "This flight", x, line, 0xFFFFD060, true);
						line += 14;
						line = stat(g, font, x, line, w, "Charge", String.format("%.0f%%", st.batteryCharge * 100));
						line = stat(g, font, x, line, w, "Voltage", String.format("%.2f V", st.batteryVoltage));
						line = stat(g, font, x, line, w, "Drawn", String.format("%.0f mAh", st.batteryDrawnMah));
						double left = session.minutesLeft();
						line = stat(g, font, x, line, w, "Time left", Double.isNaN(left) ? "-" : String.format("%.1f min", left));
					}
				}
				line += 8;
				Gfx.wrap(g, font, Component.literal(
					"The pack sags under load and thrust fades as it drains; the motors cut when it's empty. "
						+ "Props break in hard hits (above the toughness) and a broken one pulls the quad to that side. "
						+ "In survival a drone keeps its charge and props between flights: right-click it with a LiPo Battery "
						+ "or Spare Props. Elsewhere R gives a fresh pack and new props."), x, line, w, 0xFF909090);
			}
		};
	}

	private static List<Setting> batterySettings() {
		DroneProfile p = ProfileStore.active();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Battery (Freecam only)"));
		s.add(new Setting.Toggle("Battery", () -> p.batteryEnabled, v -> p.batteryEnabled = v,
			"Off: the pack never drains or sags (the motors always have full power). Drone entities fly the LiPo in them, "
				+ "as the server sets it for their frame (Server Rules)."));
		s.add(new Setting.Number("Cells", () -> p.batteryCells, v -> p.batteryCells = (int) Math.round(v), 1, 8, 1, "%.0fS",
			"Cells in series. 1S whoops, 4S cinewhoops, 6S for 5 inch and up."));
		s.add(new Setting.Number("Capacity", () -> p.batteryCapacityMah, v -> p.batteryCapacityMah = v, 100, 6000, 50, "%.0f mAh"));
		s.add(new Setting.Number("Max current", () -> p.batteryMaxCurrentA, v -> p.batteryMaxCurrentA = v, 2, 300, 1, "%.0f A",
			"Current at full throttle. More current drains the pack faster."));
		s.add(new Setting.Number("Internal resistance", () -> p.batteryResistanceMilliohm, v -> p.batteryResistanceMilliohm = v, 0, 200, 1,
			"%.0f mΩ", "Whole pack. Higher = more voltage sag when you punch out."));
		s.add(new Setting.Button("Fit a pack to this drone's weight", () -> Battery.fitTo(p)));
		s.add(new Setting.Header("Warnings"));
		s.add(new Setting.Number("Low battery warning", () -> p.lowBatteryPercent, v -> p.lowBatteryPercent = v, 0, 60, 5, "%.0f%%"));
		s.add(new Setting.Header("Props (Freecam only)"));
		s.add(new Setting.Toggle("Prop damage", () -> p.propDamage, v -> p.propDamage = v,
			"Hard hits break props: less thrust, shaking, and a pull to the broken side."));
		s.add(new Setting.Number("Prop toughness", () -> p.propToughness, v -> p.propToughness = v, 1, 40, 0.5, "%.1f m/s",
			"Hits slower than this don't hurt the props."));
		return s;
	}

	// ------------------------------------------------------------------ Video & Failsafe

	public static Screen video(Screen parent) {
		return new SettingsScreen(Component.literal("Video & Failsafe"), parent, SettingsScreens::videoSettings, ClientConfig::save, 170) {
			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				int line = y + 4;
				Gfx.text(g, font, "Channels in use nearby", x, line, 0xFFFFD060, true);
				line += 14;
				Minecraft mc = Minecraft.getInstance();
				int mine = ClientConfig.get().videoChannel;
				boolean any = false;
				for (DroneEntity d : VideoReceiver.transmitting(mc)) {
					if (FpvSession.get().active() && d == FpvSession.get().drone()) {
						continue;
					}
					any = true;
					boolean clash = d.videoChannel() == mine;
					Gfx.text(g, font, DroneEntity.channelName(d.videoChannel()) + "  " + d.pilotName() + (clash ? "  (yours!)" : ""), x, line,
						clash ? 0xFFFF7070 : 0xFFFFFFFF, true);
					line += 12;
					if (line > y + h / 2) break;
				}
				if (!any) {
					Gfx.text(g, font, mc.level == null ? "Join a world to see them." : "None.", x, line, 0xFFB0B0B0, true);
					line += 12;
				}
				ModPayloads.ServerRules2S2C rules = FpvSession.get().rules2();
				if (mc.level != null && rules != null) {
					line += 4;
					if (!rules.allowSpectating()) {
						Gfx.text(g, font, "Watching is off on this server.", x, line, 0xFFFF7070, true);
						line += 12;
					}
					if (!rules.allowGpsRescue()) {
						Gfx.text(g, font, "GPS Rescue is off on this server.", x, line, 0xFFFF7070, true);
						line += 12;
					}
				}
				Component mast = LinkedMast.describe(mc);
				if (mast != null) {
					Gfx.wrap(g, font, mast, x, line + 4, w, 0xFFFFFFFF);
					line += 4 + font.split(mast, w).size() * font.lineHeight;
				}
				line = fairPlay(g, font, x, line, w, "signal loss");
				line += 8;
				Gfx.wrap(g, font, Component.literal(
					"Your channel is what your drone transmits on and what your goggles receive. Press "
						+ Bindings.key(Action.WATCH).getTranslatedKeyMessage().getString() + " with goggles on to watch the pilot on your channel. "
						+ "Two pilots on one channel spoil each other's picture. "
						+ "GPS Rescue flies home and lands when the link fails; bind it to a switch to call it in."), x, line, w, 0xFF909090);
			}
		};
	}

	private static List<Setting> videoSettings() {
		ClientConfig c = ClientConfig.get();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Video channel"));
		List<Integer> channels = new ArrayList<>();
		for (int i = 0; i < DroneEntity.VIDEO_CHANNELS; i++) {
			channels.add(i);
		}
		s.add(new Setting.Choice<>("Channel", channels, () -> c.videoChannel, v -> c.videoChannel = v,
			v -> DroneEntity.channelName(v) + " (" + DroneEntity.CHANNEL_MHZ[v] + " MHz)", false));
		s.add(new Setting.Toggle("Look for a free channel", () -> c.freeChannel, v -> c.freeChannel = v,
			"If another pilot near you is on your channel, you both only see static. On: your drone changes to a channel that nobody uses, and tells you."));
		s.add(new Setting.Header("Video link"));
		s.add(new Setting.Number("Signal loss", () -> c.signalLoss * 100, v -> c.signalLoss = v / 100, 0, 100, 5, "%.0f%%",
			"How much distance and terrain weaken the video link. 0% = perfect signal everywhere (no static, LQ 100). "
				+ "Jammers work regardless. Not in Freecam, which always has a clear picture."));
		s.add(new Setting.Toggle("Blocks weaken signal", () -> c.signalObstruction, v -> c.signalObstruction = v,
			"What's between you and the drone takes signal by what it's made of: metal and water the most, glass and leaves "
				+ "hardly any. The signal can also bend round things, out of a window or over a hill, for a price. "
				+ "Not in Freecam, which always has a clear picture."));
		s.add(new Setting.Choice<>("At range limit", List.of(ClientConfig.RangeEdge.values()), () -> c.rangeEdge, v -> c.rangeEdge = v,
			v -> v.displayName, false));
		s.add(new Setting.Header("Failsafe"));
		s.add(new Setting.Choice<>("On failsafe", List.of(ClientConfig.FailsafeProcedure.values()), () -> c.failsafe, v -> c.failsafe = v,
			v -> v.displayName, false));
		s.add(new Setting.Number("Rescue altitude", () -> c.rescueAltitude, v -> c.rescueAltitude = v, 5, 120, 1, "%.0f m",
			"GPS Rescue flies home at least this high above the launch point (higher over terrain)."));
		s.add(new Setting.Number("Rescue speed", () -> c.rescueSpeed, v -> c.rescueSpeed = v, 3, 30, 0.5, "%.1f m/s"));
		s.add(new Setting.Number("Descent speed", () -> c.rescueDescentSpeed, v -> c.rescueDescentSpeed = v, 0.5, 6, 0.1, "%.1f m/s"));
		return s;
	}

	// ------------------------------------------------------------------ Wind & Weather

	public static Screen wind(Screen parent) {
		return new SettingsScreen(Component.literal("Wind & Weather"), parent, SettingsScreens::windSettings, ClientConfig::save, 160) {
			private final Vector3d wind = new Vector3d();

			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				ClientConfig.WindSettings ws = ClientConfig.get().wind;
				Minecraft mc = Minecraft.getInstance();
				int line = y + 4;
				Gfx.text(g, font, "Wind here", x, line, 0xFFFFD060, true);
				line += 14;
				if (mc.level == null || mc.player == null) {
					Gfx.text(g, font, "Join a world to see it.", x, line, 0xFFB0B0B0, true);
					line += 12;
				} else if (!ws.enabled || ws.strength <= 0) {
					Gfx.text(g, font, "Off: calm air.", x, line, 0xFFB0B0B0, true);
					line += 12;
				} else {
					double weather = ws.weather ? Wind.weatherFactor(mc.level.getRainLevel(1F), mc.level.getThunderLevel(1F)) : 1;
					double px = mc.player.getX();
					double pz = mc.player.getZ();
					double t = mc.level.getGameTime();
					for (int height : new int[] {2, 10, 30}) {
						Wind.at(t, px, pz, height, weather, ws.strength, ws.gusts, wind);
						double speed = Math.sqrt(wind.x * wind.x + wind.z * wind.z);
						line = stat(g, font, x, line, w, height + " m up", String.format("%.1f m/s  %s", speed, compass(wind)));
					}
					line = stat(g, font, x, line, w, "Weather", weather > 2 ? "Thunder" : weather > 1.01 ? "Rain" : "Clear");
				}
				line = fairPlay(g, font, x, line, w, "wind");
				line += 8;
				Gfx.wrap(g, font, Component.literal(
					"Every player on a server feels the same wind. It changes from day to day, gusts, is weaker near the "
						+ "ground and calm indoors, and picks up in rain and storms. It pushes the quad and shakes it in gusts; "
						+ "fly into it and you lose speed."), x, line, w, 0xFF909090);
			}
		};
	}

	/** Says so where the server decides, not the settings. */
	//? if >=26.1 {
	private static int fairPlay(GuiGraphicsExtractor g, Font font, int x, int y, int w, String what) {
	//?} else {
	/*private static int fairPlay(GuiGraphics g, Font font, int x, int y, int w, String what) {
	*///?}
		if (!Conditions.fairPlay()) return y;
		Component text = Component.literal("Fair play is on here: the server sets the " + what + " for real drones. Yours is for Freecam.");
		Gfx.wrap(g, font, text, x, y + 4, w, 0xFFFFD060);
		return y + 4 + font.split(text, w).size() * font.lineHeight;
	}

	/** Where the wind blows from, as a compass point. */
	private static String compass(Vector3d wind) {
		String[] points = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
		// Minecraft: north is -Z, east is +X. The wind comes from the opposite of where it blows.
		double from = (Math.toDegrees(Math.atan2(-wind.x, wind.z)) + 360) % 360;
		return "from " + points[(int) Math.round(from / 45) % 8];
	}

	private static List<Setting> windSettings() {
		ClientConfig.WindSettings w = ClientConfig.get().wind;
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Wind"));
		s.add(new Setting.Toggle("Wind", () -> w.enabled, v -> w.enabled = v));
		s.add(new Setting.Number("Strength", () -> w.strength * 100, v -> w.strength = v / 100, 0, 200, 5, "%.0f%%",
			"100% = about 2.5 m/s at 10 m on an average day."));
		s.add(new Setting.Number("Gusts", () -> w.gusts * 100, v -> w.gusts = v / 100, 0, 100, 5, "%.0f%%"));
		s.add(new Setting.Toggle("Weather", () -> w.weather, v -> w.weather = v, "Rain and thunderstorms make it windier."));
		return s;
	}

	//? if >=26.1 {
	private static int stat(GuiGraphicsExtractor g, Font font, int x, int y, int w, String k, String v) {
	//?} else {
	/*private static int stat(GuiGraphics g, Font font, int x, int y, int w, String k, String v) {
	*///?}
		Gfx.text(g, font, k, x, y, 0xFFB0B0B0, true);
		Gfx.text(g, font, v, x + w - font.width(v), y, 0xFFFFFFFF, true);
		return y + 12;
	}

	public static Screen recording(Screen parent) {
		return new SettingsScreen(Component.literal("Recording (DVR)"), parent, SettingsScreens::recordingSettings, ClientConfig::save, 170) {
			/** The path that's being typed, and when it last changed: looking for ffmpeg after every letter would start it again and again. */
			private String typed = ClientConfig.get().recording.ffmpegPath;
			private long typedMillis;

			@Override
			//? if >=26.1 {
			protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
			//?} else {
			/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
			*///?}
				ClientConfig.Recording r = ClientConfig.get().recording;
				if (!typed.equals(r.ffmpegPath)) {
					typed = r.ffmpegPath;
					typedMillis = System.currentTimeMillis();
				}
				boolean typing = System.currentTimeMillis() - typedMillis < 800;
				if (!typing) FfmpegLocator.locate(typed);
				var found = typing ? null : FfmpegLocator.result();
				int line = y + 4;
				Gfx.text(g, font, "ffmpeg", x, line, 0xFFFFD060, true);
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
				Gfx.text(g, font, status, x, line, color, true);
				line += 12;
				String result = switch (r.format) {
					case MOV_BUILTIN -> "Records built-in MOV.";
					case MP4_FFMPEG -> found != null && found.isEmpty() ? "MP4 needs ffmpeg!" : "Records MP4 (H.264).";
					case AUTO -> found != null && found.isPresent() ? "Records MP4 (H.264)." : "Records built-in MOV.";
				};
				Gfx.text(g, font, result, x, line, 0xFFFFFFFF, true);
				line += 12;
				Gfx.text(g, font, r.views.isEmpty() ? "Films what your screen shows." : r.views.size() == 1 ? "Films one view." : "Films " + r.views.size() + " views at once.",
					x, line, 0xFFFFFFFF, true);
				line += 18;
				Gfx.wrap(g, font, Component.literal(
					"Bind \"Record video\" to a radio switch in Switch Bindings, or press J. "
						+ "Videos go to the fpv_recordings folder. "
						+ "Built-in MOV needs nothing installed but files are big. "
						+ "MP4 uses the graphics card's encoder (NVENC/AMF/QuickSync) when ffmpeg supports it. "
						+ "Is ffmpeg installed but not found? Type where it is on the left."), x, line, w, 0xFF909090);
			}
		};
	}

	/** Whether a recording films this view. */
	private static Setting view(ClientConfig.Recording r, ClientConfig.CameraView view, String label, String tooltip) {
		return new Setting.Toggle(label, () -> r.views.contains(view), on -> {
			// In the order of the views: a new list, as a recording may be going through the old one.
			List<ClientConfig.CameraView> chosen = new ArrayList<>();
			for (ClientConfig.CameraView v : ClientConfig.CameraView.values()) {
				if (v == view ? on : r.views.contains(v)) chosen.add(v);
			}
			r.views = chosen;
		}, tooltip + " Each view you switch on is filmed into a file of its own. One that isn't on your screen has to be drawn on top, which takes about as "
			+ "long as your own picture.");
	}

	private static List<Setting> recordingSettings() {
		ClientConfig.Recording r = ClientConfig.get().recording;
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Header("Views to film (none = your screen)"));
		s.add(view(r, ClientConfig.CameraView.FPV, "FPV", "The drone's own camera, whatever your screen shows."));
		s.add(view(r, ClientConfig.CameraView.CHASE, "Chase", "The drone from behind, for example while you fly in FPV. Its distance and height are in K > Camera."));
		s.add(view(r, ClientConfig.CameraView.LINE_OF_SIGHT, "Line of sight", "The drone as seen from where your body stands."));
		s.add(new Setting.Toggle("Zoom in line of sight", () -> r.zoomLineOfSight, v -> r.zoomLineOfSight = v,
			"The line-of-sight video zooms in on the drone as it flies away, so that it doesn't shrink to a dot."));
		s.add(new Setting.Header("Video"));
		s.add(new Setting.Choice<>("Format", List.of(ClientConfig.Recording.Format.values()), () -> r.format, v -> r.format = v,
			v -> v.displayName, false));
		s.add(new Setting.Choice<>("Resolution", List.of(ClientConfig.Recording.Resolution.values()), () -> r.resolution,
			v -> r.resolution = v, v -> v.displayName, false));
		s.add(new Setting.Choice<>("Frame rate", List.of(30, 60), () -> r.fps, v -> r.fps = v, v -> v + " fps", false));
		s.add(new Setting.Toggle("Record OSD", () -> r.recordOsd, v -> r.recordOsd = v,
			"On: the video shows the OSD, like analog DVR. Off: clean camera footage, like HD goggles. The chase and line-of-sight views are always clean."));
		s.add(new Setting.Toggle("Record sound", () -> r.sound, v -> r.sound = v,
			"Each filmed view hears from its own camera: loud on board, faint from far away. A video of your screen has what you hear. Your master volume doesn't matter, "
				+ "unless it's 0: then the game plays no sounds at all."));
		s.add(new Setting.Toggle("GPU encoder", () -> r.hardwareEncoder, v -> r.hardwareEncoder = v,
			"MP4: use the graphics card's video encoder (NVENC/AMF/QuickSync) when ffmpeg supports it. Much less CPU load "
				+ "than x264, so the game keeps its frame rate."));
		s.add(new Setting.Number("MOV quality", () -> r.jpegQuality * 100, v -> r.jpegQuality = v / 100, 50, 100, 1, "%.0f%%",
			"JPEG quality of the built-in MOV encoder. Higher = sharper and bigger files."));
		s.add(new Setting.Text("ffmpeg path", () -> r.ffmpegPath, v -> r.ffmpegPath = v.trim(), "found by itself",
			"Only needed if ffmpeg isn't found by itself: the program or the folder it's in, e.g. C:\\Tools\\ffmpeg\\bin"));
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
			//?} elif >=1.21 {
			/*net.minecraft.util.Util.getPlatform().openPath(dir);
			*///?} else {
			/*net.minecraft.util.Util.getPlatform().openFile(dir.toFile());
			*///?}
		}));
		return s;
	}
}
