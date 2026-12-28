package net.blockflight.betaflight;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.osd.OsdRoom;
import net.blockflight.osd.Placement;
import net.blockflight.physics.AxisRates;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.RateType;
import net.blockflight.physics.Rates;
import org.jspecify.annotations.Nullable;

/**
 * How a real quad is set up, read from the text that Betaflight's CLI prints for {@code diff all} or {@code dump}: its rates, throttle curve and OSD layout. And the way
 * back, a profile's rates as CLI lines ({@link #rates}).
 *
 * <p>A {@code diff} leaves out whatever is at its default, so the defaults have to be known. They have changed once that matters here: with 4.3, from Betaflight rates to
 * Actual rates.
 */
public final class CliDump {
	private static final Pattern HEADER = Pattern.compile("#\\s*(\\S+) / .*?\\s(\\d+)\\.(\\d+)(?:\\.(\\d+))?\\S*\\s.*MSP API.*");
	/** INAV starts its text in another way. */
	private static final Pattern INAV = Pattern.compile("#\\s*INAV\\s*/.*", Pattern.CASE_INSENSITIVE);
	private static final Pattern NAME = Pattern.compile("#\\s*name:\\s*(.+)");
	private static final Pattern SET = Pattern.compile("set\\s+(\\w+)\\s*=\\s*(.*)", Pattern.CASE_INSENSITIVE);
	private static final Pattern PROFILE = Pattern.compile("(rate)?profile\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern VTX_BAND = Pattern.compile("vtxtable\\s+band\\s+(\\d+)\\s+\\S+\\s+(\\S)\\s.*", Pattern.CASE_INSENSITIVE);
	private static final String[] AXES = {"roll", "pitch", "yaw"};
	/** What the settings of a rate profile are called. */
	private static final Pattern RATE_SETTING = Pattern.compile("(roll|pitch|yaw)_(rc_rate|expo|srate|rate_limit)|rates_type|quickrates_rc_expo|thr_(mid|expo|hover)"
		+ "|throttle_limit_(type|percent)|rateprofile_name");
	/** The ones of a PID profile that we take. */
	private static final Pattern PID_SETTING = Pattern.compile("angle_limit|level_limit");
	/** Highest rate Betaflight lets through, and its default for each axis' limit. */
	private static final int NO_RATE_LIMIT = 1998;
	/** The OSD's grid on an analog picture, and on a digital one if the text doesn't say. */
	private static final int COLUMNS = 30;
	private static final int ROWS = 16;
	private static final int NTSC_ROWS = 13;
	private static final int HD_COLUMNS = 53;
	private static final int HD_ROWS = 20;

	/**
	 * What's in the place of our OSD elements on the quad.
	 *
	 * @param settings the element's names there, the one to be preferred first
	 * @param width how many characters it usually is
	 */
	private record Slot(OsdElement element, int width, String... settings) {
	}

	private static final List<Slot> SLOTS = List.of(
		new Slot(OsdElement.FLIGHT_MODE, 4, "flymode"),
		new Slot(OsdElement.PROFILE_NAME, 8, "craft_name"),
		new Slot(OsdElement.ARM_STATUS, 8, "disarmed"),
		new Slot(OsdElement.WARNINGS, 12, "warnings"),
		new Slot(OsdElement.HEADING, 9, "compass_bar"),
		new Slot(OsdElement.LINK_QUALITY, 5, "link_quality", "rssi"),
		new Slot(OsdElement.VERTICAL_SPEED, 5, "nvario"),
		new Slot(OsdElement.SPEED, 5, "gps_speed"),
		new Slot(OsdElement.THROTTLE, 4, "throttle"),
		new Slot(OsdElement.HOME, 1, "home_dir", "home_dist"),
		new Slot(OsdElement.ALTITUDE, 6, "altitude"),
		new Slot(OsdElement.TIMER, 6, "tim_2", "tim_1"),
		new Slot(OsdElement.BATTERY, 6, "vbat", "avg_cell_voltage"),
		new Slot(OsdElement.MAH_DRAWN, 5, "mah_drawn"),
		new Slot(OsdElement.CURRENT, 7, "current"),
		new Slot(OsdElement.VIDEO_CHANNEL, 6, "vtx_channel"));
	/** The elements that Betaflight doesn't have. They make room for the others. */
	private static final Set<OsdElement> OURS = EnumSet.allOf(OsdElement.class);

	static {
		SLOTS.forEach(s -> OURS.remove(s.element));
		OURS.remove(OsdElement.STICKS);
	}

	/** We have these too, but they aren't text that goes to a place. */
	private static final List<String> NOT_TEXT = List.of("crosshairs", "ah", "ah_sbar", "stick_overlay_left", "stick_overlay_right");

	private String firmware = "";
	private int major;
	private int minor;
	private String version = "";
	private String craftName = "";
	private boolean understood;
	private final Map<String, String> master = new HashMap<>();
	private final TreeMap<Integer, Map<String, String>> rateProfiles = new TreeMap<>();
	private final Map<Integer, Map<String, String>> pidProfiles = new HashMap<>();
	private int rateProfile;
	private int pidProfile;
	private final Map<Integer, Character> videoBands = new HashMap<>();

	private CliDump() {
	}

	/** Reads what somebody has copied out of the CLI: all of it, or a part. */
	public static CliDump parse(String text) {
		CliDump d = new CliDump();
		text.lines().map(String::strip).forEach(d::line);
		if (d.craftName.isEmpty()) {
			d.craftName = d.master.getOrDefault("craft_name", d.master.getOrDefault("name", ""));
		}
		if (d.craftName.equals("-")) d.craftName = "";
		return d;
	}

	private void line(String line) {
		if (line.startsWith("#")) {
			Matcher header = HEADER.matcher(line);
			Matcher name = NAME.matcher(line);
			if (header.matches()) {
				firmware = header.group(1);
				major = number(header.group(2), 0);
				minor = number(header.group(3), 0);
				version = header.group(2) + "." + header.group(3) + (header.group(4) != null ? "." + header.group(4) : "");
				understood = true;
			} else if (INAV.matcher(line).matches()) {
				firmware = "INAV";
				understood = true;
			} else if (name.matches()) {
				craftName = name.group(1).strip();
			}
			return;
		}
		Matcher set = SET.matcher(line);
		if (set.matches()) {
			String name = set.group(1).toLowerCase(Locale.ROOT);
			settingsOf(name).put(name, set.group(2).strip());
			understood = true;
			return;
		}
		Matcher profile = PROFILE.matcher(line);
		if (profile.matches()) {
			// The CLI prints the settings of each one after its number, and at the end once more the number of the one in use.
			if (profile.group(1) != null) {
				rateProfile = number(profile.group(2), 0);
				rateProfiles.computeIfAbsent(rateProfile, n -> new HashMap<>());
			} else {
				pidProfile = number(profile.group(2), 0);
			}
			understood = true;
			return;
		}
		Matcher band = VTX_BAND.matcher(line);
		if (band.matches()) {
			videoBands.put(number(band.group(1), 0), Character.toUpperCase(band.group(2).charAt(0)));
		}
	}

	private Map<String, String> settingsOf(String name) {
		if (RATE_SETTING.matcher(name).matches()) return rateProfiles.computeIfAbsent(rateProfile, n -> new HashMap<>());
		if (PID_SETTING.matcher(name).matches()) return pidProfiles.computeIfAbsent(pidProfile, n -> new HashMap<>());
		return master;
	}

	// ------------------------------------------------------------------ what it is

	/** Why nothing can be taken from this text, or null if something can. */
	public @Nullable String problem() {
		if (!understood) {
			return "This isn't what Betaflight's CLI prints for \"diff all\" or \"dump\".";
		}
		if (!firmware.isEmpty() && !firmware.equalsIgnoreCase("Betaflight")) {
			return "This is from " + firmware + ". Only Betaflight's settings can be read.";
		}
		if (!version.isEmpty() && major < 4) {
			return "This is from Betaflight " + version + ". Only 4.0 and newer can be read.";
		}
		return null;
	}

	/** "4.5.2", or "" if the text doesn't say. */
	public String version() {
		return version;
	}

	/** What the pilot calls the quad, or "". */
	public String craftName() {
		return craftName;
	}

	private boolean atLeast(int major, int minor) {
		// Without the first lines it's most likely a recent one.
		return version.isEmpty() || this.major > major || this.major == major && this.minor >= minor;
	}

	// ------------------------------------------------------------------ rates and throttle

	/** The numbers of its rate profiles, from 0. At least one. */
	public List<Integer> rateProfiles() {
		return rateProfiles.isEmpty() ? List.of(0) : List.copyOf(rateProfiles.keySet());
	}

	/** The rate profile that was in use. */
	public int activeRateProfile() {
		return rateProfiles().contains(rateProfile) ? rateProfile : rateProfiles().get(0);
	}

	/** What the pilot calls that rate profile, or "". */
	public String rateProfileName(int profile) {
		String name = rate(profile).getOrDefault("rateprofile_name", "");
		return name.equals("-") ? "" : name;
	}

	private Map<String, String> rate(int profile) {
		return rateProfiles.getOrDefault(profile, Map.of());
	}

	private RateType rateType(int profile) {
		String name = rate(profile).get("rates_type");
		for (RateType t : RateType.values()) {
			if (t.name().equalsIgnoreCase(name)) return t;
		}
		return atLeast(4, 3) ? RateType.ACTUAL : RateType.BETAFLIGHT;
	}

	private AxisRates rates(int profile, String axis) {
		boolean actual = atLeast(4, 3);
		int rc = number(rate(profile).get(axis + "_rc_rate"), actual ? 7 : 100, 1, 255);
		int rate = number(rate(profile).get(axis + "_srate"), actual ? 67 : 70, 0, 255);
		int expo = number(rate(profile).get(axis + "_expo"), 0, 0, 100);
		RateType t = rateType(profile);
		return new AxisRates(t.degreesA ? rc * 10 : rc / 100.0, t.degreesB ? rate * 10 : rate / 100.0, expo / 100.0);
	}

	/** Puts a rate profile into {@code p}, with the throttle curve, the angle limit and how fast the motors idle. The rest of {@code p} stays. */
	public void applyRates(DroneProfile p, int profile) {
		Map<String, String> r = rate(profile);
		p.rateType = rateType(profile);
		p.rollRates = rates(profile, "roll");
		p.pitchRates = rates(profile, "pitch");
		p.yawRates = rates(profile, "yaw");
		p.throttleMid = number(r.get("thr_mid"), 50, 0, 100) / 100.0;
		p.throttleExpo = number(r.get("thr_expo"), 0, 0, 100) / 100.0;
		// 2025.12 has another curve. Without the first lines, the setting that only that one has gives it away.
		boolean newer = version.isEmpty() ? r.containsKey("thr_hover") : atLeast(2025, 12);
		p.throttleHover = newer ? number(r.get("thr_hover"), 50, 0, 100) / 100.0 : -1;
		p.throttleLimit = "SCALE".equalsIgnoreCase(r.get("throttle_limit_type")) ? number(r.get("throttle_limit_percent"), 100, 25, 100) / 100.0 : 1;
		Map<String, String> pid = pidProfiles.getOrDefault(pidProfile, Map.of());
		p.maxAngle = number(pid.getOrDefault("angle_limit", pid.get("level_limit")), atLeast(4, 5) ? 60 : 55, 10, 85);
		p.idleThrottle = number(master.getOrDefault("motor_idle", master.get("dshot_idle_value")), 550, 0, 2000) / 10000.0;
		p.sanitize();
	}

	// ------------------------------------------------------------------ OSD

	/** Whether there's an OSD layout in it: a text without a single element's place is from a quad that has none, or only a part of a dump. */
	public boolean hasOsd() {
		return master.keySet().stream().anyMatch(s -> s.startsWith("osd_") && s.endsWith("_pos"));
	}

	/** An element's place as Betaflight stores it, or null if it's not shown in the OSD profile that is in use. */
	private @Nullable Integer shown(String element) {
		int place = number(master.get("osd_" + element + "_pos"), 0);
		int profile = Math.max(1, Math.min(3, number(master.get("osd_profile"), 1)));
		return (place & 1 << 10 + profile) != 0 ? place : null;
	}

	/** The column: five bits, and a sixth for the wide grids of digital systems. */
	private static int column(int place) {
		return place & 31 | (place >> 10 & 1) << 5;
	}

	private static int row(int place) {
		return place >> 5 & 31;
	}

	private List<String> shownElements() {
		return master.keySet().stream().filter(s -> s.startsWith("osd_") && s.endsWith("_pos")).map(s -> s.substring(4, s.length() - 4))
			.filter(e -> shown(e) != null).sorted().toList();
	}

	/** Whether the layout is for the finer grid of a digital system. A diff only says so if that isn't the default of its firmware, but then something is usually out there. */
	public boolean osdIsHd() {
		return "HD".equalsIgnoreCase(master.get("vcd_video_system")) || number(master.get("osd_canvas_width"), 0) > COLUMNS
			|| shownElements().stream().map(this::shown).anyMatch(p -> column(p) >= COLUMNS || row(p) >= ROWS);
	}

	/** How many of the elements that are shown on the quad are taken over. */
	public int osdElements() {
		return (int) shownElements().stream().filter(this::taken).count();
	}

	/** Whether we take an element that's shown on the quad. Where we have one for several of theirs, that's the first one that is shown. */
	private boolean taken(String element) {
		if (NOT_TEXT.contains(element) || element.equals("home_dist")) return true; // (our home arrow has the distance beside it)
		for (Slot slot : SLOTS) {
			for (String s : slot.settings) {
				if (shown(s) != null) {
					if (s.equals(element)) return true;
					break;
				}
			}
		}
		return false;
	}

	/** Puts the quad's layout into {@code c}. The elements that Betaflight doesn't have (range, payload, props...) only make room, and colours and sizes stay as they are. */
	public void applyOsd(OsdConfig c) {
		boolean hd = osdIsHd();
		double columns = Math.max(1, number(master.get("osd_canvas_width"), hd ? HD_COLUMNS : COLUMNS));
		double rows = Math.max(1, number(master.get("osd_canvas_height"), hd ? HD_ROWS : "NTSC".equalsIgnoreCase(master.get("vcd_video_system")) ? NTSC_ROWS : ROWS));
		for (Slot slot : SLOTS) {
			Placement to = c.placement(slot.element);
			Integer place = null;
			for (int i = 0; i < slot.settings.length && place == null; i++) {
				place = shown(slot.settings[i]);
			}
			// The warnings also say why the drone doesn't arm. Without them you'd have to guess, so they stay in any case.
			to.enabled = place != null || slot.element == OsdElement.WARNINGS;
			if (place != null) {
				double anchor = switch (slot.element.align) {
					case LEFT -> 0;
					case CENTER -> slot.width / 2.0;
					case RIGHT -> slot.width;
				};
				put(to, (column(place) + anchor) / columns, row(place) / rows, rows);
			}
		}
		Integer left = shown("stick_overlay_left");
		Integer right = shown("stick_overlay_right");
		Placement sticks = c.placement(OsdElement.STICKS);
		sticks.enabled = left != null || right != null;
		if (left != null && right != null) {
			// Ours are always side by side: in the middle between where they are on the quad. Each is seven characters wide.
			put(sticks, ((column(left) + column(right)) / 2.0 + 3.5) / columns, (row(left) + row(right)) / 2.0 / rows, rows);
		}
		c.perCellVoltage = shown("vbat") == null && shown("avg_cell_voltage") != null;
		boolean crosshair = shown("crosshairs") != null;
		if (crosshair != (c.crosshair != OsdConfig.CrosshairStyle.NONE)) {
			c.crosshair = crosshair ? OsdConfig.CrosshairStyle.BETAFLIGHT : OsdConfig.CrosshairStyle.NONE;
		}
		boolean horizon = shown("ah") != null;
		if (horizon != (c.horizon != OsdConfig.HorizonStyle.OFF)) {
			c.horizon = horizon ? OsdConfig.HorizonStyle.LINE : OsdConfig.HorizonStyle.OFF;
		}
		c.horizonSidebars = shown("ah_sbar") != null;
		c.metric = "METRIC".equalsIgnoreCase(master.getOrDefault("osd_units", "METRIC"));
		OsdRoom.stepAside(c, OURS);
		c.sanitize();
	}

	/** Our text is lower than a row of the grid, so it goes in the middle of it; and it keeps a little away from the picture's edges. */
	private static void put(Placement to, double x, double y, double rows) {
		to.x = 0.01 + 0.98 * Math.max(0, Math.min(1, x));
		to.y = Math.max(0, Math.min(0.96, y + 0.5 / rows - 0.017));
	}

	// ------------------------------------------------------------------ video channel

	/** Its video channel, 0..7 for R1..R8, or -1: it has none, or not on the race band. */
	public int videoChannel() {
		int band = number(master.get("vtx_band"), 0);
		int channel = number(master.get("vtx_channel"), 0);
		// The bands can be in any order in the quad's table. Without one, the race band is the fifth.
		boolean race = videoBands.isEmpty() ? band == 5 : videoBands.getOrDefault(band, ' ') == 'R';
		return race && channel >= 1 && channel <= 8 ? channel - 1 : -1;
	}

	// ------------------------------------------------------------------ what we can't take

	/** What is set on the quad and isn't taken over, in words. */
	public List<String> leftOut(int profile) {
		List<String> out = new ArrayList<>();
		Map<String, String> r = rate(profile);
		if ("CLIP".equalsIgnoreCase(r.get("throttle_limit_type"))) {
			out.add("throttle limit CLIP " + number(r.get("throttle_limit_percent"), 100) + "% (only SCALE)");
		}
		if (rateType(profile) == RateType.QUICK && "ON".equalsIgnoreCase(r.get("quickrates_rc_expo"))) {
			out.add("quickrates_rc_expo");
		}
		for (String axis : AXES) {
			int limit = number(r.get(axis + "_rate_limit"), NO_RATE_LIMIT);
			if (limit < NO_RATE_LIMIT) out.add(axis + " rate limit " + limit);
		}
		if (number(master.get("dyn_idle_min_rpm"), 0) > 0) {
			out.add("dynamic idle");
		}
		List<String> osd = shownElements().stream().filter(e -> !taken(e)).map(e -> e.replace('_', ' ')).toList();
		if (!osd.isEmpty()) {
			out.add("OSD: " + String.join(", ", osd));
		}
		out.add("PIDs, filters, modes");
		return out;
	}

	// ------------------------------------------------------------------ the way back

	/** The rates and the throttle curve of a profile as lines for Betaflight's CLI. They change the rate profile that's selected there, and nothing else. */
	public static String rates(DroneProfile p) {
		StringBuilder s = new StringBuilder();
		s.append("# Rates and throttle of ").append(p.name.replaceAll("\\s+", " ")).append(", from Blockflight\n");
		set(s, "rates_type", p.rateType.name());
		AxisRates[] axes = {p.rollRates, p.pitchRates, p.yawRates};
		RateType t = p.rateType;
		for (int i = 0; i < 3; i++) {
			set(s, AXES[i] + "_rc_rate", whole(axes[i].a / (t.degreesA ? 10 : 0.01), 1, t.degreesA ? 200 : 255));
			set(s, AXES[i] + "_expo", whole(axes[i].c * 100, 0, 100));
			set(s, AXES[i] + "_srate", whole(axes[i].b / (t.degreesB ? 10 : 0.01), 0, t.degreesB ? 200 : t == RateType.KISS ? 99 : t == RateType.RACEFLIGHT ? 255 : 100));
		}
		set(s, "thr_mid", whole(p.throttleMid * 100, 0, 100));
		if (p.throttleHover >= 0) set(s, "thr_hover", whole(p.throttleHover * 100, 0, 100));
		set(s, "thr_expo", whole(p.throttleExpo * 100, 0, 100));
		int limit = whole(p.throttleLimit * 100, 25, 100);
		set(s, "throttle_limit_type", limit < 100 ? "SCALE" : "OFF");
		set(s, "throttle_limit_percent", limit);
		s.append("# Check it, then type: save\n");
		return s.toString();
	}

	/** The fastest an axis turns with this profile, deg/s. */
	public static int fastest(DroneProfile p, AxisRates axis) {
		return (int) Math.round(Rates.maxRate(p.rateType, axis));
	}

	private static void set(StringBuilder s, String name, Object value) {
		s.append("set ").append(name).append(" = ").append(value).append('\n');
	}

	private static int whole(double v, int min, int max) {
		return (int) Math.max(min, Math.min(max, Math.round(v)));
	}

	private static int number(@Nullable String s, int otherwise, int min, int max) {
		return Math.max(min, Math.min(max, number(s, otherwise)));
	}

	private static int number(@Nullable String s, int otherwise) {
		if (s == null) return otherwise;
		try {
			return Integer.parseInt(s.strip());
		} catch (NumberFormatException e) {
			return otherwise;
		}
	}
}
