package net.blockflight.client.config;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.blockflight.osd.OsdConfig;
import org.jspecify.annotations.Nullable;

/** Loads/saves {@link OsdConfig} at config/blockflight/osd.json, migrating the old flags from client.json once. */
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

	static void load(@Nullable JsonObject legacyClientJson) {
		Path path = path();
		OsdConfig c = Files.exists(path) ? Json.read(path, OsdConfig.class) : null;
		if (c == null) {
			c = OsdConfig.fromLegacy(
				ClientConfig.legacy(legacyClientJson, "showOsd", true),
				ClientConfig.legacy(legacyClientJson, "showSticks", false),
				ClientConfig.legacy(legacyClientJson, "showHorizon", false),
				ClientConfig.legacy(legacyClientJson, "videoStatic", true),
				ClientConfig.legacy(legacyClientJson, "metric", true)
			);
		}
		instance = c.sanitize();
		save();
	}

	public static void save() {
		Json.write(path(), instance);
	}
}
