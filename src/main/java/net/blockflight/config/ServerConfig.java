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
	/** Bumped when a default changes in a way existing files should pick up (see {@link #migrate}). */
	private static final int CURRENT_VERSION = 2;
	/** Kamikaze blast before 0.3.2. */
	private static final float OLD_DEFAULT_EXPLOSION_POWER = 3.0F;
	public static final float DEFAULT_EXPLOSION_POWER = 6.0F;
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
	 * Blast strength of a kamikaze drone's payload (creeper = 3, TNT = 4, charged creeper = 6, 0 = no blast). Entities
	 * are hurt up to twice this many blocks away. Clamped to 0..10.
	 */
	public float kamikazeExplosionPower = DEFAULT_EXPLOSION_POWER;
	/** Kamikaze blasts break blocks, like TNT. */
	public boolean kamikazeBreaksBlocks = true;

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
		if (cfg.configVersion < 2 && cfg.kamikazeExplosionPower == OLD_DEFAULT_EXPLOSION_POWER) {
			// 0.3.2 made the kamikaze blast bigger; an untouched old default follows.
			cfg.kamikazeExplosionPower = DEFAULT_EXPLOSION_POWER;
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
		cfg.kamikazeExplosionPower = Float.isFinite(cfg.kamikazeExplosionPower)
			? Math.max(0, Math.min(10, cfg.kamikazeExplosionPower)) : DEFAULT_EXPLOSION_POWER;
		return cfg;
	}
}
