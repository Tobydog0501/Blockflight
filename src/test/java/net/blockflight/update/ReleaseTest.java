package net.blockflight.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Asks a little web server on this computer instead of GitHub. */
class ReleaseTest {
	private static final List<String> BUILDS = List.of("26.3", "1.21.11", "26.3-neoforge", "1.21.11-neoforge", "1.21.1-neoforge", "1.20.1-forge");
	private static final Duration PATIENCE = Duration.ofSeconds(10);

	private interface Handler {
		void handle(HttpExchange exchange) throws IOException;
	}

	private HttpServer server;
	private ExecutorService threads;
	private final CountDownLatch over = new CountDownLatch(1);

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		threads = Executors.newCachedThreadPool();
		server.setExecutor(threads);
		server.start();
	}

	@AfterEach
	void stop() {
		over.countDown();
		server.stop(0);
		threads.shutdownNow();
	}

	private URI serve(Handler handler) {
		server.createContext("/newest", exchange -> {
			try (exchange) {
				handler.handle(exchange);
			}
		});
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/newest");
	}

	private URI serve(int status, String text) {
		return serve(exchange -> send(exchange, status, text));
	}

	private static void send(HttpExchange exchange, int status, String text) throws IOException {
		byte[] body = text.getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
		exchange.getResponseBody().write(body);
	}

	/** An answer like GitHub's, with what is read of it and some of what isn't. Its links have %2B for the +. */
	private static String release(String version, List<String> builds) {
		List<String> files = new ArrayList<>();
		for (String build : builds) files.add(file("blockflight-" + version + "+" + build + ".jar", "https://github.com/Tobydog0501/Blockflight/releases/download/v"
			+ version + "/blockflight-" + version + "%2B" + build + ".jar"));
		files.add(file("Blockflight-Training-Range-1.21.1.zip", "https://github.com/Tobydog0501/Blockflight/releases/download/v" + version + "/map.zip"));
		return "{\"url\": \"https://api.github.com/repos/x/releases/1\", \"tag_name\": \"v" + version + "\", \"name\": \"Blockflight " + version + "\", \"draft\": false, "
			+ "\"prerelease\": false, \"body\": null, \"assets\": [" + String.join(", ", files) + "]}";
	}

	private static String file(String name, String link) {
		return "{\"name\": \"" + name + "\", \"label\": \"\", \"size\": 2075288, \"state\": \"uploaded\", \"browser_download_url\": \"" + link + "\"}";
	}

	@Test
	void everyBuildGetsItsOwnJar() throws Exception {
		URI newest = serve(200, release("0.9.7", BUILDS));
		for (String build : BUILDS) {
			Release r = Release.newerThan("0.9.6+" + build, newest, PATIENCE);
			assertNotNull(r, build);
			assertEquals("0.9.7", r.version());
			assertEquals("https://github.com/Tobydog0501/Blockflight/releases/download/v0.9.7/blockflight-0.9.7%2B" + build + ".jar", r.jar().toString());
		}
	}

	@Test
	void sameOrOlderIsNoNews() throws Exception {
		URI newest = serve(200, release("0.9.7", BUILDS));
		for (String running : List.of("0.9.7+26.3", "0.9.8+26.3", "0.10.0+26.3", "1.0.0-beta.1+26.3", "0.9.7")) {
			assertNull(Release.newerThan(running, newest, PATIENCE), running);
		}
		assertNotNull(Release.newerThan("0.9.7-beta.2+26.3", newest, PATIENCE), "the version after its beta");
	}

	@Test
	void noNewsWithoutAJarForThisGame() throws Exception {
		URI newest = serve(200, release("0.12.0", List.of("26.3", "26.3-neoforge", "1.21.11-neoforge")));
		assertNull(Release.newerThan("0.9.6+1.20.1-forge", newest, PATIENCE), "this Minecraft version isn't supported any more");
		assertNull(Release.newerThan("0.9.6+1.21.11", newest, PATIENCE), "only for the other mod loader");
		assertNotNull(Release.newerThan("0.9.6+26.3", newest, PATIENCE));
	}

	@Test
	void numbersDecide() {
		List<String> oldToNew = List.of("", "0.9", "0.9.5", "0.9.6-beta.1", "0.9.6", "0.9.9", "0.9.10", "0.10.0", "0.10.1", "1.0", "1.0.1", "10.0.0");
		for (int i = 0; i < oldToNew.size(); i++) {
			for (int j = 0; j < oldToNew.size(); j++) {
				assertEquals(Integer.compare(i, j), Integer.signum(Release.compare(oldToNew.get(i), oldToNew.get(j))), oldToNew.get(i) + " and " + oldToNew.get(j));
			}
		}
		assertEquals(0, Release.compare("0.9", "0.9.0"));
		assertTrue(Release.compare("nightly", "0.0.1") < 0);
		assertTrue(Release.compare("99999999999.0", "0.0.1") < 0, "too long for a number");
	}

	@Test
	void saysNothingAboutThePlayer() throws Exception {
		Set<String> sent = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		List<String> name = new ArrayList<>();
		Release.newerThan("0.9.6+26.3", serve(exchange -> {
			sent.addAll(exchange.getRequestHeaders().keySet());
			name.addAll(exchange.getRequestHeaders().get("User-Agent"));
			assertEquals("GET", exchange.getRequestMethod());
			send(exchange, 200, release("0.9.7", BUILDS));
		}), PATIENCE);
		assertEquals(List.of("Blockflight"), name);
		// (The others are Java's: it offers HTTP/2.)
		sent.removeAll(Set.of("Connection", "Content-Length", "Host", "HTTP2-Settings", "Upgrade"));
		assertEquals("[Accept, User-Agent]", sent.toString().replace("User-agent", "User-Agent"));
	}

	@Test
	void followsARenamedRepository() throws Exception {
		URI newest = serve(200, release("0.9.7", BUILDS));
		server.createContext("/old", exchange -> {
			try (exchange) {
				exchange.getResponseHeaders().add("Location", newest.toString());
				exchange.sendResponseHeaders(301, -1);
			}
		});
		assertNotNull(Release.newerThan("0.9.6+26.3", newest.resolve("/old"), PATIENCE));
	}

	private static String failure(URI newest, Duration patience) {
		return assertThrows(IOException.class, () -> Release.newerThan("0.9.6+26.3", newest, patience)).getMessage();
	}

	@Test
	void refusalsAreErrors() {
		assertEquals("HTTP 403", failure(serve(403, "{\"message\": \"API rate limit exceeded\"}"), PATIENCE));
		server.removeContext("/newest");
		assertEquals("HTTP 404", failure(serve(404, "{\"message\": \"Not Found\"}"), PATIENCE));
	}

	@Test
	void nonsenseIsAnError() {
		String wrongPlace = "{\"tag_name\": \"v0.9.7\", \"assets\": [" + file("blockflight-0.9.7+26.3.jar", "https://example.com/blockflight.jar") + "]}";
		String notSafe = "{\"tag_name\": \"v0.9.7\", \"assets\": [" + file("blockflight-0.9.7+26.3.jar", "http://github.com/blockflight.jar") + "]}";
		String noLink = "{\"tag_name\": \"v0.9.7\", \"assets\": [" + file("blockflight-0.9.7+26.3.jar", "not a link") + "]}";
		for (String answer : List.of("", "<html>Log in to this Wi-Fi</html>", "[]", "{}", "null", "{\"tag_name\": null}", "{\"tag_name\": \"v0.9.7\"}",
			release("0.9.7", BUILDS).substring(0, 300), wrongPlace, notSafe, noLink)) {
			assertEquals("an answer that makes no sense", failure(serve(200, answer), PATIENCE), answer);
			server.removeContext("/newest");
		}
	}

	@Test
	void doesNotWaitForever() {
		Duration patience = Duration.ofMillis(300);
		long start = System.nanoTime();
		assertEquals("no answer after 300 ms", failure(serve(exchange -> await()), patience));
		server.removeContext("/newest");
		assertEquals("no answer after 300 ms", failure(serve(exchange -> {
			exchange.sendResponseHeaders(200, 1000);
			exchange.getResponseBody().write("{\"tag_name\":".getBytes(StandardCharsets.UTF_8));
			exchange.getResponseBody().flush();
			await();
		}), patience), "it stops in the middle");
		assertTrue(System.nanoTime() - start < Duration.ofSeconds(8).toNanos(), "gives up in time");
	}

	private void await() {
		try {
			over.await();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	@Test
	void nobodyThere() {
		URI newest = serve(200, "");
		server.stop(0);
		assertThrows(IOException.class, () -> Release.newerThan("0.9.6+26.3", newest, PATIENCE));
	}
}
