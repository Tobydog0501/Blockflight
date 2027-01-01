package net.blockflight.payload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.Frame;
import org.junit.jupiter.api.Test;

class WarheadTest {
	@Test
	void twoPowerAndThreeHundredGramsPerTnt() {
		for (int tnt = 1; tnt <= Warhead.MAX_TNT; tnt++) {
			Warhead w = Warhead.of(WarheadType.HE, tnt);
			assertEquals(2 * tnt, w.power());
			assertEquals(300.0 * tnt, w.grams(), 1e-9);
		}
		assertEquals(8, Warhead.of(WarheadType.AP, 99).tnt());
		assertEquals(1, Warhead.of(WarheadType.AP, 0).tnt());
		Warhead creative = Warhead.creative(WarheadType.THERMAL, 999);
		assertTrue(creative.isCreative());
		assertEquals(500, creative.power());
		assertEquals(1200, creative.grams(), 1e-9);
		assertEquals(0, creative.limitGrams(), 1e-9);
	}

	@Test
	void framesHaveTheirHardwareAndLimits() {
		assertFalse(Frame.THREE.carriesPayload());
		assertEquals(900, Frame.FIVE.maxPayloadGrams(), 1e-9);
		assertEquals(1500, Frame.SEVEN.maxPayloadGrams(), 1e-9);
		assertEquals(2400, Frame.TEN.maxPayloadGrams(), 1e-9);
		assertEquals("4S 650 mAh", Frame.THREE.packName());
		assertEquals("6S 1300 mAh", Frame.FIVE.packName());
		assertEquals("6S 3000 mAh", Frame.SEVEN.packName());
		assertEquals("6S 6000 mAh", Frame.TEN.packName());
		assertEquals(Frame.FIVE, Frame.byId("nonsense"));
		for (Frame f : Frame.values()) {
			assertEquals(f, Frame.byId(f.id));
		}
	}

	/** Empty, every frame hovers at about a third; fully loaded, the payload frames hover at about half. */
	@Test
	void hoverThrottleEmptyAndFullyLoaded() {
		long[] empty = {34, 32, 36, 35};
		long[] loaded = {-1, 49, 56, 52};
		for (Frame f : Frame.values()) {
			assertEquals(empty[f.ordinal()], Math.round(DronePhysics.hoverMotorFraction(f.hardware()) * 100), f.label + " empty");
			if (f.carriesPayload()) {
				DroneProfile full = f.hardware().withPayload(f.maxPayloadGrams());
				assertEquals(loaded[f.ordinal()], Math.round(DronePhysics.hoverMotorFraction(full) * 100), f.label + " loaded");
			}
		}
	}

	@Test
	void hardwareComesFromTheFrameAndTheRestFromThePilot() {
		DroneProfile mine = new DroneProfile();
		mine.massGrams = 5;
		mine.motorThrustGrams = 99999;
		mine.invincible = true;
		mine.batteryEnabled = false;
		mine.cameraAngle = 42;
		mine.throttleExpo = 0.3;
		DroneProfile flown = mine.withHardware(Frame.TEN.hardware());
		assertEquals(2000, flown.massGrams, 1e-9);
		assertEquals(4000, flown.motorThrustGrams, 1e-9);
		assertEquals(6000, flown.batteryCapacityMah, 1e-9);
		assertFalse(flown.invincible);
		assertTrue(flown.batteryEnabled);
		assertTrue(flown.propDamage);
		assertEquals(42, flown.cameraAngle, 1e-9);
		assertEquals(0.3, flown.throttleExpo, 1e-9);
		assertEquals(5, mine.massGrams, 1e-9, "the pilot's profile is left alone");

		// The server can make a frame invincible, waterproof, or turn the battery and prop damage off.
		DroneProfile hw = Frame.TEN.hardware().copy();
		hw.invincible = true;
		hw.waterproof = true;
		hw.batteryEnabled = false;
		hw.propDamage = false;
		DroneProfile easy = new DroneProfile().withHardware(hw);
		assertTrue(easy.invincible);
		assertTrue(easy.waterproof);
		assertFalse(easy.batteryEnabled);
		assertFalse(easy.propDamage);
	}

	@Test
	void loadoutRules() {
		Warhead three = Warhead.of(WarheadType.HE, 3);
		Warhead four = Warhead.of(WarheadType.HE, 4);
		assertEquals(Loadout.Problem.NO_PAYLOAD, Loadout.canMount(Frame.THREE, false, three, false));
		assertNull(Loadout.canMount(Frame.FIVE, false, three, false));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canMount(Frame.FIVE, false, four, false));
		assertNull(Loadout.canMount(Frame.SEVEN, false, four, false));
		assertEquals(Loadout.Problem.HAS_DROPPER, Loadout.canMount(Frame.TEN, true, three, false));
		// The creative warhead fits any payload frame.
		assertNull(Loadout.canMount(Frame.FIVE, false, Warhead.creative(WarheadType.AP, 500), false));
		assertEquals(Loadout.Problem.NO_PAYLOAD, Loadout.canFitDropper(Frame.THREE, false));
		assertEquals(Loadout.Problem.HAS_WARHEAD, Loadout.canFitDropper(Frame.FIVE, true));
		assertNull(Loadout.canFitDropper(Frame.FIVE, false));

		Warhead one = Warhead.of(WarheadType.HE, 1);
		// 5": three 1-TNT bombs (900 g) fit, a fourth doesn't.
		assertNull(Loadout.canLoad(Frame.FIVE, List.of(one, one), one, false));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canLoad(Frame.FIVE, List.of(one, one, one), one, false));
		// 10": five 1-TNT bombs fit, a sixth is one too many even though it isn't too heavy.
		assertNull(Loadout.canLoad(Frame.TEN, List.of(one, one, one, one), one, false));
		assertEquals(Loadout.Problem.DROPPER_FULL, Loadout.canLoad(Frame.TEN, List.of(one, one, one, one, one), one, false));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canLoad(Frame.TEN, List.of(four, four), one, false));
		assertEquals(100 + 900, Loadout.payloadGrams(null, List.of(one, one, one), false), 1e-9);
		assertEquals(900, Loadout.payloadGrams(three, null, false), 1e-9);
		assertEquals(0, Loadout.payloadGrams(null, null, false), 1e-9);
	}

	/** Each warhead recipe: its casing and as much TNT as the result says. */
	@Test
	void recipesMatchTheirTnt() throws IOException {
		String[] casing = {"minecraft:copper_ingot", "minecraft:redstone", "minecraft:iron_ingot"};
		for (WarheadType type : WarheadType.values()) {
			for (int tnt = 1; tnt <= Warhead.MAX_TNT; tnt++) {
				String name = type.id + "_warhead" + (tnt == 1 ? "" : "_" + tnt + "_tnt");
				JsonObject recipe = recipe(name);
				assertNotNull(recipe, "no recipe " + name);
				int casings = 0;
				int tntIn = 0;
				for (JsonElement e : recipe.getAsJsonArray("ingredients")) {
					// "ns:id", or {"item": "ns:id"} in the 1.21.1 and 1.20.1 builds' converted recipes.
					String id = e.isJsonObject() ? e.getAsJsonObject().get("item").getAsString() : e.getAsString();
					if (id.equals(casing[type.ordinal()])) casings++;
					else if (id.equals("minecraft:tnt")) tntIn++;
					else throw new AssertionError(name + ": unexpected ingredient " + id);
				}
				assertEquals(1, casings, name);
				assertEquals(tnt, tntIn, name);
				JsonObject result = recipe.getAsJsonObject("result");
				// 1.20.1 (Forge) names the result "item" and its data "nbt".
				String id = (result.has("id") ? result.get("id") : result.get("item")).getAsString();
				JsonObject data = result.has("components") ? result.getAsJsonObject("components") : result.getAsJsonObject("nbt");
				assertEquals("blockflight:" + type.id + "_warhead", id, name);
				assertEquals(tnt, data.get("blockflight:tnt").getAsInt(), name);
			}
			assertNull(recipe(type.id + "_warhead_9_tnt"));
		}
	}

	private static JsonObject recipe(String name) throws IOException {
		// "recipes/" in the 1.20.1 build.
		InputStream in = WarheadTest.class.getResourceAsStream("/data/blockflight/recipe/" + name + ".json");
		if (in == null) in = WarheadTest.class.getResourceAsStream("/data/blockflight/recipes/" + name + ".json");
		if (in == null) return null;
		try (InputStream stream = in) {
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	void aFiberSpoolTakesItsShareOfTheLimit() {
		Warhead one = Warhead.of(WarheadType.HE, 1);
		Warhead two = Warhead.of(WarheadType.HE, 2);
		Warhead three = Warhead.of(WarheadType.HE, 3);
		assertEquals(Loadout.Problem.NO_PAYLOAD, Loadout.canFitSpool(Frame.THREE, 0, null));
		assertNull(Loadout.canFitSpool(Frame.FIVE, 0, null));
		assertNull(Loadout.canFitSpool(Frame.FIVE, two.limitGrams(), null));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canFitSpool(Frame.FIVE, three.limitGrams(), null), "300 g next to 900 g is more than a 5\" lifts");
		assertNull(Loadout.canFitSpool(Frame.FIVE, 0, List.of(one, one)));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canFitSpool(Frame.FIVE, 0, List.of(one, one, one)));
		assertNull(Loadout.canMount(Frame.FIVE, false, two, true));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canMount(Frame.FIVE, false, three, true));
		assertNull(Loadout.canLoad(Frame.FIVE, List.of(one), one, true));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canLoad(Frame.FIVE, List.of(one, one), one, true));
		assertEquals(300, Loadout.payloadGrams(null, null, true), 1e-9);
		assertEquals(900, Loadout.payloadGrams(two, null, true), 1e-9);
	}

	/** A dummy weighs what a warhead with as much TNT does, and fits where that fits; a Scout Component fits everywhere. */
	@Test
	void dummiesAndScouts() {
		for (int n = DummyPayload.MIN_SAND; n <= DummyPayload.MAX_SAND; n++) {
			Warhead w = Warhead.of(WarheadType.HE, n);
			assertEquals(w.grams(), DummyPayload.grams(n));
			for (Frame f : Frame.values()) {
				for (boolean spool : new boolean[] {false, true}) {
					assertEquals(Loadout.canMount(f, false, w, spool), Loadout.canMount(f, false, DummyPayload.grams(n), spool), f + ", " + n + " sand");
				}
			}
		}
		assertEquals(300, DummyPayload.grams(-4));
		assertEquals(2400, DummyPayload.grams(99));
		assertEquals(Loadout.Problem.HAS_DROPPER, Loadout.canMount(Frame.TEN, true, 300, false));
		assertNull(Loadout.canMountScout(false));
		assertEquals(Loadout.Problem.HAS_DROPPER, Loadout.canMountScout(true));
	}
}
