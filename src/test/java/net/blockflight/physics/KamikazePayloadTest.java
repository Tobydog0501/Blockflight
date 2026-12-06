package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class KamikazePayloadTest {
	@Test
	void twoPowerAndTwoHundredGramsPerTnt() {
		int[] power = {2, 4, 6, 8, 10};
		for (int tnt = 1; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			int p = KamikazePayload.forTnt(tnt);
			assertEquals(power[tnt - 1], p, tnt + " TNT");
			assertEquals(200.0 * tnt, KamikazePayload.grams(p), 1e-9, tnt + " TNT");
		}
		assertEquals(5, KamikazePayload.MAX_TNT);
		// The payload every kamikaze carried before 0.3.4.
		assertEquals(600, KamikazePayload.grams(KamikazePayload.DEFAULT_POWER), 1e-9);
	}

	@Test
	void powerIsClamped() {
		assertEquals(1, KamikazePayload.clamp(0));
		assertEquals(1, KamikazePayload.clamp(-5));
		assertEquals(10, KamikazePayload.clamp(99));
		assertEquals(1000, KamikazePayload.grams(99), 1e-9);
		assertEquals(10, KamikazePayload.forTnt(8));
	}

	@Test
	void heavierPayloadMakesAHeavierSlowerDrone() {
		DroneProfile base = new DroneProfile();
		DroneProfile light = base.withPayload(KamikazePayload.grams(2));
		DroneProfile heavy = base.withPayload(KamikazePayload.grams(10));
		assertEquals(850, light.massGrams, 1e-9);
		assertEquals(1650, heavy.massGrams, 1e-9);
		assertEquals(base.angularResponseMs * Math.sqrt(1650 / 650.0), heavy.angularResponseMs, 1e-9);
		assertEquals(650, base.massGrams, 1e-9);
	}

	/** The hover throttles listed in the README, for the 5" Freestyle with 0..5 TNT. */
	@Test
	void hoverThrottleGrowsWithThePayload() {
		long[] expected = {32, 36, 41, 44, 48, 51};
		for (int tnt = 0; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			DroneProfile p = tnt == 0 ? Presets.freestyle5() : Presets.freestyle5().withPayload(KamikazePayload.grams(KamikazePayload.forTnt(tnt)));
			assertEquals(expected[tnt], Math.round(DronePhysics.hoverMotorFraction(p) * 100), tnt + " TNT");
		}
	}

	/** Each kamikaze recipe's TNT count must match the payload it gives. */
	@Test
	void recipesMatchTheirTnt() throws IOException {
		for (int tnt = 1; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			JsonObject recipe = recipe(tnt);
			assertNotNull(recipe, "no recipe for " + tnt + " TNT");
			int drones = 0;
			int tntIn = 0;
			for (JsonElement e : recipe.getAsJsonArray("ingredients")) {
				String id = e.getAsString();
				if (id.equals("blockflight:drone")) drones++;
				else if (id.equals("minecraft:tnt")) tntIn++;
				else throw new AssertionError("unexpected ingredient " + id);
			}
			assertEquals(1, drones);
			assertEquals(tnt, tntIn);
			JsonObject result = recipe.getAsJsonObject("result");
			assertEquals("blockflight:kamikaze_drone", result.get("id").getAsString());
			assertEquals(KamikazePayload.forTnt(tnt), result.getAsJsonObject("components").get("blockflight:payload").getAsInt());
		}
		assertNull(recipe(KamikazePayload.MAX_TNT + 1));
	}

	private static JsonObject recipe(int tnt) throws IOException {
		String name = tnt == 1 ? "kamikaze_drone" : "kamikaze_drone_" + tnt + "_tnt";
		try (InputStream in = KamikazePayloadTest.class.getResourceAsStream("/data/blockflight/recipe/" + name + ".json")) {
			return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}
}
