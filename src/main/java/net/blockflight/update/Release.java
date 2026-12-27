package net.blockflight.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;

/**
 * A version of the mod that is out on GitHub. Found by its tag (v0.9.7) and the names of its jars (blockflight-0.9.7+26.3-neoforge.jar), as the release
 * workflow makes them.
 *
 * @param version its number, "0.9.7"
 * @param jar     the link to its jar for the Minecraft version and mod loader that are running
 */
public record Release(String version, URI jar) {
	/** The newest release. GitHub leaves drafts and prereleases out here. */
	private static final URI NEWEST = URI.create("https://api.github.com/repos/Tobydog0501/Blockflight/releases/latest");
	private static final Duration PATIENCE = Duration.ofSeconds(10);

	/**
	 * Asks GitHub for the newest release. This waits for the answer, for up to 10 seconds: not for the game's own threads.
	 *
	 * @param running the version that's running with the build it is, "0.9.6+26.3-neoforge"
	 * @return the newest release, or null if it isn't newer or has no jar for this build
	 * @throws IOException if there is no answer, or one that makes no sense
	 */
	public static @Nullable Release newerThan(String running) throws IOException, InterruptedException {
		return newerThan(running, NEWEST, PATIENCE);
	}

	static @Nullable Release newerThan(String running, URI where, Duration patience) throws IOException, InterruptedException {
		String answer = ask(where, patience);
		try {
			return read(answer, running);
		} catch (RuntimeException e) {
			throw new IOException("an answer that makes no sense", e);
		}
	}

	private static String ask(URI where, Duration patience) throws IOException, InterruptedException {
		HttpClient client = HttpClient.newBuilder().connectTimeout(patience).followRedirects(HttpClient.Redirect.NORMAL).build();
		HttpRequest request = HttpRequest.newBuilder(where)
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "Blockflight") // GitHub refuses requests without a name
			.build();
		// (The request's own timeout would only cover the wait for the first byte.)
		CompletableFuture<HttpResponse<String>> response = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
		try {
			HttpResponse<String> r = response.get(patience.toMillis(), TimeUnit.MILLISECONDS);
			if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
			return r.body();
		} catch (TimeoutException e) {
			throw new IOException("no answer after " + patience.toMillis() + " ms");
		} catch (ExecutionException e) {
			throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
		} finally {
			response.cancel(true);
		}
	}

	private static @Nullable Release read(String answer, String running) {
		JsonObject release = JsonParser.parseString(answer).getAsJsonObject();
		String tag = release.get("tag_name").getAsString();
		String version = tag.startsWith("v") ? tag.substring(1) : tag;
		int build = running.indexOf('+');
		if (build < 0 || compare(version, running.substring(0, build)) <= 0) return null;
		String name = "blockflight-" + version + running.substring(build) + ".jar";
		for (JsonElement e : release.getAsJsonArray("assets")) {
			JsonObject file = e.getAsJsonObject();
			if (!file.get("name").getAsString().equals(name)) continue;
			URI link = URI.create(file.get("browser_download_url").getAsString());
			if (!"https".equals(link.getScheme()) || !"github.com".equals(link.getHost())) throw new IllegalArgumentException("not a link to GitHub: " + link);
			return new Release(version, link);
		}
		return null;
	}

	/**
	 * Which of two versions is newer: more than 0 if it's {@code a}. Goes by the numbers (0.9.10 is newer than 0.9.9), and a version is newer than its own betas
	 * (0.9.6-beta.1). What isn't a number counts as 0, so everything is newer than "".
	 */
	public static int compare(String a, String b) {
		String[] x = numbers(a), y = numbers(b);
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int c = Integer.compare(number(x, i), number(y, i));
			if (c != 0) return c;
		}
		return Boolean.compare(!a.contains("-"), !b.contains("-"));
	}

	private static String[] numbers(String version) {
		int beta = version.indexOf('-');
		return (beta < 0 ? version : version.substring(0, beta)).split("\\.");
	}

	private static int number(String[] parts, int i) {
		return i < parts.length && parts[i].matches("[0-9]{1,9}") ? Integer.parseInt(parts[i]) : 0;
	}
}
