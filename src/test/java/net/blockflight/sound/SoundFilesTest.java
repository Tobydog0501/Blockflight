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

	/** The whoosh at the end of an interceptor's shot swells until the drone blows up and then goes by, so it has to be a little longer than that. */
	@Test
	void theIncomingWhooshFitsTheEndOfTheShot() throws IOException {
		byte[] file = asset("sounds/interceptor_incoming.ogg");
		int first = 27 + (file[26] & 0xFF);
		int rate = (file[first + 12] & 0xFF) | (file[first + 13] & 0xFF) << 8 | (file[first + 14] & 0xFF) << 16;
		// The last page says how many samples there are up to its end.
		int last = new String(file, StandardCharsets.ISO_8859_1).lastIndexOf("OggS");
		long samples = 0;
		for (int i = 7; i >= 0; i--) samples = samples << 8 | file[last + 6 + i] & 0xFF;
		double seconds = (double) samples / rate;
		double swells = net.blockflight.block.entity.InterceptorBlockEntity.WHOOSH_TICKS / 20.0;
		assertTrue(seconds > swells + 0.2 && seconds < swells + 0.8, "it lasts " + seconds + " s, and should swell for " + swells + " s");
		double pitch = (double) net.blockflight.block.entity.InterceptorBlockEntity.WHOOSH_TICKS / net.blockflight.block.entity.InterceptorBlockEntity.SHORTEST_TICKS;
		assertTrue(pitch <= 2, "Minecraft plays no sound faster than twice, the shortest shot wants " + pitch);
	}

	/** How far they carry is written twice: the server sends them that far, and the client fades them out over it. */
	@Test
	void theInterceptorsSoundsCarryAsFarAsTheyAreSent() throws IOException {
		Map<String, Integer> ranges = Map.of("interceptor.launch", net.blockflight.block.entity.InterceptorBlockEntity.LAUNCH_RANGE,
			"interceptor.incoming", net.blockflight.block.entity.InterceptorBlockEntity.INCOMING_RANGE);
		for (Map.Entry<String, Integer> e : ranges.entrySet()) {
			JsonObject sound = json("sounds.json").getAsJsonObject(e.getKey()).getAsJsonArray("sounds").get(0).getAsJsonObject();
			assertEquals(e.getValue(), sound.get("attenuation_distance").getAsInt(), e.getKey());
		}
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
