package net.blockflight.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.blockflight.Blockflight;
import net.fabricmc.loader.api.FabricLoader;

/** Moves config written by 0.1.x, when the mod id was "fpvmod", to the current names. */
public final class LegacyConfig {
	private static final String OLD_ID = "fpvmod";

	private LegacyConfig() {
	}

	/** Call before any config is loaded. Does nothing once the new files exist. */
	public static void migrate() {
		migrate(FabricLoader.getInstance().getConfigDir());
	}

	static void migrate(Path dir) {
		move(dir.resolve(OLD_ID), dir.resolve(Blockflight.MOD_ID));
		move(dir.resolve(OLD_ID + "-server.json"), dir.resolve(Blockflight.MOD_ID + "-server.json"));
	}

	private static void move(Path from, Path to) {
		if (!Files.exists(from) || Files.exists(to)) return;
		try {
			Files.move(from, to);
			Blockflight.LOGGER.info("Moved old config {} to {}", from, to);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not move old config {} to {}", from, to, e);
		}
	}
}
