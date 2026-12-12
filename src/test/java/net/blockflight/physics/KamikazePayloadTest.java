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
	void twoPowerAndThreeHundredGramsPerTnt() {
		int[] power = {2, 4, 6, 8, 10};
		for (int tnt = 1; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			int p = KamikazePayload.forTnt(tnt);
			assertEquals(power[tnt - 1], p, tnt + " TNT");
			assertEquals(300.0 * tnt, KamikazePayload.grams(p), 1e-9, tnt + " TNT");
		}
		assertEquals(5, KamikazePayload.MAX_TNT);
		// Kamikazes from before 0.3.4 count as 3 TNT.
		assertEquals(900, KamikazePayload.grams(KamikazePayload.DEFAULT_POWER), 1e-9);
	}

	@Test
	void powerIsClamped() {
		assertEquals(1, KamikazePayload.clamp(0));
		assertEquals(1, KamikazePayload.clamp(-5));
		assertEquals(10, KamikazePayload.clamp(99));
		assertEquals(1500, KamikazePayload.grams(99), 1e-9);
		assertEquals(10, KamikazePayload.forTnt(8));
		// The creative drone goes up to 500.
		assertEquals(500, KamikazePayload.CREATIVE_MAX_POWER);
		assertEquals(500, KamikazePayload.clamp(999, KamikazePayload.CREATIVE_MAX_POWER));
		assertEquals(300, KamikazePayload.clamp(300, KamikazePayload.CREATIVE_MAX_POWER));
		assertEquals(1, KamikazePayload.clamp(0, KamikazePayload.CREATIVE_MAX_POWER));
	}

	@Test
	void heavierPayloadMakesAHeavierSlowerDrone() {
		DroneProfile base = new DroneProfile();
		DroneProfile light = base.withPayload(KamikazePayload.grams(2));
		DroneProfile heavy = base.withPayload(KamikazePayload.grams(10));
		assertEquals(950, light.massGrams, 1e-9);
		assertEquals(2150, heavy.massGrams, 1e-9);
		assertEquals(base.angularResponseMs * Math.sqrt(2150 / 650.0), heavy.angularResponseMs, 1e-9);
		assertEquals(650, base.massGrams, 1e-9);
	}

	/** The hover throttles listed in the README, for the 5" Freestyle with 0..5 TNT and with the creative payload. */
	@Test
	void hoverThrottleGrowsWithThePayload() {
		long[] expected = {32, 39, 44, 49, 54, 58};
		for (int tnt = 0; tnt <= KamikazePayload.MAX_TNT; tnt++) {
			DroneProfile p = tnt == 0 ? Presets.freestyle5() : Presets.freestyle5().withPayload(KamikazePayload.grams(KamikazePayload.forTnt(tnt)));
			assertEquals(expected[tnt], Math.round(DronePhysics.hoverMotorFraction(p) * 100), tnt + " TNT");
		}
		DroneProfile creative = Presets.freestyle5().withPayload(KamikazePayload.CREATIVE_PAYLOAD_GRAMS);
		assertEquals(54, Math.round(DronePhysics.hoverMotorFraction(creative) * 100));
		// 3" Cinewhoop with 1, 3 and 5 TNT.
		long[] whoop = {55, 77, 94};
		for (int i = 0; i < 3; i++) {
			DroneProfile p = Presets.cinewhoop3().withPayload(KamikazePayload.grams(KamikazePayload.forTnt(1 + 2 * i)));
			assertEquals(whoop[i], Math.round(DronePhysics.hoverMotorFraction(p) * 100), (1 + 2 * i) + " TNT on a cinewhoop");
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
				// "ns:id", or {"item": "ns:id"} in the 1.21.1 and 1.20.1 builds' converted recipes.
				String id = e.isJsonObject() ? e.getAsJsonObject().get("item").getAsString() : e.getAsString();
				if (id.equals("blockflight:drone")) drones++;
				else if (id.equals("minecraft:tnt")) tntIn++;
				else throw new AssertionError("unexpected ingredient " + id);
			}
			assertEquals(1, drones);
			assertEquals(tnt, tntIn);
			JsonObject result = recipe.getAsJsonObject("result");
			// 1.20.1 (Forge) names the result "item" and its data "nbt".
			String id = (result.has("id") ? result.get("id") : result.get("item")).getAsString();
			JsonObject data = result.has("components") ? result.getAsJsonObject("components") : result.getAsJsonObject("nbt");
			assertEquals("blockflight:kamikaze_drone", id);
			assertEquals(KamikazePayload.forTnt(tnt), data.get("blockflight:payload").getAsInt());
		}
		assertNull(recipe(KamikazePayload.MAX_TNT + 1));
	}

	private static JsonObject recipe(int tnt) throws IOException {
		String name = tnt == 1 ? "kamikaze_drone" : "kamikaze_drone_" + tnt + "_tnt";
		// "recipes/" in the 1.20.1 build.
		InputStream in = KamikazePayloadTest.class.getResourceAsStream("/data/blockflight/recipe/" + name + ".json");
		if (in == null) in = KamikazePayloadTest.class.getResourceAsStream("/data/blockflight/recipes/" + name + ".json");
		if (in == null) return null;
		try (InputStream stream = in) {
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}
}
