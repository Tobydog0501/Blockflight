package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonTest {
	@TempDir
	Path dir;

	/** Like the client's settings. */
	static final class Settings {
		String ffmpegPath = "";
		int fps = 60;
	}

	@BeforeEach
	void nothingToTell() {
		Json.takeBroken();
	}

	/** What happens when somebody types a Windows path into the file as it is. */
	@Test
	void aFileWithATypoIsKept() throws IOException {
		Path file = dir.resolve("client.json");
		String typed = "{\n  \"fps\": 30,\n  \"ffmpegPath\": \"C:\\Users\\me\\ffmpeg.exe\"\n}";
		Files.writeString(file, typed);
		assertNull(Json.read(file, Settings.class));
		Json.write(file, new Settings()); // the game starts over with the defaults and saves them
		assertEquals(60, Json.read(file, Settings.class).fps);
		assertEquals(typed, Files.readString(dir.resolve("client.json.broken")));

		List<Json.Broken> broken = Json.takeBroken();
		assertEquals(1, broken.size());
		assertEquals("client.json", broken.get(0).file());
		assertEquals("client.json.broken", broken.get(0).keptAs());
		assertTrue(broken.get(0).why().contains("line 3"), "it says where: " + broken.get(0).why());
		assertFalse(broken.get(0).why().contains("\n"));
		assertTrue(Json.takeBroken().isEmpty(), "told once");
	}

	@Test
	void theLastBrokenOneIsKept() throws IOException {
		Path file = dir.resolve("osd.json");
		for (String text : List.of("{oops", "{\"fps\": \"sixty\"}")) {
			Files.writeString(file, text);
			assertNull(Json.read(file, Settings.class));
			assertEquals(text, Files.readString(dir.resolve("osd.json.broken")));
			assertFalse(Files.exists(file));
		}
		assertEquals(2, Json.takeBroken().size());
	}

	@Test
	void whatIsFineOrMissingOrEmptyIsNotBroken() throws IOException {
		assertNull(Json.read(dir.resolve("none.json"), Settings.class));
		Path file = dir.resolve("a.json");
		Files.writeString(file, "");
		assertNull(Json.read(file, Settings.class));
		Files.writeString(file, "{\"fps\": 30, \"somethingNew\": [1, 2]}");
		assertNotNull(Json.read(file, Settings.class));
		assertTrue(Json.takeBroken().isEmpty());
		assertFalse(Files.exists(dir.resolve("a.json.broken")));
	}
}
