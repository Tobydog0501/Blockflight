package net.blockflight.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.blockflight.Blockflight;
import org.jspecify.annotations.Nullable;

/** Server rules, in config/blockflight-server.json. */
public final class ServerConfig {
	public enum QuickDeploy { CREATIVE_ONLY, ALWAYS, NEVER }

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Bumped when a default or a setting changes in a way existing files should pick up (see {@link #migrate}). */
	static final int CURRENT_VERSION = 5;
	/** The fixed kamikaze blast of 0.3.0/0.3.1 and of 0.3.2/0.3.3. */
	private static final float LEGACY_DEFAULT_POWER_V1 = 3.0F;
	private static final float LEGACY_DEFAULT_POWER_V2 = 6.0F;
	/** The cap's default in 0.3.4, before the Creative Kamikaze Drone could go higher. */
	private static final float OLD_DEFAULT_MAX_POWER_V3 = 10.0F;
	/** The cap's default in 0.3.5, when the Creative Kamikaze Drone went up to 50. */
	private static final float OLD_DEFAULT_MAX_POWER_V4 = 50.0F;
	/** The Creative Kamikaze Drone's strongest blast; also the highest cap. */
	public static final float MAX_EXPLOSION_POWER = 500.0F;
	/** The brightest drone light (a light block's highest level). */
	public static final int MAX_LIGHT_LEVEL = 15;
	private static ServerConfig instance = new ServerConfig();

	/** Format of the file; missing (0) in files written before 0.3.2. */
	public int configVersion;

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
	/**
	 * Allow the client-only Freecam drone type. It can only be enforced for clients that have the mod,
	 * since freecam never talks to the server.
	 */
	public boolean allowFreecam = true;
	/**
	 * Strongest kamikaze blast allowed. A blast is as strong as the drone's payload (2 per TNT it was crafted with, up to
	 * 10; creeper = 3, TNT = 4, charged creeper = 6; a Creative Kamikaze Drone up to 500) but never stronger than this.
	 * 0 = no blasts. Clamped to 0..500. Big blasts can lag or freeze the server: lower it to limit the creative drone.
	 */
	public float kamikazeMaxExplosionPower = MAX_EXPLOSION_POWER;
	/**
	 * Before 0.3.4: the one blast power every kamikaze had. Read only to carry a server owner's choice over to
	 * {@link #kamikazeMaxExplosionPower}, then dropped from the file.
	 */
	@Nullable Float kamikazeExplosionPower;
	/** Kamikaze blasts break blocks, like TNT. */
	public boolean kamikazeBreaksBlocks = true;
	/**
	 * Brightness (1..15) of the light a pilot can switch on for their drone (vision "Drone light"), carried as an
	 * invisible light block that moves with the drone. 0 = drone lights are off on this server.
	 */
	public int droneLightLevel = MAX_LIGHT_LEVEL;

	public static ServerConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("blockflight-server.json");
		try {
			if (Files.exists(path)) {
				ServerConfig loaded = parse(Files.readString(path));
				if (loaded != null) {
					instance = loaded;
				}
			}
			instance.configVersion = CURRENT_VERSION;
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(instance));
		} catch (IOException | RuntimeException e) {
			Blockflight.LOGGER.warn("Could not read {}, using defaults", path, e);
		}
	}

	/** Brings a file written by an older version up to date, keeping values the server owner changed. */
	static void migrate(ServerConfig cfg) {
		Float legacy = cfg.kamikazeExplosionPower;
		if (cfg.configVersion < 3 && legacy != null) {
			// 0.3.4 made the blast depend on the payload. An untouched old default (3 before 0.3.2, then 6) gets the
			// full range; a power the owner picked (e.g. 0 to turn blasts off) becomes the cap.
			boolean untouched = legacy == LEGACY_DEFAULT_POWER_V2 || (cfg.configVersion < 2 && legacy == LEGACY_DEFAULT_POWER_V1);
			if (!untouched) {
				cfg.kamikazeMaxExplosionPower = legacy;
			}
		}
		cfg.kamikazeExplosionPower = null;
		boolean untouchedCap = (cfg.configVersion == 3 && cfg.kamikazeMaxExplosionPower == OLD_DEFAULT_MAX_POWER_V3)
			|| (cfg.configVersion == 4 && cfg.kamikazeMaxExplosionPower == OLD_DEFAULT_MAX_POWER_V4);
		if (untouchedCap) {
			// 0.3.5 added the Creative Kamikaze Drone (up to 50) and 0.3.6 raised it to 500; an untouched old cap
			// follows the new default.
			cfg.kamikazeMaxExplosionPower = MAX_EXPLOSION_POWER;
		}
		cfg.configVersion = CURRENT_VERSION;
	}

	/** Reads a config file's contents, updated and sanitized; null for an empty file. */
	static @Nullable ServerConfig parse(String json) {
		ServerConfig cfg = GSON.fromJson(json, ServerConfig.class);
		if (cfg == null) {
			return null;
		}
		if (cfg.quickDeploy == null) cfg.quickDeploy = QuickDeploy.CREATIVE_ONLY;
		migrate(cfg);
		cfg.kamikazeMaxExplosionPower = Float.isFinite(cfg.kamikazeMaxExplosionPower)
			? Math.max(0, Math.min(MAX_EXPLOSION_POWER, cfg.kamikazeMaxExplosionPower)) : MAX_EXPLOSION_POWER;
		cfg.droneLightLevel = Math.max(0, Math.min(MAX_LIGHT_LEVEL, cfg.droneLightLevel));
		return cfg;
	}
}
