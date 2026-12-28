package net.blockflight.client.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.blockflight.Blockflight;
import net.blockflight.config.Json;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.Presets;

/** Drone profiles in config/blockflight/profiles/*.json. The built-in presets are written on first run. */
public final class ProfileStore {
	private static final List<DroneProfile> PROFILES = new ArrayList<>();
	/** The file each profile is in. Different names can make the same file name (e.g. any two in Chinese). */
	private static final Map<DroneProfile, Path> FILES = new IdentityHashMap<>();
	private static DroneProfile active = Presets.freestyle5();

	private ProfileStore() {
	}

	private static Path dir() {
		return Json.dir().resolve("profiles");
	}

	public static void load() {
		PROFILES.clear();
		FILES.clear();
		Path dir = dir();
		boolean firstRun = !Files.isDirectory(dir);
		if (Files.isDirectory(dir)) {
			try (Stream<Path> files = Files.list(dir)) {
				files.filter(f -> f.toString().endsWith(".json")).forEach(f -> {
					DroneProfile p = Json.read(f, DroneProfile.class);
					if (p != null) {
						FILES.put(p, f);
						PROFILES.add(p.sanitize());
					}
				});
			} catch (IOException e) {
				Blockflight.LOGGER.warn("Could not list drone profiles", e);
			}
		}
		if (firstRun || PROFILES.isEmpty()) {
			for (DroneProfile p : Presets.all()) {
				PROFILES.add(p);
				save(p);
			}
		}
		PROFILES.sort(Comparator.comparing(p -> p.name.toLowerCase(java.util.Locale.ROOT)));
		select(ClientConfig.get().activeProfile);
	}

	public static List<DroneProfile> all() {
		return PROFILES;
	}

	public static DroneProfile active() {
		return active;
	}

	public static void select(String name) {
		for (DroneProfile p : PROFILES) {
			if (p.name.equals(name)) {
				active = p;
				ClientConfig.get().activeProfile = name;
				return;
			}
		}
		if (!PROFILES.isEmpty()) {
			active = PROFILES.get(0);
			ClientConfig.get().activeProfile = active.name;
		}
	}

	public static void save(DroneProfile p) {
		Json.write(FILES.computeIfAbsent(p, ProfileStore::freeFile), p);
	}

	/** A file for a new profile, after its name, that no other profile is in. */
	private static Path freeFile(DroneProfile p) {
		String name = Json.fileName(p.name);
		Path file = dir().resolve(name + ".json");
		for (int i = 2; FILES.containsValue(file) || Files.exists(file); i++) {
			file = dir().resolve(name + "_" + i + ".json");
		}
		return file;
	}

	public static void saveActive() {
		save(active);
		ClientConfig.save();
	}

	/** Copies a profile under a free name and selects it. */
	public static DroneProfile duplicate(DroneProfile src) {
		DroneProfile copy = src.copy();
		copy.name = src.name + " copy";
		add(copy);
		return copy;
	}

	/** Adds a new profile, under another name if there's one with its name already, and selects it. */
	public static void add(DroneProfile p) {
		p.name = uniqueName(p.name);
		PROFILES.add(p);
		save(p);
		select(p.name);
	}

	public static void rename(DroneProfile p, String newName) {
		String name = newName.trim();
		if (name.isEmpty() || name.equals(p.name)) return;
		name = uniqueName(name);
		delete(p, false);
		p.name = name;
		PROFILES.add(p);
		save(p);
		select(name);
	}

	public static void delete(DroneProfile p, boolean reselect) {
		Path file = FILES.remove(p);
		try {
			if (file != null) Files.deleteIfExists(file);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not delete profile {}", p.name, e);
		}
		PROFILES.remove(p);
		if (reselect) {
			if (PROFILES.isEmpty()) {
				DroneProfile d = Presets.freestyle5();
				PROFILES.add(d);
				save(d);
			}
			select(PROFILES.get(0).name);
		}
	}

	/** Re-adds any missing built-in presets. */
	public static void restorePresets() {
		for (DroneProfile preset : Presets.all()) {
			boolean exists = PROFILES.stream().anyMatch(p -> p.name.equals(preset.name));
			if (!exists) {
				PROFILES.add(preset);
				save(preset);
			}
		}
	}

	private static String uniqueName(String base) {
		String name = base;
		int i = 2;
		while (true) {
			String n = name;
			if (PROFILES.stream().noneMatch(p -> p.name.equalsIgnoreCase(n))) return name;
			name = base + " " + i++;
		}
	}
}
