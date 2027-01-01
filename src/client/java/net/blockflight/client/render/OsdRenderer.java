package net.blockflight.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Random;
//? if fabric && >=1.21.11 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
//?}
import net.blockflight.Blockflight;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.session.Conditions;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.HitWarning;
import net.blockflight.client.session.LostVideo;
import net.blockflight.client.session.ScoutFinds;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads.ScoutS2C;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.osd.Placement;
import net.blockflight.physics.CameraView;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
//? if >=1.21.11 {
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*import com.mojang.blaze3d.systems.RenderSystem;
*///?}
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Betaflight-style on-screen display. Every element is drawn from an {@link OsdData} snapshot at a configurable
 * position, so the same code renders the live OSD and the layout editor preview.
 */
//? if fabric && >=1.21.11 {
public final class OsdRenderer implements HudElement {
//?} else {
/*public final class OsdRenderer {
*///?}
	private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
	private static final String[] CARDINALS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
	private static final Identifier NOISE = Blockflight.id("dynamic/osd_static");
	private static final int NOISE_SIZE = 256;
	private final Random noise = new Random();
	private boolean noiseReady;
	private float partialTick;

	/** With this much static nobody can read the OSD. */
	private static final double BURIED = 0.7;

	/** From this many metres of fiber left the OSD warns. */
	private static final double FIBER_LOW = 50;

	/** Screen-space box of a drawn element, for hit testing in the editor. */
	public record Box(int x0, int y0, int x1, int y1) {
		public boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	//? if fabric && >=26.1 {
	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
	//?} elif >=26.1 {
	/*public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
	*///?} elif fabric && >=1.21.11 {
	/*@Override
	public void render(GuiGraphics g, DeltaTracker deltaTracker) {
		partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
	*///?} elif >=1.21 {
	/*public void render(GuiGraphics g, DeltaTracker deltaTracker) {
		partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
	*///?} else {
	/*public void render(GuiGraphics g, float partial) {
		partialTick = partial;
	*///?}
		drawPicture(g);
		double hit = HitWarning.strength();
		if (hit > 0) drawHit(g, hit);
	}

	//? if >=26.1 {
	private void drawPicture(GuiGraphicsExtractor g) {
	//?} else {
	/*private void drawPicture(GuiGraphics g) {
	*///?}
		FpvSession session = FpvSession.get();
		VideoReceiver watch = VideoReceiver.get();
		if (LostVideo.showing() || (session.linkLost() && !FpvSession.lineOfSight())) {
			// No video at all: the goggles show only snow, whatever the static settings, and no OSD (the video
			// carried it). The goggles' own recording indicator stays. (In line of sight there is no video to lose.)
			drawStatic(g, g.guiWidth(), g.guiHeight(), 1, true);
			drawRecIndicator(g);
			if (!LostVideo.showing()) {
				drawNoSignal(g, session.lostReason(OsdStore.get().metric), session.rescuing() ? "GPS RESCUE FLIES IT HOME" : null);
			}
			return;
		}
		if (!session.active() && watch.watching()) {
			drawWatched(g, watch);
			return;
		}
		if (!session.active()) {
			drawRecIndicator(g);
			return;
		}
		OsdConfig cfg = OsdStore.get();
		int w = g.guiWidth();
		int h = g.guiHeight();
		boolean fpv = ClientConfig.get().cameraView == ClientConfig.CameraView.FPV;
		OsdData data = OsdData.fromSession(session, cfg.enabled && fpv);

		if (cfg.enabled) {
			if (fpv) {
				drawCrosshair(g, cfg, w / 2, h / 2);
				if (!data.cameraDown) {
					drawHorizon(g, cfg, data, w, h);
				}
				if (data.dropPoint != null) {
					drawDropMarker(g, cfg, data, w, h);
				}
				if (session.isScout()) {
					drawFinds(g, cfg, data, w, h, partialTick);
				}
			}
			for (OsdElement e : OsdElement.values()) {
				// Keyboard and mouse have no sticks to feel, so their pilot always sees where those are.
				boolean on = cfg.placement(e).enabled || e == OsdElement.STICKS && session.withMouse();
				if (e != OsdElement.RECORDING && on) {
					drawElement(g, cfg, data, e, w, h, false, false);
				}
			}
		}
		finishPicture(g, cfg, data, w, h, fpv);
	}

	/**
	 * The snow, over the OSD: on an analog link the flight controller draws the OSD into the camera's picture before the
	 * VTX sends it, so noise buries both. The recording indicator is the goggles' own and stays clean on top.
	 */
	//? if >=26.1 {
	private void finishPicture(GuiGraphicsExtractor g, OsdConfig cfg, OsdData data, int w, int h, boolean snow) {
	//?} else {
	/*private void finishPicture(GuiGraphics g, OsdConfig cfg, OsdData data, int w, int h, boolean snow) {
	*///?}
		//? if <1.21.11 {
		/*// Text is drawn a little in front in depth here; what comes after it has to be further in front.
		g.pose().pushPose();
		g.pose().translate(0F, 0F, 10F);
		*///?}
		double strength = snow ? Conditions.staticStrength(data.freecam ? FpvSession.Kind.FREECAM : FpvSession.Kind.ENTITY) : 0;
		if (strength > 0) {
			drawStatic(g, w, h, data.staticLevel * strength, false);
			FpvSession session = FpvSession.get();
			if (session.active() && data.staticLevel * strength > BURIED && session.interference() > 0.5) {
				drawNoSignal(g, session.sharedChannel(), null); // (the snow is on the OSD's own warning too)
			}
		}
		if (cfg.enabled && cfg.placement(OsdElement.RECORDING).enabled) {
			drawElement(g, cfg, data, OsdElement.RECORDING, w, h, false, false);
		}
		//? if <1.21.11 {
		/*g.pose().popPose();
		*///?}
	}

	/** Someone else's video: their picture with what it can show of the OSD (no sticks, timer, home...). */
	//? if >=26.1 {
	private void drawWatched(GuiGraphicsExtractor g, VideoReceiver watch) {
	//?} else {
	/*private void drawWatched(GuiGraphics g, VideoReceiver watch) {
	*///?}
		OsdConfig cfg = OsdStore.get();
		int w = g.guiWidth();
		int h = g.guiHeight();
		OsdData data = OsdData.fromWatched(watch);
		if (cfg.enabled) {
			drawCrosshair(g, cfg, w / 2, h / 2);
			drawHorizon(g, cfg, data, w, h);
			for (OsdElement e : OsdElement.values()) {
				if (e != OsdElement.RECORDING && cfg.placement(e).enabled && WATCHED_ELEMENTS.contains(e)) {
					drawElement(g, cfg, data, e, w, h, false, false);
				}
			}
		}
		finishPicture(g, cfg, data, w, h, true);
	}

	/** What a spectator's OSD can show. */
	private static final java.util.Set<OsdElement> WATCHED_ELEMENTS = java.util.EnumSet.of(OsdElement.FLIGHT_MODE,
		OsdElement.PROFILE_NAME, OsdElement.ARM_STATUS, OsdElement.HEADING, OsdElement.LINK_QUALITY, OsdElement.SPEED,
		OsdElement.VERTICAL_SPEED, OsdElement.ALTITUDE, OsdElement.RECORDING, OsdElement.BATTERY, OsdElement.VIDEO_CHANNEL,
		OsdElement.PROPS);

	// ------------------------------------------------------------------ elements

	/**
	 * Draws one element at its configured place.
	 *
	 * @param editor  draw placeholders for things that are normally hidden (e.g. ARM_STATUS while armed)
	 * @param dimmed  draw faded (disabled elements in the editor)
	 */
	//? if >=26.1 {
	public static Box drawElement(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean editor, boolean dimmed) {
	//?} else {
	/*public static Box drawElement(GuiGraphics g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean editor, boolean dimmed) {
	*///?}
		Font font = Minecraft.getInstance().font;
		boolean blinkOn = !cfg.blinkWarnings || (System.currentTimeMillis() / 400) % 2 == 0;
		int color = cfg.color;
		int warn = cfg.warningColor;
		double big = 1.5;
		String text;
		double scale = 1;
		boolean show = true;
		switch (e) {
			case FLIGHT_MODE -> text = d.mode + (d.freecam ? "  FREECAM" : "");
			case PROFILE_NAME -> text = d.profile;
			case ARM_STATUS -> {
				text = "DISARMED";
				scale = big;
				show = !d.armed || editor;
			}
			case WARNINGS -> {
				text = d.warning != null ? d.warning : (d.turtle ? "TURTLE" : (editor ? "WARNING" : ""));
				scale = big;
				color = d.warning != null || editor ? warn : color;
				show = !text.isEmpty() && (blinkOn || editor || d.warning == null);
			}
			case LINK_QUALITY -> {
				// On fiber it's always 100: how much of that is left says more.
				text = d.fiber >= 0 ? "FIBER " + length(d.fiber, cfg.metric) : "LQ " + d.linkQuality + (d.overMast ? " ANT" : "");
				if (d.fiber >= 0 ? d.fiber < FIBER_LOW : d.linkQuality < 30) {
					color = warn;
					show = blinkOn || editor;
				}
			}
			case RANGE -> text = length(d.distance, cfg.metric).replaceAll("[a-z]", "") + "/" + length(d.range, cfg.metric);
			case THROTTLE -> text = "THR " + Math.round(d.throttle * 100) + "%";
			case SPEED -> text = cfg.metric ? Math.round(d.speed * 3.6) + " KM/H" : Math.round(d.speed * 2.237) + " MPH";
			case VERTICAL_SPEED -> {
				double vs = cfg.metric ? d.verticalSpeed : d.verticalSpeed * 3.281;
				text = (vs >= 0 ? "↑" : "↓") + String.format(" %.1f", Math.abs(vs)) + (cfg.metric ? " M/S" : " FT/S");
			}
			case ALTITUDE -> text = "ALT " + length(d.altitude, cfg.metric);
			case TIMER -> {
				int secs = (int) d.armedSeconds;
				text = String.format("%02d:%02d", secs / 60, secs % 60);
			}
			case RECORDING -> {
				text = editor && !Recorder.get().isRecording() ? "● REC 00:00" : recText();
				color = warn;
				show = Recorder.get().isRecording() || editor;
			}
			case PAYLOAD -> {
				text = d.payloadName + (d.carries ? "" : d.payloadArmed ? " ARMED" : d.payloadNeedsCycle ? " SWITCH" : " SAFE");
				boolean alert = !d.carries && (d.payloadArmed || d.payloadNeedsCycle);
				color = alert ? warn : color;
				show = (d.kamikaze || d.carries || editor) && (!alert || !d.payloadArmed || blinkOn || editor);
			}
			case HOME -> text = homeArrow(d) + " " + length(Math.sqrt(d.homeDx * d.homeDx + d.homeDz * d.homeDz), cfg.metric);
			case BATTERY -> {
				boolean perCell = cfg.perCellVoltage && d.cells > 0;
				double v = perCell ? d.voltage / d.cells : d.voltage;
				text = String.format(perCell ? "%.2fV" : "%.1fV", v);
				boolean low = d.batteryEnabled && !d.watching && d.batteryLow;
				color = low ? warn : color;
				show = (d.batteryEnabled || editor) && (!low || blinkOn || editor);
			}
			case MAH_DRAWN -> {
				text = Math.round(d.mahDrawn) + "mAh";
				show = d.batteryEnabled || editor;
			}
			case CURRENT -> {
				text = String.format("%.1fA", d.current);
				show = d.batteryEnabled || editor;
			}
			case WIND -> {
				text = ARROWS[(int) Math.round(((d.windRelative % 360) + 360) % 360 / 45.0) % 8] + " "
					+ (cfg.metric ? String.format("%.0f M/S", d.windSpeed) : String.format("%.0f MPH", d.windSpeed * 2.237));
				show = d.windSpeed > 0.2 || editor;
			}
			case VIDEO_CHANNEL -> {
				text = DroneEntity.channelName(d.videoChannel) + " " + (d.videoChannel >= 0 ? DroneEntity.CHANNEL_MHZ[d.videoChannel] : "");
				show = d.videoChannel >= 0 || editor;
			}
			case HEADING -> {
				return drawCompass(g, cfg, d, e, w, h, dimmed);
			}
			case STICKS -> {
				return drawSticksElement(g, cfg, d, e, w, h, dimmed);
			}
			case PROPS -> {
				return drawPropsElement(g, cfg, d, e, w, h, editor, dimmed);
			}
			case STATS -> {
				return drawStatsElement(g, cfg, d, e, w, h, dimmed);
			}
			default -> text = "";
		}

		double s = scale * cfg.scale;
		int tw = (int) Math.ceil(font.width(text) * s);
		int th = (int) Math.ceil(font.lineHeight * s);
		Box box = place(cfg.placement(e), e, Math.max(tw, 4), th, w, h);
		if (show && !text.isEmpty()) {
			drawText(g, font, cfg, text, box.x0, box.y0, s, color, dimmed);
		}
		return box;
	}

	/** What the goggles themselves say over the snow: that there's no signal, and why. */
	//? if >=26.1 {
	private static void drawNoSignal(GuiGraphicsExtractor g, @org.jspecify.annotations.Nullable String why, @org.jspecify.annotations.Nullable String then) {
	//?} else {
	/*private static void drawNoSignal(GuiGraphics g, @org.jspecify.annotations.Nullable String why, @org.jspecify.annotations.Nullable String then) {
	*///?}
		if (why == null) return;
		Font font = Minecraft.getInstance().font;
		String[] lines = then == null ? new String[] {"NO SIGNAL", why} : new String[] {"NO SIGNAL", why, then};
		int y = g.guiHeight() * 2 / 5;
		for (int i = 0; i < lines.length; i++) {
			int scale = i == 0 ? 2 : 1;
			int half = font.width(lines[i]) * scale / 2;
			int x = g.guiWidth() / 2 - half;
			g.fill(x - 3, y - 2, x + 2 * half + 2, y + font.lineHeight * scale, 0xB0101010);
			Gfx.push(g);
			Gfx.translate(g, x, y);
			Gfx.scale(g, scale, scale);
			Gfx.text(g, font, lines[i], 0, 0, 0xFFFFFFFF, true);
			Gfx.pop(g);
			y += font.lineHeight * scale + 3;
		}
	}

	/** The goggles' recording indicator alone, top right (when there's no OSD to carry it). */
	//? if >=26.1 {
	private static void drawRecIndicator(GuiGraphicsExtractor g) {
	//?} else {
	/*private static void drawRecIndicator(GuiGraphics g) {
	*///?}
		if (Recorder.get().isRecording()) {
			Font font = Minecraft.getInstance().font;
			String rec = recText();
			Gfx.text(g, font, rec, g.guiWidth() - font.width(rec) - 4, 4, 0xFFFF4040, true);
		}
	}

	/**
	 * The payload dropper's aim point: where a warhead released now would land, projected through the FPV camera, with
	 * the seconds it would fall.
	 */
	//? if >=26.1 {
	private static void drawDropMarker(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, int w, int h) {
	//?} else {
	/*private static void drawDropMarker(GuiGraphics g, OsdConfig cfg, OsdData d, int w, int h) {
	*///?}
		double[] p = d.dropPoint;
		net.minecraft.world.phys.Vec3 cam = FpvCamera.lastPosition;
		org.joml.Vector3d local = FpvCamera.lastRotation.transformInverse(new org.joml.Vector3d(p[0] - cam.x, p[1] - cam.y, p[2] - cam.z));
		if (local.z > -0.05) {
			return; // behind the camera
		}
		double f = (h / 2.0) / Math.tan(Math.toRadians(d.verticalFov) / 2);
		int x = (int) Math.round(w / 2.0 + local.x / -local.z * f);
		int y = (int) Math.round(h / 2.0 - local.y / -local.z * f);
		if (x < -20 || x > w + 20 || y < -20 || y > h + 20) {
			return;
		}
		int c = cfg.argb(cfg.warningColor);
		int s = Math.max(1, (int) Math.round(cfg.scale));
		int r = 6 * s;
		// A square with a gap in each side, and a center dot.
		g.fill(x - r, y - r, x - r / 3, y - r + s, c);
		g.fill(x + r / 3, y - r, x + r + s, y - r + s, c);
		g.fill(x - r, y + r, x - r / 3, y + r + s, c);
		g.fill(x + r / 3, y + r, x + r + s, y + r + s, c);
		g.fill(x - r, y - r, x - r + s, y - r / 3, c);
		g.fill(x - r, y + r / 3, x - r + s, y + r + s, c);
		g.fill(x + r, y - r, x + r + s, y - r / 3, c);
		g.fill(x + r, y + r / 3, x + r + s, y + r + s, c);
		g.fill(x, y, x + s, y + s, c);
		Font font = Minecraft.getInstance().font;
		String t = String.format("%.1fs", p[3] / 20.0);
		drawText(g, font, cfg, t, x - (int) (font.width(t) * cfg.scale / 2), y + r + 3 * s, cfg.scale, cfg.warningColor, false);
	}

	/** The colour of what a scout has marked, as on the radars (tools/gen_textures.py). */
	private static final int FOUND = 0xFFA030;

	/** Brackets round the enemies that our scout has marked, with how far away they are: bright round those it sees, and pale where the others were when they were last seen. */
	//? if >=26.1 {
	private static void drawFinds(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, int w, int h, float partialTick) {
	//?} else {
	/*private static void drawFinds(GuiGraphics g, OsdConfig cfg, OsdData d, int w, int h, float partialTick) {
	*///?}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		net.minecraft.world.phys.Vec3 cam = FpvCamera.lastPosition;
		CameraView view = new CameraView(FpvCamera.lastRotation, 2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(d.verticalFov) / 2) * w / h)), (double) w / h);
		org.joml.Vector3d p = new org.joml.Vector3d();
		for (ScoutS2C.Find find : ScoutFinds.marked()) {
			boolean seen = ScoutFinds.seen(find);
			var e = seen ? mc.level.getEntity(find.entity()) : null;
			net.minecraft.world.phys.Vec3 at = e != null ? e.getPosition(partialTick) : new net.minecraft.world.phys.Vec3(find.x(), find.y(), find.z());
			double half = e != null ? e.getBbWidth() / 2 : 0.3;
			double x0 = 9, y0 = 9, x1 = -9, y1 = -9;
			boolean behind = false;
			for (int i = 0; i < 8; i++) {
				view.project(at.x + (i & 1) * 2 * half - half - cam.x, at.y + (i >> 1 & 1) * find.height() - cam.y, at.z + (i >> 2 & 1) * 2 * half - half - cam.z, p);
				behind |= p.z < 0.05;
				x0 = Math.min(x0, p.x);
				x1 = Math.max(x1, p.x);
				y0 = Math.min(y0, p.y);
				y1 = Math.max(y1, p.y);
			}
			if (behind || x1 < -1 || x0 > 1 || y1 < -1 || y0 > 1) continue;
			int pad = (int) Math.max(2, Math.round(2 * cfg.scale));
			int left = (int) Math.round((x0 + 1) / 2 * w) - pad;
			int right = (int) Math.round((x1 + 1) / 2 * w) + pad;
			int top = (int) Math.round((1 - y1) / 2 * h) - pad;
			int bottom = (int) Math.round((1 - y0) / 2 * h) + pad;
			int c = (cfg.argb(FOUND) & 0xFFFFFF) | (int) ((cfg.argb(FOUND) >>> 24) * (seen ? 1 : 0.5)) << 24;
			brackets(g, left, top, right, bottom, Math.max(3, Math.min(8, (right - left) / 3)), c);
			Font font = mc.font;
			String far = length(at.distanceTo(cam), cfg.metric);
			drawText(g, font, cfg, far, (left + right) / 2 - (int) (font.width(far) * cfg.scale / 2), bottom + 2, cfg.scale, FOUND, !seen);
		}
	}

	/** The four corners of a frame. */
	//? if >=26.1 {
	private static void brackets(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int size, int c) {
	//?} else {
	/*private static void brackets(GuiGraphics g, int x0, int y0, int x1, int y1, int size, int c) {
	*///?}
		for (int i = 0; i < 4; i++) {
			int x = i % 2 == 0 ? x0 : x1;
			int y = i < 2 ? y0 : y1;
			g.fill(i % 2 == 0 ? x : x - size, y, i % 2 == 0 ? x + size : x + 1, y + 1, c);
			g.fill(x, i < 2 ? y + 1 : y - size, x + 1, i < 2 ? y + size : y, c);
		}
	}

	/** "42m", or "138ft". */
	private static String length(double metres, boolean metric) {
		return metric ? Math.round(metres) + "m" : Math.round(metres * 3.281) + "ft";
	}

	private static String recText() {
		int secs = (int) Recorder.get().elapsedSeconds();
		return String.format("● REC %02d:%02d", secs / 60, secs % 60);
	}

	/** Positions an element of the given pixel size, keeping it fully on screen. */
	public static Box place(Placement p, OsdElement e, int width, int height, int screenW, int screenH) {
		int x = e.left(p.x, width, screenW);
		int y = (int) Math.round(p.y * screenH);
		x = Math.max(0, Math.min(screenW - width, x));
		y = Math.max(0, Math.min(screenH - height, y));
		return new Box(x, y, x + width, y + height);
	}

	//? if >=26.1 {
	public static void drawText(GuiGraphicsExtractor g, Font font, OsdConfig cfg, String text, int x, int y, double scale, int rgb, boolean dimmed) {
	//?} else {
	/*public static void drawText(GuiGraphics g, Font font, OsdConfig cfg, String text, int x, int y, double scale, int rgb, boolean dimmed) {
	*///?}
		int argb = dimmed ? (0x50 << 24) | (rgb & 0xFFFFFF) : cfg.argb(rgb);
		int black = argb & 0xFF000000;
		Gfx.push(g);
		Gfx.translate(g, x, y);
		Gfx.scale(g, (float) scale, (float) scale);
		switch (cfg.textStyle) {
			case SHADOW -> Gfx.text(g, font, text, 0, 0, argb, true);
			case PLAIN -> Gfx.text(g, font, text, 0, 0, argb, false);
			case OUTLINE -> {
				Gfx.text(g, font, text, -1, 0, black, false);
				Gfx.text(g, font, text, 1, 0, black, false);
				Gfx.text(g, font, text, 0, -1, black, false);
				Gfx.text(g, font, text, 0, 1, black, false);
				Gfx.text(g, font, text, 0, 0, argb, false);
			}
			case BOXED -> {
				int bgAlpha = (int) ((argb >>> 24) * 0.55);
				g.fill(-2, -2, font.width(text) + 1, font.lineHeight, bgAlpha << 24);
				Gfx.text(g, font, text, 0, 0, argb, false);
			}
		}
		Gfx.pop(g);
	}

	private static String homeArrow(OsdData d) {
		if (d.homeDx * d.homeDx + d.homeDz * d.homeDz < 4) return "⌂";
		double bearing = Math.toDegrees(Math.atan2(d.homeDx, -d.homeDz));
		double rel = ((bearing - d.heading) % 360 + 360) % 360;
		return ARROWS[(int) Math.round(rel / 45.0) % 8];
	}

	/** Compass strip: ticks every 15°, letters at cardinal/intercardinal points, heading in the middle. */
	//? if >=26.1 {
	private static Box drawCompass(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	//?} else {
	/*private static Box drawCompass(GuiGraphics g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	*///?}
		Font font = Minecraft.getInstance().font;
		double s = cfg.scale;
		int width = (int) (120 * s);
		int height = (int) (20 * s);
		Box box = place(cfg.placement(e), e, width, height, w, h);
		int argb = dimmed ? 0x50FFFFFF & (0xFF000000 | cfg.color) : cfg.argb(cfg.color);
		int cx = (box.x0 + box.x1) / 2;
		double pxPerDeg = width / 120.0;
		for (int deg = (int) Math.floor((d.heading - 60) / 15) * 15; deg <= d.heading + 60; deg += 15) {
			int x = cx + (int) Math.round((deg - d.heading) * pxPerDeg);
			if (x < box.x0 || x >= box.x1) continue;
			int norm = ((deg % 360) + 360) % 360;
			if (norm % 45 == 0) {
				String label = CARDINALS[norm / 45];
				drawText(g, font, cfg, label, x - (int) (font.width(label) * s / 2), box.y0, s, cfg.color, dimmed);
			} else {
				g.fill(x, box.y0 + (int) (3 * s), x + 1, box.y0 + (int) (7 * s), argb);
			}
		}
		g.fill(cx, box.y0 + (int) (10 * s), cx + 1, box.y0 + (int) (12 * s), argb);
		String hd = String.format("%03d", Math.round(d.heading) % 360);
		drawText(g, font, cfg, hd, cx - (int) (font.width(hd) * s / 2), box.y0 + (int) (12 * s), s, cfg.color, dimmed);
		return box;
	}

	//? if >=26.1 {
	private static Box drawSticksElement(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	//?} else {
	/*private static Box drawSticksElement(GuiGraphics g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	*///?}
		int r = (int) Math.round(14 * cfg.scale);
		int gap = (int) Math.round(10 * cfg.scale);
		int width = 4 * r + gap + 2;
		int height = 2 * r + 1;
		Box box = place(cfg.placement(e), e, width, height, w, h);
		int argb = dimmed ? (0x50 << 24) | cfg.color : cfg.argb(cfg.color);
		int cy = box.y0 + r;
		drawStick(g, box.x0 + r, cy, r, d.leftX, d.leftY, argb);
		drawStick(g, box.x1 - r - 1, cy, r, d.rightX, d.rightY, argb);
		return box;
	}

	/**
	 * The four props, nose up, as squares on the ends of the frame's arms: green while sound, yellow when chipped, red
	 * when badly damaged, an empty red box once broken. Hidden until a prop takes damage (always shown in the editor).
	 */
	//? if >=26.1 {
	private static Box drawPropsElement(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean editor, boolean dimmed) {
	//?} else {
	/*private static Box drawPropsElement(GuiGraphics g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean editor, boolean dimmed) {
	*///?}
		int sq = Math.max(3, (int) Math.round(5 * cfg.scale));
		int span = Math.max(sq + 4, (int) Math.round(14 * cfg.scale));
		int size = span + sq;
		Box box = place(cfg.placement(e), e, size, size, w, h);
		boolean damaged = false;
		for (double p : d.props) {
			if (p < 0.999) damaged = true;
		}
		if (!editor && (!d.propDamage || !damaged)) {
			return box;
		}
		int alpha = dimmed ? 0x50 : cfg.argb(0) >>> 24;
		int arms = ((alpha * 2 / 5) << 24) | (cfg.color & 0xFFFFFF);
		int cx = box.x0 + size / 2;
		int cy = box.y0 + size / 2;
		// The arms: dotted diagonals from the body to each motor.
		for (int k = -span / 2; k <= span / 2; k += 2) {
			g.fill(cx + k, cy + k, cx + k + 1, cy + k + 1, arms);
			g.fill(cx + k, cy - k, cx + k + 1, cy - k + 1, arms);
		}
		for (int i = 0; i < 4; i++) {
			int x = box.x0 + (i % 2 == 0 ? 0 : span);
			int y = box.y0 + (i < 2 ? 0 : span);
			double health = d.props[i];
			int rgb = health >= 0.75 ? 0x40E040 : health >= 0.4 ? 0xF0D040 : 0xFF4040;
			int color = (alpha << 24) | rgb;
			if (health <= 0.001) {
				Gfx.outline(g, x, y, sq, sq, color);
			} else {
				g.fill(x, y, x + sq, y + sq, color);
			}
		}
		return box;
	}

	/** The summary of the last flight, a line each. Nothing while there is none. */
	//? if >=26.1 {
	private static Box drawStatsElement(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	//?} else {
	/*private static Box drawStatsElement(GuiGraphics g, OsdConfig cfg, OsdData d, OsdElement e, int w, int h, boolean dimmed) {
	*///?}
		Font font = Minecraft.getInstance().font;
		java.util.List<String> lines = d.lastFlight != null ? d.lastFlight.lines(cfg.metric, cfg.perCellVoltage) : java.util.List.of();
		int lineHeight = (int) Math.ceil((font.lineHeight + 1) * cfg.scale);
		int width = 4;
		for (String line : lines) {
			width = Math.max(width, (int) Math.ceil(font.width(line) * cfg.scale));
		}
		Box box = place(cfg.placement(e), e, width, Math.max(1, lines.size()) * lineHeight, w, h);
		for (int i = 0; i < lines.size(); i++) {
			drawText(g, font, cfg, lines.get(i), box.x0, box.y0 + i * lineHeight, cfg.scale, cfg.color, dimmed);
		}
		return box;
	}

	/** Draws one gimbal: x and y in -1..1 (y up). */
	//? if >=26.1 {
	public static void drawStick(GuiGraphicsExtractor g, int cx, int cy, double x, double y) {
	//?} else {
	/*public static void drawStick(GuiGraphics g, int cx, int cy, double x, double y) {
	*///?}
		drawStick(g, cx, cy, 14, x, y, 0xFFFFFFFF);
	}

	//? if >=26.1 {
	private static void drawStick(GuiGraphicsExtractor g, int cx, int cy, int r, double x, double y, int argb) {
	//?} else {
	/*private static void drawStick(GuiGraphics g, int cx, int cy, int r, double x, double y, int argb) {
	*///?}
		int frame = (argb & 0x00FFFFFF) | ((int) ((argb >>> 24) * 0.65) << 24);
		int axis = (argb & 0x00FFFFFF) | ((int) ((argb >>> 24) * 0.25) << 24);
		Gfx.outline(g, cx - r, cy - r, r * 2 + 1, r * 2 + 1, frame);
		g.fill(cx, cy - r, cx + 1, cy + r, axis);
		g.fill(cx - r, cy, cx + r, cy + 1, axis);
		int px = cx + (int) Math.round(x * r);
		int py = cy - (int) Math.round(y * r);
		g.fill(px - 2, py - 2, px + 3, py + 3, argb);
	}

	// ------------------------------------------------------------------ center: crosshair + horizon

	//? if >=26.1 {
	public static void drawCrosshair(GuiGraphicsExtractor g, OsdConfig cfg, int cx, int cy) {
	//?} else {
	/*public static void drawCrosshair(GuiGraphics g, OsdConfig cfg, int cx, int cy) {
	*///?}
		int c = cfg.argb(cfg.color);
		int s = Math.max(1, (int) Math.round(cfg.scale));
		switch (cfg.crosshair) {
			case BETAFLIGHT -> {
				g.fill(cx - 6 * s, cy, cx - 2 * s, cy + s, c);
				g.fill(cx + 2 * s, cy, cx + 6 * s, cy + s, c);
				g.fill(cx, cy - 2 * s, cx + s, cy + 2 * s, c);
			}
			case CROSS -> {
				g.fill(cx - 7 * s, cy, cx + 8 * s, cy + s, c);
				g.fill(cx, cy - 7 * s, cx + s, cy + 8 * s, c);
			}
			case DOT -> g.fill(cx - s, cy - s, cx + s + 1, cy + s + 1, c);
			case CIRCLE -> {
				int r = 5 * s;
				for (int i = 0; i < 32; i++) {
					double a = i * Math.PI * 2 / 32;
					int x = cx + (int) Math.round(Math.cos(a) * r);
					int y = cy + (int) Math.round(Math.sin(a) * r);
					g.fill(x, y, x + 1, y + 1, c);
				}
				g.fill(cx, cy, cx + 1, cy + 1, c);
			}
			case NONE -> {
			}
		}
	}

	//? if >=26.1 {
	public static void drawHorizon(GuiGraphicsExtractor g, OsdConfig cfg, OsdData d, int w, int h) {
	//?} else {
	/*public static void drawHorizon(GuiGraphics g, OsdConfig cfg, OsdData d, int w, int h) {
	*///?}
		int c = cfg.argb(cfg.color);
		if (cfg.horizonSidebars) {
			int sx = (int) (w * 0.2);
			int half = (int) (h * 0.14);
			for (int side = -1; side <= 1; side += 2) {
				int x = w / 2 + side * sx;
				g.fill(x, h / 2 - half, x + 1, h / 2 + half, c);
				for (int t = -2; t <= 2; t++) {
					int y = h / 2 + t * half / 2;
					g.fill(side < 0 ? x - 3 : x + 1, y, side < 0 ? x : x + 4, y + 1, c);
				}
			}
		}
		if (cfg.horizon == OsdConfig.HorizonStyle.OFF) {
			return;
		}
		// Like Betaflight's artificial horizon this shows the drone's attitude, not the camera's: a level drone has the
		// line through the crosshair whatever the camera tilt.
		double pxPerRad = h / Math.toRadians(Math.max(10, d.verticalFov));
		int halfWidth = (int) (60 * cfg.scale);
		Gfx.push(g);
		Gfx.translate(g, w / 2F, h / 2F);
		Gfx.rotate(g, (float) -d.roll);
		Gfx.translate(g, 0, (float) (d.pitch * pxPerRad));
		switch (cfg.horizon) {
			case LINE -> {
				g.fill(-halfWidth, 0, -8, 1, c);
				g.fill(8, 0, halfWidth, 1, c);
			}
			case DASHED -> {
				for (int x = -halfWidth; x <= halfWidth - 7; x += 12) {
					if (Math.abs(x) < 10) continue;
					g.fill(x, 0, x + 7, 1, c);
				}
			}
			case LADDER -> {
				g.fill(-halfWidth, 0, -8, 1, c);
				g.fill(8, 0, halfWidth, 1, c);
				Font font = Minecraft.getInstance().font;
				int limit = (int) (h * 0.38);
				int pitchOffset = (int) (d.pitch * pxPerRad);
				for (int deg = -60; deg <= 60; deg += 10) {
					if (deg == 0) continue;
					int y = -(int) Math.round(Math.toRadians(deg) * pxPerRad);
					// Only draw rungs near the screen center.
					if (Math.abs(y + pitchOffset) > limit) continue;
					int inner = (int) (14 * cfg.scale);
					int outer = (int) (34 * cfg.scale);
					if (deg > 0) {
						g.fill(-outer, y, -inner, y + 1, c);
						g.fill(inner, y, outer, y + 1, c);
					} else {
						for (int x = inner; x < outer; x += 4) {
							g.fill(-x - 2, y, -x, y + 1, c);
							g.fill(x, y, x + 2, y + 1, c);
						}
					}
					String label = String.valueOf(Math.abs(deg));
					Gfx.text(g, font, label, outer + 3, y - 4, c, false);
					Gfx.text(g, font, label, -outer - 3 - font.width(label), y - 4, c, false);
				}
			}
			default -> {
			}
		}
		Gfx.pop(g);
	}

	// ------------------------------------------------------------------ analog static

	/**
	 * Analog snow. Drawn as a pre-generated noise texture tiled at a random offset each frame, so a weak signal costs
	 * a handful of GUI draws. (Drawing every speck and streak as its own {@code fill} made the GUI renderer's overlap
	 * check quadratic and tanked the frame rate far out or behind terrain.)
	 */
	//? if >=26.1 {
	private void drawStatic(GuiGraphicsExtractor g, int w, int h, double loss, boolean opaque) {
	//?} else {
	/*private void drawStatic(GuiGraphics g, int w, int h, double loss, boolean opaque) {
	*///?}
		if (opaque) {
			g.fill(0, 0, w, h, 0xFF181818); // nothing of the picture shows through
		}
		if (loss < 0.03) return;
		double n = Math.min(1, loss);
		if (n > 0.55) {
			int a = (int) (Math.min(1, (n - 0.55) / 0.45) * 235);
			g.fill(0, 0, w, h, (a << 24) | 0x202020);
		}
		ensureNoiseTexture();
		int alpha = (int) (255 * Math.min(1, n * 1.4));
		int layers = n > 0.5 ? 2 : 1;
		for (int i = 0; i < layers; i++) {
			blit(g, NOISE, noise.nextInt(NOISE_SIZE), noise.nextInt(NOISE_SIZE), w, h, NOISE_SIZE, NOISE_SIZE, (alpha << 24) | 0xFFFFFF);
		}
		// A few full-width tear lines on top.
		int lines = (int) Math.ceil(n * 6);
		for (int i = 0; i < lines; i++) {
			int y = noise.nextInt(h);
			int gray = 90 + noise.nextInt(166);
			int a = (int) (40 + 120 * n * noise.nextDouble());
			g.fill(0, y, w, y + 1, (a << 24) | (gray << 16) | (gray << 8) | gray);
		}
	}

	/** A texture over the whole screen in a colour, starting at u, v; it's repeated every tw x th pixels. */
	//? if >=26.1 {
	private static void blit(GuiGraphicsExtractor g, Identifier texture, float u, float v, int w, int h, int tw, int th, int argb) {
	//?} else {
	/*private static void blit(GuiGraphics g, Identifier texture, float u, float v, int w, int h, int tw, int th, int argb) {
	*///?}
		//? if >=1.21.11 {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, u, v, w, h, tw, th, argb);
		//?} else {
		/*RenderSystem.enableBlend();
		g.setColor((argb >> 16 & 0xFF) / 255F, (argb >> 8 & 0xFF) / 255F, (argb & 0xFF) / 255F, (argb >>> 24) / 255F);
		g.blit(texture, 0, 0, u, v, w, h, tw, th);
		g.setColor(1F, 1F, 1F, 1F);
		RenderSystem.disableBlend();
		*///?}
	}

	// ------------------------------------------------------------------ hit warning

	private static final Identifier EDGE = Blockflight.id("dynamic/hit_edge");
	private static final int EDGE_SIZE = 256;
	/** How far in from the edge it reaches, as a part of the screen. */
	private static final double EDGE_REACH = 0.24;
	private boolean edgeReady;

	/** The pilot's body was hurt: a red edge, over everything else. */
	//? if >=26.1 {
	private void drawHit(GuiGraphicsExtractor g, double strength) {
	//?} else {
	/*private void drawHit(GuiGraphics g, double strength) {
	*///?}
		if (!edgeReady) {
			edgeReady = true;
			NativeImage img = new NativeImage(EDGE_SIZE, EDGE_SIZE, true);
			for (int y = 0; y < EDGE_SIZE; y++) {
				for (int x = 0; x < EDGE_SIZE; x++) {
					double clear = (1 - edge(x)) * (1 - edge(y));
					setPixel(img, x, y, (int) Math.round(255 * (1 - clear)) << 24 | 0xFFFFFF);
				}
			}
			register(EDGE, img);
		}
		//? if <1.21.11 {
		/*// In front of the OSD's text and the snow.
		g.pose().pushPose();
		g.pose().translate(0F, 0F, 20F);
		*///?}
		blit(g, EDGE, 0, 0, g.guiWidth(), g.guiHeight(), g.guiWidth(), g.guiHeight(), (int) Math.round(230 * strength) << 24 | 0xE01414);
		//? if <1.21.11 {
		/*g.pose().popPose();
		*///?}
	}

	/** How red this column or row of the texture is, 0..1. */
	private static double edge(int i) {
		double in = Math.min(i + 0.5, EDGE_SIZE - i - 0.5) / EDGE_SIZE / EDGE_REACH;
		return in >= 1 ? 0 : Math.pow(1 - in, 1.7);
	}

	private void ensureNoiseTexture() {
		if (noiseReady) return;
		noiseReady = true;
		NativeImage img = new NativeImage(NOISE_SIZE, NOISE_SIZE, true);
		Random r = new Random(0x5EED);
		for (int y = 0; y < NOISE_SIZE; y++) {
			for (int x = 0; x < NOISE_SIZE; x++) {
				if (r.nextInt(100) < 7) {
					int gray = r.nextBoolean() ? 230 : 30;
					setPixel(img, x, y, 0xD0000000 | (gray << 16) | (gray << 8) | gray);
				}
			}
		}
		for (int i = 0; i < 90; i++) {
			int y = r.nextInt(NOISE_SIZE);
			int x0 = r.nextInt(NOISE_SIZE);
			int len = 20 + r.nextInt(120);
			int gray = 90 + r.nextInt(166);
			int a = 70 + r.nextInt(120);
			for (int x = 0; x < len; x++) {
				setPixel(img, (x0 + x) % NOISE_SIZE, y, (a << 24) | (gray << 16) | (gray << 8) | gray);
			}
		}
		register(NOISE, img);
	}

	private static void register(Identifier id, NativeImage img) {
		//? if >=1.21.11 {
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
		//?} else {
		/*Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
		*///?}
	}

	private static void setPixel(NativeImage img, int x, int y, int argb) {
		//? if >=1.21.11 {
		img.setPixel(x, y, argb);
		//?} else {
		/*// 1.21.1 takes ABGR.
		img.setPixelRGBA(x, y, (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16));
		*///?}
	}
}
