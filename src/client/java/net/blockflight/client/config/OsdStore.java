package net.blockflight.client.config;

import java.nio.file.Path;
import net.blockflight.config.Json;
import net.blockflight.osd.OsdConfig;

/** Loads/saves {@link OsdConfig} at config/blockflight/osd.json. */
public final class OsdStore {
	/** The layout that an import from Betaflight has replaced last. */
	public static final String BEFORE_IMPORT = "osd-before-import.json";
	private static OsdConfig instance = new OsdConfig();

	private OsdStore() {
	}

	public static OsdConfig get() {
		return instance;
	}

	private static Path path() {
		return Json.dir().resolve("osd.json");
	}

	static void load() {
		OsdConfig c = Json.read(path(), OsdConfig.class);
		instance = (c != null ? c : new OsdConfig()).sanitize();
		save();
	}

	/** Keeps the present layout in a file of its own. To have it back, rename that to osd.json while the game is off. */
	public static void keepBeforeImport() {
		Json.write(path().resolveSibling(BEFORE_IMPORT), instance);
	}

	public static void save() {
		Json.write(path(), instance);
	}
}
