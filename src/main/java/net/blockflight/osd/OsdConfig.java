package net.blockflight.osd;

import java.util.EnumMap;
import java.util.Map;

/** OSD look and layout. Serialized by Gson to config/blockflight/osd.json. */
public final class OsdConfig {
	public enum TextStyle {
		SHADOW("Shadow"), OUTLINE("Outline"), PLAIN("Plain"), BOXED("Boxed");

		public final String displayName;

		TextStyle(String displayName) {
			this.displayName = displayName;
		}
	}

	public enum CrosshairStyle {
		BETAFLIGHT("Betaflight -+-"), CROSS("Cross"), DOT("Dot"), CIRCLE("Circle"), NONE("None");

		public final String displayName;

		CrosshairStyle(String displayName) {
			this.displayName = displayName;
		}
	}

	public enum HorizonStyle {
		OFF("Off"), LINE("Line"), DASHED("Dashed"), LADDER("Pitch ladder");

		public final String displayName;

		HorizonStyle(String displayName) {
			this.displayName = displayName;
		}
	}

	/** Named colors for the settings screen (RGB). */
	public enum ColorPreset {
		WHITE("White", 0xFFFFFF), GREEN("Green", 0x50FF50), CYAN("Cyan", 0x50E8FF), YELLOW("Yellow", 0xFFE040),
		ORANGE("Orange", 0xFF9A30), MAGENTA("Magenta", 0xFF60FF), RED("Red", 0xFF4A4A), CUSTOM("Custom", -1);

		public final String displayName;
		public final int rgb;

		ColorPreset(String displayName, int rgb) {
			this.displayName = displayName;
			this.rgb = rgb;
		}

		public static ColorPreset of(int rgb) {
			for (ColorPreset p : values()) {
				if (p.rgb == (rgb & 0xFFFFFF)) return p;
			}
			return CUSTOM;
		}
	}

	public int version = 1;
	public boolean enabled = true;
	/** Main OSD color, RGB. */
	public int color = 0xFFFFFF;
	/** Color for warnings like CRASH / FAILSAFE, RGB. */
	public int warningColor = 0xFF4A4A;
	public double opacity = 1.0;
	public double scale = 1.0;
	public TextStyle textStyle = TextStyle.SHADOW;
	public CrosshairStyle crosshair = CrosshairStyle.BETAFLIGHT;
	public HorizonStyle horizon = HorizonStyle.OFF;
	/** Betaflight-style short bars left and right of center that frame the horizon. */
	public boolean horizonSidebars = false;
	public boolean blinkWarnings = true;
	/** Analog video static strength, 0 = never. */
	public double staticStrength = 1.0;
	public boolean metric = true;
	/** Battery element: average cell voltage ("3.85V") instead of the whole pack ("23.1V"). */
	public boolean perCellVoltage = false;
	public Map<OsdElement, Placement> elements = defaultElements();

	public static Map<OsdElement, Placement> defaultElements() {
		Map<OsdElement, Placement> m = new EnumMap<>(OsdElement.class);
		for (OsdElement e : OsdElement.values()) {
			m.put(e, e.defaultPlacement());
		}
		return m;
	}

	public Placement placement(OsdElement e) {
		Placement p = elements.get(e);
		if (p == null) {
			p = e.defaultPlacement();
			elements.put(e, p);
		}
		return p;
	}

	public void resetLayout() {
		elements = defaultElements();
	}

	/** Builds a config from the pre-0.2 flags that lived in client.json. */
	public static OsdConfig fromLegacy(boolean showOsd, boolean showSticks, boolean showHorizon, boolean videoStatic, boolean metric) {
		OsdConfig c = new OsdConfig();
		c.enabled = showOsd;
		c.placement(OsdElement.STICKS).enabled = showSticks;
		c.horizon = showHorizon ? HorizonStyle.DASHED : HorizonStyle.OFF;
		c.staticStrength = videoStatic ? 1.0 : 0.0;
		c.metric = metric;
		return c;
	}

	/** Repairs values from a hand-edited or older file. */
	public OsdConfig sanitize() {
		color &= 0xFFFFFF;
		warningColor &= 0xFFFFFF;
		opacity = clamp(Double.isFinite(opacity) ? opacity : 1, 0.2, 1);
		scale = clamp(Double.isFinite(scale) ? scale : 1, 0.5, 2.5);
		staticStrength = clamp(Double.isFinite(staticStrength) ? staticStrength : 1, 0, 1);
		if (textStyle == null) textStyle = TextStyle.SHADOW;
		if (crosshair == null) crosshair = CrosshairStyle.BETAFLIGHT;
		if (horizon == null) horizon = HorizonStyle.OFF;
		Map<OsdElement, Placement> fixed = new EnumMap<>(OsdElement.class);
		for (OsdElement e : OsdElement.values()) {
			Placement p = elements == null ? null : elements.get(e);
			fixed.put(e, p == null ? e.defaultPlacement() : p.clamp());
		}
		elements = fixed;
		return this;
	}

	/** ARGB for an RGB color at the configured opacity. */
	public int argb(int rgb) {
		int a = (int) Math.round(clamp(opacity, 0, 1) * 255);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}
}
