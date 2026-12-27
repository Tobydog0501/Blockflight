package net.blockflight.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The blocks' files that tools/gen_data.py wrote. A mistake in them doesn't stop the game, it only shows in it. */
class BlockFilesTest {
	private static final List<String> BLOCKS = List.of("drone_jammer", "drone_radar", "radar_screen", "drone_alarm", "drone_interceptor", "antenna_mast", "drone_net");

	private static JsonObject json(String path) throws IOException {
		try (InputStream in = BlockFilesTest.class.getResourceAsStream(path)) {
			assertNotNull(in, path + " is missing");
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/** Every state of the interceptor is drawn, by exactly one model that exists. */
	@Test
	void everyStateOfTheInterceptorHasItsModel() throws IOException {
		JsonObject variants = json("/assets/blockflight/blockstates/drone_interceptor.json").getAsJsonObject("variants");
		int states = 0;
		for (String facing : new String[] {"north", "east", "south", "west"}) {
			for (String half : new String[] {"lower", "upper"}) {
				for (int missiles = 0; missiles <= 4; missiles++) {
					for (String powered : new String[] {"false", "true"}) {
						Set<String> state = Set.of("facing=" + facing, "half=" + half, "missiles=" + missiles, "powered=" + powered);
						List<Map.Entry<String, JsonElement>> fits = variants.entrySet().stream().filter(v -> state.containsAll(List.of(v.getKey().split(",")))).toList();
						assertEquals(1, fits.size(), "models for " + state);
						String model = fits.get(0).getValue().getAsJsonObject().get("model").getAsString().replace("blockflight:", "");
						assertTrue(model.endsWith(half.equals("upper") ? "_tubes_" + missiles : powered.equals("true") ? "_stand_on" : "_stand"), state + " has " + model);
						assertTrue(!json("/assets/blockflight/models/" + model + ".json").getAsJsonArray("elements").isEmpty(), model);
						states++;
					}
				}
			}
		}
		assertEquals(80, states);
	}

	/** Minecraft reads a loot table's conditions as "conditions", since 26 as "condition", and skips what it doesn't know: both have to say the same. */
	@Test
	void everyBlockDropsItselfInAllVersions() throws IOException {
		// In the jar for 1.20.1 the folder has its old name.
		String folder = BlockFilesTest.class.getResource("/data/blockflight/loot_table") != null ? "loot_table" : "loot_tables";
		for (String block : BLOCKS) {
			JsonObject pool = json("/data/blockflight/" + folder + "/blocks/" + block + ".json").getAsJsonArray("pools").get(0).getAsJsonObject();
			assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString(), block);
			assertEquals("minecraft:survives_explosion", pool.getAsJsonObject("condition").get("type").getAsString(), block);
			JsonObject entry = pool.getAsJsonArray("entries").get(0).getAsJsonObject();
			assertEquals("blockflight:" + block, entry.get("name").getAsString());
			boolean twoHalves = block.equals("drone_interceptor");
			assertEquals(twoHalves, entry.has("conditions"), block);
			assertEquals(twoHalves, entry.has("condition"), block);
			if (twoHalves) {
				// Only one half may drop it.
				assertEquals("lower", entry.getAsJsonArray("conditions").get(0).getAsJsonObject().getAsJsonObject("properties").get("half").getAsString());
				assertEquals("lower", entry.getAsJsonObject("condition").getAsJsonObject("state").get("half").getAsString());
			}
		}
	}
}
