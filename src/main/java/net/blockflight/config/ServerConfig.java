package net.blockflight.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.blockflight.Blockflight;

/** Server rules, in config/blockflight-server.json. */
public final class ServerConfig {
	public enum QuickDeploy { CREATIVE_ONLY, ALWAYS, NEVER }

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ServerConfig instance = new ServerConfig();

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
	/** Blast strength of a kamikaze drone's payload (creeper = 3, TNT = 4, 0 = no blast). Clamped to 0..10. */
	public float kamikazeExplosionPower = 3.0F;
	/** Kamikaze blasts break blocks, like TNT. */
	public boolean kamikazeBreaksBlocks = true;

	public static ServerConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("blockflight-server.json");
		try {
			if (Files.exists(path)) {
				ServerConfig loaded = GSON.fromJson(Files.readString(path), ServerConfig.class);
				if (loaded != null) {
					if (loaded.quickDeploy == null) loaded.quickDeploy = QuickDeploy.CREATIVE_ONLY;
					loaded.kamikazeExplosionPower = Float.isFinite(loaded.kamikazeExplosionPower)
						? Math.max(0, Math.min(10, loaded.kamikazeExplosionPower)) : 3.0F;
					instance = loaded;
				}
			}
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(instance));
		} catch (IOException | RuntimeException e) {
			Blockflight.LOGGER.warn("Could not read {}, using defaults", path, e);
		}
	}
}
