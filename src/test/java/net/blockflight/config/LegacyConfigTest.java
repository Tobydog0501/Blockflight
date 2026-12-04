package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyConfigTest {
	@TempDir
	Path dir;

	@Test
	void movesOldConfig() throws IOException {
		Path controller = dir.resolve("fpvmod/controllers/radio.json");
		Files.createDirectories(controller.getParent());
		Files.writeString(controller, "calibration");
		Files.writeString(dir.resolve("fpvmod-server.json"), "server");

		LegacyConfig.migrate(dir);

		assertEquals("calibration", Files.readString(dir.resolve("blockflight/controllers/radio.json")));
		assertEquals("server", Files.readString(dir.resolve("blockflight-server.json")));
		assertFalse(Files.exists(dir.resolve("fpvmod")));
		assertFalse(Files.exists(dir.resolve("fpvmod-server.json")));
	}

	@Test
	void keepsNewConfig() throws IOException {
		Files.createDirectories(dir.resolve("fpvmod"));
		Files.writeString(dir.resolve("fpvmod/client.json"), "old");
		Files.createDirectories(dir.resolve("blockflight"));
		Files.writeString(dir.resolve("blockflight/client.json"), "new");

		LegacyConfig.migrate(dir);

		assertEquals("new", Files.readString(dir.resolve("blockflight/client.json")));
		assertTrue(Files.exists(dir.resolve("fpvmod/client.json")), "old config is left alone when the new one exists");
	}

	@Test
	void nothingToMove() {
		LegacyConfig.migrate(dir);
		assertFalse(Files.exists(dir.resolve("blockflight")));
		assertFalse(Files.exists(dir.resolve("blockflight-server.json")));
	}
}
