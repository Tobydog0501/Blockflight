package net.blockflight.client.config;

import java.nio.file.Path;
import net.blockflight.config.Json;
import net.blockflight.osd.OsdConfig;

/** Loads/saves {@link OsdConfig} at config/blockflight/osd.json. */
public final class OsdStore {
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

	public static void save() {
		Json.write(path(), instance);
	}
}
