package net.blockflight.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.blockflight.Blockflight;
import net.blockflight.platform.Platform;
import org.jspecify.annotations.Nullable;

/** Reads and writes the mod's JSON files. One that can't be read, e.g. after a typo, is put aside instead of being overwritten with the defaults. */
public final class Json {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** A file that couldn't be read, what it's called now, and what was wrong with it. */
	public record Broken(String file, String keptAs, String why) {
	}

	/** The ones the player hasn't been told about. */
	private static final List<Broken> BROKEN = new ArrayList<>();

	private Json() {
	}

	/** Where the client keeps its files: config/blockflight/. */
	public static Path dir() {
		return Platform.configDir().resolve(Blockflight.MOD_ID);
	}

	/** What's in a file, or null: there is none, it's empty, or it can't be read (then it's kept under another name, see {@link #takeBroken}). */
	public static <T> @Nullable T read(Path path, Class<T> type) {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try {
			return GSON.fromJson(Files.readString(path), type);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not read {}", path, e);
		} catch (RuntimeException e) {
			putAside(path, e);
		}
		return null;
	}

	private static synchronized void putAside(Path path, RuntimeException error) {
		Path kept = broken(path);
		String why = why(error);
		try {
			Files.move(path, kept, StandardCopyOption.REPLACE_EXISTING);
			Blockflight.LOGGER.warn("Could not read {}: {}. It's kept as {}", path, why, kept.getFileName());
			BROKEN.add(new Broken(path.getFileName().toString(), kept.getFileName().toString(), why));
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not read {} ({}), nor keep it as {}", path, why, kept, e);
		}
	}

	/** The name an unreadable file is kept under. */
	static Path broken(Path path) {
		return path.resolveSibling(path.getFileName() + ".broken");
	}

	/** What Gson didn't like and where: "Invalid escape sequence at line 3 column 20 path $.recording.ffmpegPath". */
	static String why(Throwable error) {
		while (error.getCause() != null) error = error.getCause();
		String message = error.getMessage();
		return message == null || message.isBlank() ? error.getClass().getSimpleName() : message.strip().lines().findFirst().orElse("");
	}

	/** The files that couldn't be read since the last time this was called. */
	public static synchronized List<Broken> takeBroken() {
		if (BROKEN.isEmpty()) {
			return List.of();
		}
		List<Broken> all = List.copyOf(BROKEN);
		BROKEN.clear();
		return all;
	}

	/** Writes a file. The old one stays until the new one is complete, so that a crash in between can't leave half of it. */
	public static void write(Path path, Object value) {
		try {
			Files.createDirectories(path.getParent());
			Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(value));
			Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Blockflight.LOGGER.warn("Could not write {}", path, e);
		}
	}

	/** Turns a display name or GUID into a safe file name. */
	public static String fileName(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
		return s.isEmpty() ? "unnamed" : s;
	}
}
