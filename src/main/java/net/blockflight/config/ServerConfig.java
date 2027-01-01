package net.blockflight.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import net.blockflight.platform.Platform;
import net.blockflight.Blockflight;
import net.blockflight.ai.Accuracy;
import net.blockflight.physics.FrameSpec;
import net.blockflight.physics.FrameSpecs;
import net.blockflight.physics.RfMaterial;
import org.jspecify.annotations.Nullable;

/** Server rules, in config/blockflight-server.json. */
public final class ServerConfig {
	public enum QuickDeploy { CREATIVE_ONLY, ALWAYS, NEVER }

	/** See {@link #freecamCheck}. */
	public enum FreecamRule { OFF, WARN, KICK }

	/** To be bumped when a default or a setting changes in a way that existing files should pick up. */
	static final int CURRENT_VERSION = 6;
	/** The Creative Warhead's strongest blast; also the highest cap. */
	public static final float MAX_EXPLOSION_POWER = 500.0F;
	public static final int MAX_WIND_PERCENT = 200;
	public static final int MIN_FIBER = 50;
	public static final int MAX_FIBER = 5000;
	public static final int MAX_FIBER_MINUTES = 120;
	/** The brightest flashlight (a light block's highest level). */
	public static final int MAX_LIGHT_LEVEL = 15;
	/** Largest jammer radius / handheld jammer range (blocks). */
	public static final int MAX_JAMMER_RANGE = 256;
	/** Largest radar range (blocks). */
	public static final int MAX_RADAR_RANGE = 512;
	public static final int MAX_RADAR_HEIGHT = 64;
	/** As far as a Scout Component can find somebody (blocks). */
	public static final int MAX_SCOUT_RANGE = 256;
	public static final float MAX_RADAR_DELAY = 30;
	/** Largest range of a Direction Finder (blocks). */
	public static final int MAX_FINDER_RANGE = 512;
	/** Largest range of a Drone Interceptor (blocks), and the longest it can wait before it shoots (seconds). */
	public static final int MAX_INTERCEPTOR_RANGE = 512;
	public static final float MAX_INTERCEPTOR_DELAY = 30;
	/** Slowest and fastest missile of a Drone Interceptor (km/h). */
	public static final int MIN_INTERCEPTOR_SPEED = 50;
	public static final int MAX_INTERCEPTOR_SPEED = 1000;
	private static final int DEFAULT_INTERCEPTOR_RANGE = 160;
	private static final float DEFAULT_INTERCEPTOR_DELAY = 2;
	private static final int DEFAULT_INTERCEPTOR_SPEED = 180;
	private static final Gson COMPACT = new Gson();
	private static ServerConfig instance = new ServerConfig();

	/** Format of the file. */
	public int configVersion = CURRENT_VERSION;

	/** Who may spawn/recall a drone and enter FPV with the quick-deploy key (no items needed). */
	public QuickDeploy quickDeploy = QuickDeploy.CREATIVE_ONLY;
	/** Survival pilots must wear FPV goggles to enter FPV. */
	public boolean requireGoggles = true;
	/** Survival pilots must carry a radio to fly. */
	public boolean requireRadio = true;
	/** Hard cap on control range in blocks (horizontal). 0 = limited only by the server view distance. */
	public int maxRangeBlocks = 0;
	/** Let players fly drones placed by someone else. */
	public boolean allowFlyingOthersDrones = false;
	/** Allow the client-only Freecam drone type. The players' games obey this; {@link #freecamCheck} asks them whether they do. */
	public boolean allowFreecam = true;
	/**
	 * The server asks every player's game, on join and every few seconds, whether its Freecam is off ({@code FreecamCheck}). This is what happens to a player
	 * whose game says it's on, or doesn't answer, where {@link #allowFreecam} is false. WARN: they're told, and so are the operators. KICK: they're
	 * disconnected and told why (never the host of a singleplayer or LAN world). OFF: nobody is asked at all.
	 */
	public FreecamRule freecamCheck = FreecamRule.WARN;
	/**
	 * Real drones fly under the same conditions for everyone: the video signal fades with distance and blocks and gets snowy, the wind blows, and it's dark at
	 * night, whatever the pilots have set for that in their own menus. The players' games obey this from 0.10.0 on. Freecams go by the players' settings.
	 */
	public boolean fairPlay = true;
	/** How strong that wind is, 0..200 % of the usual one. 0 = calm. */
	public int windPercent = 100;
	/** Blocks a drone can fly on a new Fiber Spool. */
	public int fiberLength = 400;
	/**
	 * How long (minutes) a drone's fiber stays in the world after its last flight. It can be seen, followed to its pilot, and cut. 0 = there's nothing to see or to cut,
	 * as before 0.11.0.
	 */
	public int fiberStaysMinutes = 10;
	/**
	 * Strongest warhead allowed, for every type (HE, thermobaric, AP; kamikaze or dropped). A warhead is as strong as its
	 * TNT (2 per TNT, up to 16; creeper = 3, TNT = 4, charged creeper = 6; a Creative Warhead up to 500) but never
	 * stronger than this. 0 = no blasts. Clamped to 0..500. Big blasts can lag or freeze the server: lower it to limit
	 * the creative warhead. (The name is from before 0.6.0, kept so existing files still apply.)
	 */
	public float kamikazeMaxExplosionPower = MAX_EXPLOSION_POWER;
	/**
	 * Warheads change blocks: HE blasts dig a small crater and their fragments shatter glass, thermobaric waves blow out
	 * glass, doors and other blocks weaker than stone and light fires, AP charges hole walls and spall what's behind.
	 */
	public boolean kamikazeBreaksBlocks = true;
	/**
	 * Brightness (1..15) of the flashlight a pilot can switch on for their drone (vision "Flashlight"): up to three
	 * invisible light blocks where its camera looks. 0 = off on this server. (The name is from before 0.7.5, when it was
	 * one light at the drone, kept so existing files still apply.)
	 */
	public int droneLightLevel = MAX_LIGHT_LEVEL;
	/**
	 * Survival pilots' drones keep their battery charge and prop damage between flights: a flat pack needs a LiPo
	 * Battery swapped in, broken props need Spare Props. Off: every flight starts with a full pack and new props.
	 * Creative pilots always start fresh.
	 */
	public boolean persistentWear = true;
	/** Pilots may use GPS Rescue (the drone flies itself home on failsafe or on a switch). */
	public boolean allowGpsRescue = true;
	/** Players with goggles may watch other pilots' video (on the same channel). */
	public boolean allowSpectating = true;
	/** Drone Jammer blocks jam drones within this many blocks while powered (full jam inside half of it). 0 = off. */
	public int jammerRadius = 48;
	/** Handheld Jammers reach this far (blocks). 0 = off. */
	public int handheldJammerRange = 64;
	/** Half-angle (degrees) of the Handheld Jammer's cone. */
	public float handheldJammerAngle = 20;
	/**
	 * How far (blocks) a Drone Radar sees the biggest drone, the 10", with nothing in the way; smaller ones are seen
	 * less far (3" 55 %, 5" 71 %, 7" 84 %). 0 = radars are off.
	 */
	public int radarRange = 160;
	/** A radar only sees drones at least this many blocks above it. */
	public int radarMinHeight = 3;
	/** A drone has to stay in a radar's view for longer than this (seconds) before it's detected. */
	public float radarDelaySeconds = 1;
	/** A Handheld Radar sees the 10" this far (blocks), and the smaller ones less far, as above. 0 = they're off. */
	public int handheldRadarRange = 80;
	/** A drone with a Scout Component marks the enemies in its picture up to this far away (blocks). 0 = it marks nobody. */
	public int scoutRange = 64;
	/** Drone Interceptors shoot at drones this close to them (blocks) that their radar tracks. 0 = off. */
	public int interceptorRange = DEFAULT_INTERCEPTOR_RANGE;
	/** How long (seconds) a radar has to have tracked an enemy before an interceptor shoots at it. */
	public float interceptorDelaySeconds = DEFAULT_INTERCEPTOR_DELAY;
	/** How fast (km/h) a missile is: the farther away the drone, the longer from the shot until it blows up ({@link #interceptorTicks}). */
	public int interceptorSpeedKmh = DEFAULT_INTERCEPTOR_SPEED;
	/**
	 * How far (blocks) a Direction Finder hears a pilot's radio with nothing in the way. What's in between weakens it as it weakens a jammer. 0 = finders are off.
	 */
	public int finderRange = 200;
	/**
	 * Hostile ranged mobs (skeletons, pillagers, witches, blazes, ghasts...) shoot at piloted drones they can see, before
	 * their own target.
	 */
	public boolean mobsShootDrones = true;
	/**
	 * How well mobs aim at drones, 0..200 %. 100 = vanilla's spread with a perfect lead; 0 = 4x the spread and no lead;
	 * 200 = no spread. See {@link net.blockflight.ai.Accuracy}.
	 */
	public int mobAccuracyPercent = 100;
	/**
	 * How likely (0..100 %) it is every ten minutes of a day that a pillager crew with drones sets up near one of the players. Never before the third day, on
	 * Peaceful, or where Minecraft's own patrols are switched off. 0 = none come by themselves.
	 */
	public int enemyCrewPercent = 25;
	/** Their armed drones fly to where their scout has seen a player. Off: they only scout, and send their guards. */
	public boolean enemyKamikazes = true;
	/**
	 * How much of a 400 mW VTX's video signal one block of water between the pilot and the drone takes, 0..100 %
	 * (better VTXs lose less). 50 = realistic: 5.8 GHz dies in about 30 cm of water, so two blocks end the picture.
	 */
	public int waterSignalLossPercent = RfMaterial.DEFAULT_WATER_LOSS_PERCENT;
	/**
	 * The hardware of each frame size, keyed by frame id ("3in", "5in", "7in", "10in"): weight, motors, drag, size,
	 * crash behaviour, the LiPo, props and the payload limit. Every drone entity of that size flies it, with the pilot's
	 * own rates, throttle and camera. A frame or value left out keeps its default (see Frame / Presets). Null only in
	 * rules from a server older than 0.6.1 (the Server Rules screen hides the frames then).
	 */
	public @Nullable Map<String, FrameSpec> frames = FrameSpecs.defaults();

	public static ServerConfig get() {
		return instance;
	}

	private static Path path() {
		return Platform.configDir().resolve("blockflight-server.json");
	}

	public static void load() {
		Path path = path();
		try {
			if (Files.exists(path)) {
				ServerConfig loaded = parse(Files.readString(path));
				if (loaded != null) {
					instance = loaded;
				}
			}
			FrameSpecs.set(instance.frames);
			Json.write(path, instance);
		} catch (IOException | RuntimeException e) {
			Blockflight.LOGGER.warn("Could not read {}, using defaults", path, e);
			keep(path);
		}
	}

	/** Copies a file that can't be read: rules that are changed in the game are saved over it. */
	private static void keep(Path path) {
		try {
			Files.copy(path, Json.broken(path), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not copy {}", path, e);
		}
	}

	/** The rules as compact JSON (for the Server Rules screen). */
	public String toJson() {
		return COMPACT.toJson(this);
	}

	/**
	 * Replaces the rules with these (sanitized, from the Server Rules screen) and writes the file. Returns false if the
	 * JSON couldn't be read; nothing changes then.
	 */
	public static boolean replaceAndSave(String json) {
		ServerConfig cfg;
		try {
			// A client older than 0.6.1 sends no frames: keep the ones we have.
			cfg = parse(json, instance.frames);
			if (cfg != null) keepUnknownRules(cfg, JsonParser.parseString(json).getAsJsonObject(), instance);
		} catch (RuntimeException e) {
			return false;
		}
		if (cfg == null) {
			return false;
		}
		instance = cfg;
		FrameSpecs.set(cfg.frames);
		Json.write(path(), instance);
		return true;
	}

	/** Rules that an older client doesn't know, and so left out of what it sent, stay as they are. */
	static void keepUnknownRules(ServerConfig cfg, JsonObject sent, ServerConfig now) {
		if (!sent.has("freecamCheck")) cfg.freecamCheck = now.freecamCheck; // since 0.9.4
		if (!sent.has("fairPlay")) cfg.fairPlay = now.fairPlay; // since 0.10.0
		if (!sent.has("windPercent")) cfg.windPercent = now.windPercent;
		if (!sent.has("fiberLength")) cfg.fiberLength = now.fiberLength;
		if (!sent.has("finderRange")) cfg.finderRange = now.finderRange; // since 0.11.0
		if (!sent.has("fiberStaysMinutes")) cfg.fiberStaysMinutes = now.fiberStaysMinutes;
		if (!sent.has("enemyCrewPercent")) cfg.enemyCrewPercent = now.enemyCrewPercent;
		if (!sent.has("enemyKamikazes")) cfg.enemyKamikazes = now.enemyKamikazes;
		if (!sent.has("handheldRadarRange")) cfg.handheldRadarRange = now.handheldRadarRange; // since 0.12.0
		if (!sent.has("scoutRange")) cfg.scoutRange = now.scoutRange;
	}

	/** How long a Drone Interceptor's shot takes at a drone this far away (blocks), in ticks. */
	public int interceptorTicks(double distance) {
		return (int) Math.round(distance / (interceptorSpeedKmh / 3.6) * 20);
	}

	/** Reads a config file's contents, sanitized; null for an empty file. */
	static @Nullable ServerConfig parse(String json) {
		return parse(json, null);
	}

	/** {@link #parse(String)}, with {@code framesIfMissing} (or else the defaults) when the JSON has no "frames". */
	static @Nullable ServerConfig parse(String json, @Nullable Map<String, FrameSpec> framesIfMissing) {
		JsonElement tree = JsonParser.parseString(json);
		if (tree == null || tree.isJsonNull()) {
			return null;
		}
		// The frames are read on their own: each starts from its own frame's defaults, not FrameSpec's field values.
		JsonElement frames = null;
		if (tree.isJsonObject()) {
			JsonObject obj = tree.getAsJsonObject();
			frames = obj.remove("frames");
		}
		ServerConfig cfg = COMPACT.fromJson(tree, ServerConfig.class);
		if (cfg == null) {
			return null;
		}
		if (frames == null && framesIfMissing != null) {
			frames = COMPACT.toJsonTree(framesIfMissing);
		}
		cfg.frames = FrameSpecs.read(frames);
		if (cfg.quickDeploy == null) cfg.quickDeploy = QuickDeploy.CREATIVE_ONLY;
		if (cfg.freecamCheck == null) cfg.freecamCheck = FreecamRule.WARN;
		cfg.configVersion = CURRENT_VERSION;
		cfg.kamikazeMaxExplosionPower = Float.isFinite(cfg.kamikazeMaxExplosionPower)
			? Math.max(0, Math.min(MAX_EXPLOSION_POWER, cfg.kamikazeMaxExplosionPower)) : MAX_EXPLOSION_POWER;
		cfg.windPercent = Math.max(0, Math.min(MAX_WIND_PERCENT, cfg.windPercent));
		cfg.fiberLength = Math.max(MIN_FIBER, Math.min(MAX_FIBER, cfg.fiberLength));
		cfg.fiberStaysMinutes = Math.max(0, Math.min(MAX_FIBER_MINUTES, cfg.fiberStaysMinutes));
		cfg.droneLightLevel = Math.max(0, Math.min(MAX_LIGHT_LEVEL, cfg.droneLightLevel));
		cfg.maxRangeBlocks = Math.max(0, cfg.maxRangeBlocks);
		cfg.jammerRadius = Math.max(0, Math.min(MAX_JAMMER_RANGE, cfg.jammerRadius));
		cfg.handheldJammerRange = Math.max(0, Math.min(MAX_JAMMER_RANGE, cfg.handheldJammerRange));
		cfg.mobAccuracyPercent = Math.max(Accuracy.MIN_PERCENT, Math.min(Accuracy.MAX_PERCENT, cfg.mobAccuracyPercent));
		cfg.enemyCrewPercent = Math.max(0, Math.min(100, cfg.enemyCrewPercent));
		cfg.waterSignalLossPercent = Math.max(0, Math.min(100, cfg.waterSignalLossPercent));
		cfg.radarRange = Math.max(0, Math.min(MAX_RADAR_RANGE, cfg.radarRange));
		cfg.handheldRadarRange = Math.max(0, Math.min(MAX_RADAR_RANGE, cfg.handheldRadarRange));
		cfg.scoutRange = Math.max(0, Math.min(MAX_SCOUT_RANGE, cfg.scoutRange));
		cfg.radarMinHeight = Math.max(0, Math.min(MAX_RADAR_HEIGHT, cfg.radarMinHeight));
		cfg.radarDelaySeconds = Float.isFinite(cfg.radarDelaySeconds) ? Math.max(0, Math.min(MAX_RADAR_DELAY, cfg.radarDelaySeconds)) : 1;
		cfg.finderRange = Math.max(0, Math.min(MAX_FINDER_RANGE, cfg.finderRange));
		cfg.interceptorRange = Math.max(0, Math.min(MAX_INTERCEPTOR_RANGE, cfg.interceptorRange));
		cfg.interceptorDelaySeconds = Float.isFinite(cfg.interceptorDelaySeconds)
			? Math.max(0, Math.min(MAX_INTERCEPTOR_DELAY, cfg.interceptorDelaySeconds)) : DEFAULT_INTERCEPTOR_DELAY;
		cfg.interceptorSpeedKmh = Math.max(MIN_INTERCEPTOR_SPEED, Math.min(MAX_INTERCEPTOR_SPEED, cfg.interceptorSpeedKmh));
		cfg.handheldJammerAngle = Float.isFinite(cfg.handheldJammerAngle) ? Math.max(1, Math.min(90, cfg.handheldJammerAngle)) : 20;
		return cfg;
	}
}
