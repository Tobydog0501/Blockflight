package net.blockflight.video;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/**
 * Finds a working ffmpeg: the configured path, then "ffmpeg" on PATH, then usual install folders
 * (game launchers on macOS do not pass the shell's PATH on). The search runs once in the background.
 */
public final class FfmpegLocator {
	public record Found(String path, String version) {
	}

	private static @Nullable CompletableFuture<Optional<Found>> search;
	private static String searchedFor = "";

	private FfmpegLocator() {
	}

	/** Starts (or restarts, if the configured path changed) the search. */
	public static synchronized CompletableFuture<Optional<Found>> locate(String configuredPath) {
		String key = configuredPath == null ? "" : configuredPath.trim();
		if (search == null || !key.equals(searchedFor)) {
			searchedFor = key;
			search = CompletableFuture.supplyAsync(() -> find(key), r -> {
				Thread t = new Thread(r, "FPV ffmpeg search");
				t.setDaemon(true);
				t.start();
			});
		}
		return search;
	}

	/** The result if the search has finished, else null. */
	public static synchronized @Nullable Optional<Found> result() {
		return search != null && search.isDone() ? search.join() : null;
	}

	public static Optional<Found> find(String configuredPath) {
		for (String candidate : candidates(configuredPath)) {
			Found f = probe(candidate);
			if (f != null) return Optional.of(f);
		}
		return Optional.empty();
	}

	static List<String> candidates(String configuredPath) {
		LinkedHashSet<String> c = new LinkedHashSet<>();
		if (configuredPath != null && !configuredPath.isBlank()) {
			Path p = Path.of(configuredPath.trim());
			// Accept the folder that contains ffmpeg too.
			if (Files.isDirectory(p)) {
				c.add(p.resolve(exe()).toString());
				c.add(p.resolve("bin").resolve(exe()).toString());
			} else {
				c.add(p.toString());
			}
		}
		c.add("ffmpeg");
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		if (windows) {
			c.add("C:\\ffmpeg\\bin\\ffmpeg.exe");
			c.add("C:\\Program Files\\ffmpeg\\bin\\ffmpeg.exe");
			String local = System.getenv("LOCALAPPDATA");
			if (local != null) c.add(local + "\\Microsoft\\WinGet\\Links\\ffmpeg.exe");
			String home = System.getProperty("user.home");
			if (home != null) c.add(home + "\\scoop\\shims\\ffmpeg.exe");
			c.add("C:\\ProgramData\\chocolatey\\bin\\ffmpeg.exe");
		} else {
			c.add("/opt/homebrew/bin/ffmpeg");
			c.add("/usr/local/bin/ffmpeg");
			c.add("/usr/bin/ffmpeg");
			c.add("/opt/local/bin/ffmpeg");
			c.add("/snap/bin/ffmpeg");
		}
		return new ArrayList<>(c);
	}

	private static String exe() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "ffmpeg.exe" : "ffmpeg";
	}

	/** Runs "ffmpeg -version"; returns null if it isn't a working ffmpeg. */
	public static @Nullable Found probe(String candidate) {
		if (!candidate.equals("ffmpeg") && !Files.isRegularFile(Path.of(candidate))) return null;
		Process p = null;
		try {
			p = new ProcessBuilder(candidate, "-hide_banner", "-version").redirectErrorStream(true).start();
			String first;
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				first = r.readLine();
				while (r.readLine() != null) {
					// drain so the process can exit
				}
			}
			if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() != 0 || first == null || !first.startsWith("ffmpeg version")) {
				return null;
			}
			String[] parts = first.split("\\s+");
			String version = parts.length > 2 ? parts[2] : "?";
			return new Found(candidate, version);
		} catch (Exception e) {
			return null;
		} finally {
			if (p != null && p.isAlive()) p.destroyForcibly();
		}
	}
}
