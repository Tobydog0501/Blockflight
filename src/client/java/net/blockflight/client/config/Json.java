package net.blockflight.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.blockflight.Blockflight;
import org.jspecify.annotations.Nullable;

/** Small Gson helpers for config/blockflight/. */
public final class Json {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private Json() {
	}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Blockflight.MOD_ID);
	}

	public static <T> @Nullable T read(Path path, Class<T> type) {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try {
			return GSON.fromJson(Files.readString(path), type);
		} catch (IOException | RuntimeException e) {
			Blockflight.LOGGER.warn("Could not read {}", path, e);
			return null;
		}
	}

	/** Raw JSON object of a file, or null. */
	public static com.google.gson.@Nullable JsonObject readTree(Path path) {
		if (!Files.isRegularFile(path)) return null;
		try {
			var el = com.google.gson.JsonParser.parseString(Files.readString(path));
			return el.isJsonObject() ? el.getAsJsonObject() : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	public static void write(Path path, Object value) {
		try {
			Files.createDirectories(path.getParent());
			Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(value));
			Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not write {}", path, e);
		}
	}

	/** Turns a display name or GUID into a safe file name. */
	public static String fileName(String name) {
		String s = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
		return s.isEmpty() ? "unnamed" : s;
	}
}
