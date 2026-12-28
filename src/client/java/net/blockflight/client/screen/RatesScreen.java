package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.betaflight.CliDump;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.render.Gfx;
import net.blockflight.physics.AxisRates;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.RateType;
import net.blockflight.physics.Rates;
import net.blockflight.physics.ThrottleCurve;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Rates (all of Betaflight's kinds) and throttle curve, with live graphs. */
public class RatesScreen extends SettingsScreen {
	private static final int[] COLORS = {0xFFFF5555, 0xFF55FF55, 0xFF5599FF};

	/** The rates have just been copied for Betaflight. */
	private boolean copied;

	public RatesScreen(@Nullable Screen parent) {
		super(Component.literal("Rates & Throttle - " + ProfileStore.active().name), parent, null, ProfileStore::saveActive, 170);
		setFactory(this::settings);
	}

	private List<Setting> settings() {
		DroneProfile p = ProfileStore.active();
		List<Setting> s = new ArrayList<>();
		s.add(new Setting.Choice<>("Rate type", List.of(RateType.values()), () -> p.rateType, p::setRateType, t -> t.displayName, true));
		axis(s, "Roll", p.rollRates, p.rateType);
		axis(s, "Pitch", p.pitchRates, p.rateType);
		axis(s, "Yaw", p.yawRates, p.rateType);
		s.add(new Setting.Header("Throttle"));
		s.add(new Setting.Choice<>("Curve", List.of(false, true), () -> p.throttleHover >= 0, hover -> p.throttleHover = hover ? 0.5 : -1,
			hover -> hover ? "with a hover point" : "classic", true, "Betaflight has the one with a hover point since 2025.12: at \"mid\" the throttle is whatever you set it to there."));
		s.add(new Setting.Number("Throttle mid", () -> p.throttleMid, v -> p.throttleMid = v, 0.1, 0.9, 0.01, "%.2f"));
		if (p.throttleHover >= 0) {
			s.add(new Setting.Number("Throttle at mid (hover)", () -> p.throttleHover, v -> p.throttleHover = v, 0, 1, 0.01, "%.2f"));
		}
		s.add(new Setting.Number("Throttle expo", () -> p.throttleExpo, v -> p.throttleExpo = v, 0, 1, 0.01, "%.2f"));
		s.add(new Setting.Number("Throttle limit", () -> p.throttleLimit, v -> p.throttleLimit = v, 0.2, 1, 0.01, "%.2f"));
		s.add(new Setting.Number("Idle (air mode)", () -> p.idleThrottle, v -> p.idleThrottle = v, 0, 0.2, 0.005, "%.3f"));
		s.add(new Setting.Header("Your real quad"));
		s.add(new Setting.Button(copied ? "Copied. Paste it into Betaflight's CLI" : "Copy these for Betaflight", () -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(CliDump.rates(p));
			copied = true;
			rebuildWidgets();
		}));
		return s;
	}

	private static void axis(List<Setting> s, String name, AxisRates r, RateType t) {
		double[] range = t.ranges();
		s.add(new Setting.Header(name));
		s.add(new Setting.Number(t.labelA, () -> r.a, v -> r.a = v, range[0], range[1], t.degreesA ? 10 : 0.01, t.degreesA ? "%.0f" : "%.2f"));
		s.add(new Setting.Number(t.labelB, () -> r.b, v -> r.b = v, range[2], range[3], t.degreesB ? 10 : 0.01, t.degreesB ? "%.0f" : "%.2f"));
		s.add(new Setting.Number(t.labelC, () -> r.c, v -> r.c = v, range[4], range[5], 0.01, "%.2f"));
	}

	@Override
	//? if >=26.1 {
	protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
		DroneProfile p = ProfileStore.active();
		AxisRates[] axes = {p.rollRates, p.pitchRates, p.yawRates};
		String[] names = {"Roll", "Pitch", "Yaw"};

		int gh = Math.min(110, h / 2 - 30);
		int gx = x;
		int gy = y + 12;
		Gfx.text(g, font, "Rate curves (deg/s)", gx, y, 0xFFFFD060, true);
		double maxRate = 200;
		for (AxisRates r : axes) maxRate = Math.max(maxRate, Rates.maxRate(p.rateType, r));
		maxRate = Math.ceil(maxRate / 200) * 200;
		graphFrame(g, gx, gy, w, gh);
		for (int i = 0; i < 3; i++) {
			int px = -1;
			int py = -1;
			for (int sx = 0; sx <= w; sx += 2) {
				double rate = Rates.rate(p.rateType, axes[i], sx / (double) w);
				int ny = gy + gh - (int) Math.round(rate / maxRate * gh);
				if (px >= 0) line(g, gx + px, py, gx + sx, ny, COLORS[i]);
				px = sx;
				py = ny;
			}
		}
		Gfx.text(g, font, String.format("%.0f", maxRate), gx + 2, gy + 2, 0xFF707070, false);
		int ly = gy + gh + 4;
		for (int i = 0; i < 3; i++) {
			String t = names[i] + " " + Math.round(Rates.maxRate(p.rateType, axes[i]));
			Gfx.text(g, font, t, gx + i * (w / 3), ly, COLORS[i], true);
		}

		int ty = ly + 18;
		Gfx.text(g, font, "Throttle curve", gx, ty, 0xFFFFD060, true);
		int tg = ty + 12;
		int th = Math.min(70, y + h - tg - 4);
		if (th > 20) {
			graphFrame(g, gx, tg, w, th);
			int px = -1;
			int py = -1;
			for (int sx = 0; sx <= w; sx += 2) {
				double out = ThrottleCurve.motorCommand(sx / (double) w, p);
				int ny = tg + th - (int) Math.round(out * th);
				if (px >= 0) line(g, gx + px, py, gx + sx, ny, 0xFFFFFFFF);
				px = sx;
				py = ny;
			}
		}
	}

	//? if >=26.1 {
	private static void graphFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*private static void graphFrame(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
		g.fill(x, y, x + w, y + h, 0xC0101010);
		Gfx.outline(g, x, y, w, h, 0xFF505050);
		for (int i = 1; i < 4; i++) {
			g.fill(x + w * i / 4, y, x + w * i / 4 + 1, y + h, 0x30FFFFFF);
			g.fill(x, y + h * i / 4, x + w, y + h * i / 4 + 1, 0x30FFFFFF);
		}
	}

	/** Thick-ish line made of small rects. */
	//? if >=26.1 {
	private static void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
	//?} else {
	/*private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
	*///?}
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
		for (int i = 0; i <= steps; i++) {
			int x = x0 + (steps == 0 ? 0 : (x1 - x0) * i / steps);
			int y = y0 + (steps == 0 ? 0 : (y1 - y0) * i / steps);
			g.fill(x, y, x + 1, y + 1, color);
		}
	}
}
