package net.blockflight.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.render.OsdData;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** OSD look: colors, text style, crosshair, horizon, static; with a live preview on the right. */
public class OsdSettingsScreen extends SettingsScreen {
	public OsdSettingsScreen(@Nullable Screen parent) {
		super(Component.literal("OSD"), parent, null, OsdStore::save, 170);
		setFactory(this::settings);
	}

	private List<Setting> settings() {
		OsdConfig c = OsdStore.get();
		List<Setting> s = new ArrayList<>();
		//? if >=26.1 {
		s.add(new Setting.Button("Edit layout (drag & drop)...", () -> minecraft.gui.setScreen(new OsdEditorScreen(this))));
		//?} else {
		/*s.add(new Setting.Button("Edit layout (drag & drop)...", () -> minecraft.setScreen(new OsdEditorScreen(this))));
		*///?}
		s.add(new Setting.Toggle("Show OSD", () -> c.enabled, v -> c.enabled = v));
		s.add(new Setting.Header("Colors"));
		color(s, "Color", () -> c.color, v -> c.color = v);
		color(s, "Warning color", () -> c.warningColor, v -> c.warningColor = v);
		s.add(new Setting.Number("Opacity", () -> c.opacity, v -> c.opacity = v, 0.2, 1, 0.05, "%.2f"));
		s.add(new Setting.Header("Text"));
		s.add(new Setting.Choice<>("Text style", List.of(OsdConfig.TextStyle.values()), () -> c.textStyle, v -> c.textStyle = v,
			v -> v.displayName, false));
		s.add(new Setting.Number("Size", () -> c.scale, v -> c.scale = v, 0.5, 2.5, 0.05, "%.2fx"));
		s.add(new Setting.Toggle("Blink warnings", () -> c.blinkWarnings, v -> c.blinkWarnings = v));
		s.add(new Setting.Toggle("Metric units", () -> c.metric, v -> c.metric = v));
		s.add(new Setting.Header("Center"));
		s.add(new Setting.Choice<>("Crosshair", List.of(OsdConfig.CrosshairStyle.values()), () -> c.crosshair, v -> c.crosshair = v,
			v -> v.displayName, false));
		s.add(new Setting.Choice<>("Horizon line", List.of(OsdConfig.HorizonStyle.values()), () -> c.horizon, v -> c.horizon = v,
			v -> v.displayName, false));
		s.add(new Setting.Toggle("Horizon sidebars", () -> c.horizonSidebars, v -> c.horizonSidebars = v));
		s.add(new Setting.Header("Video"));
		s.add(new Setting.Number("Analog static", () -> c.staticStrength, v -> c.staticStrength = v, 0, 1, 0.05, "%.2f",
			"How much static appears as the video signal weakens. 0 = always clear."));
		return s;
	}

	/** Preset picker; "Custom" reveals R/G/B sliders. */
	private void color(List<Setting> s, String label, IntSupplier get, IntConsumer set) {
		s.add(new Setting.Choice<>(label, List.of(OsdConfig.ColorPreset.values()), () -> OsdConfig.ColorPreset.of(get.getAsInt()), p -> {
			if (p == OsdConfig.ColorPreset.CUSTOM) {
				// Nudge off the preset so the sliders appear, keeping the color.
				int v = get.getAsInt();
				set.accept((v & 0xFFFF00) | ((v & 0xFF) == 0xFF ? 0xFE : (v & 0xFF) + 1));
			} else {
				set.accept(p.rgb);
			}
		}, p -> p.displayName, true));
		if (OsdConfig.ColorPreset.of(get.getAsInt()) == OsdConfig.ColorPreset.CUSTOM) {
			channel(s, label + " red", 16, get, set);
			channel(s, label + " green", 8, get, set);
			channel(s, label + " blue", 0, get, set);
		}
	}

	private static void channel(List<Setting> s, String label, int shift, IntSupplier get, IntConsumer set) {
		s.add(new Setting.Number(label, () -> (get.getAsInt() >> shift) & 0xFF,
			v -> set.accept((get.getAsInt() & ~(0xFF << shift)) | (((int) Math.round(v) & 0xFF) << shift)), 0, 255, 1, "%.0f"));
	}

	@Override
	//? if >=26.1 {
	protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
		OsdConfig c = OsdStore.get();
		int ph = Math.min(h, w * 9 / 16 + 10);
		//? if >=26.1 {
		g.text(font, "Preview", x, y, 0xFFFFD060, true);
		//?} else {
		/*g.drawString(font, "Preview", x, y, 0xFFFFD060, true);
		*///?}
		int py = y + 12;
		int pw = w;
		int pH = ph - 12;
		g.fill(x, py, x + pw, py + pH, 0xFF3A4A5A);
		g.fill(x, py + pH / 2 + 6, x + pw, py + pH, 0xFF3D5A2E);
		//? if >=26.1 {
		g.outline(x, py, pw, pH, 0xFF606060);
		//?} else {
		/*g.renderOutline(x, py, pw, pH, 0xFF606060);
		*///?}
		OsdData d = OsdData.sample();
		g.enableScissor(x, py, x + pw, py + pH);
		g.pose().pushMatrix();
		g.pose().translate(x, py);
		OsdRenderer.drawCrosshair(g, c, pw / 2, pH / 2);
		OsdRenderer.drawHorizon(g, c, d, pw, pH);
		for (OsdElement e : new OsdElement[] {OsdElement.FLIGHT_MODE, OsdElement.LINK_QUALITY, OsdElement.WARNINGS, OsdElement.SPEED, OsdElement.ALTITUDE}) {
			OsdRenderer.drawElement(g, c, d, e, pw, pH, true, false);
		}
		g.pose().popMatrix();
		g.disableScissor();
	}
}
