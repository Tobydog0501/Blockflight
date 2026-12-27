package net.blockflight.client.config;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.blockflight.config.Json;
import net.blockflight.rc.ControllerProfile;

/** Per-controller calibration and bindings in config/blockflight/controllers/<guid>.json. */
public final class ControllerStore {
	private static final Map<String, ControllerProfile> CACHE = new HashMap<>();

	private ControllerStore() {
	}

	private static Path path(String guid) {
		return Json.dir().resolve("controllers").resolve(Json.fileName(guid) + ".json");
	}

	public static ControllerProfile get(String guid, String name) {
		return CACHE.computeIfAbsent(guid, g -> {
			ControllerProfile p = Json.read(path(g), ControllerProfile.class);
			if (p == null) {
				p = new ControllerProfile();
			}
			p.sanitize();
			p.guid = g;
			if (name != null && !name.isEmpty()) p.name = name;
			return p;
		});
	}

	public static void put(ControllerProfile profile) {
		CACHE.put(profile.guid, profile);
		save(profile);
	}

	public static void save(ControllerProfile profile) {
		Json.write(path(profile.guid), profile);
	}
}
