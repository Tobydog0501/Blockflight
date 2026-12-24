package net.blockflight.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The mod's sounds: assets/blockflight/sounds.json and the files that tools/gen_sounds.py makes for it. */
class SoundFilesTest {
	private static byte[] asset(String path) throws IOException {
		try (InputStream in = SoundFilesTest.class.getResourceAsStream("/assets/blockflight/" + path)) {
			assertNotNull(in, path + " is missing");
			return in.readAllBytes();
		}
	}

	private static JsonObject json(String path) throws IOException {
		return JsonParser.parseString(new String(asset(path), StandardCharsets.UTF_8)).getAsJsonObject();
	}

	private static String text(byte[] file, int from, int length) {
		return new String(file, from, length, StandardCharsets.ISO_8859_1);
	}

	/** Minecraft plays Ogg Vorbis only, and a sound with two channels at full volume however far away it is. */
	@Test
	void ourFilesAreOggVorbisWithOneChannel() throws IOException {
		int ours = 0;
		for (Map.Entry<String, JsonElement> event : json("sounds.json").entrySet()) {
			for (JsonElement sound : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
				String name = sound.getAsJsonObject().get("name").getAsString();
				if (!name.startsWith("blockflight:")) continue;
				ours++;
				byte[] file = asset("sounds/" + name.substring("blockflight:".length()) + ".ogg");
				assertEquals("OggS", text(file, 0, 4), name + " isn't an Ogg file");
				// The first page's header, 27 bytes and one for each segment, then what Vorbis says about the sound.
				int header = 27 + (file[26] & 0xFF);
				assertEquals("\u0001vorbis", text(file, header, 7), name + " isn't Vorbis");
				assertEquals(1, file[header + 11], name + " needs exactly one channel");
			}
		}
		assertTrue(ours > 0, "no sound of our own in sounds.json");
	}

	@Test
	void everySoundHasItsSubtitle() throws IOException {
		JsonObject texts = json("lang/en_us.json");
		for (Map.Entry<String, JsonElement> event : json("sounds.json").entrySet()) {
			String key = event.getValue().getAsJsonObject().get("subtitle").getAsString();
			assertTrue(texts.has(key), event.getKey() + ": no text for " + key);
		}
	}
}
