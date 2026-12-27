package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.util.Map;
import net.blockflight.payload.Loadout;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FrameSpecsTest {
	private static final Gson GSON = new Gson();

	@AfterEach
	void backToDefaults() {
		FrameSpecs.reset();
	}

	@Test
	void defaultsAreThePresets() {
		// So the physics of every frame is what it was before frames became editable.
		for (Frame f : Frame.values()) {
			DroneProfile preset = f.defaultHardware();
			DroneProfile flown = f.hardware();
			assertEquals(preset.name, flown.name);
			assertEquals(GSON.toJson(FrameSpec.of(preset)), GSON.toJson(FrameSpec.of(flown)), f.label);
			assertEquals(GSON.toJson(new DroneProfile().withHardware(preset)), GSON.toJson(new DroneProfile().withHardware(flown)), f.label);
			assertEquals(f.defaultMaxPayloadGrams, f.maxPayloadGrams(), 1e-9);
		}
	}

	@Test
	void theServersFramesAreFlownUntilReset() {
		DroneProfile before = Frame.FIVE.hardware();
		Map<String, FrameSpec> specs = FrameSpecs.parse("{\"5in\": {\"massGrams\": 800, \"batteryCells\": 4, \"batteryCapacityMah\": 1500},"
			+ " \"3in\": {\"maxPayloadGrams\": 300}}");
		FrameSpecs.set(specs);
		assertNotSame(before, Frame.FIVE.hardware(), "a new object, so cached profiles notice");
		assertEquals(800, Frame.FIVE.hardware().massGrams, 1e-9);
		assertEquals("4S 1500 mAh", Frame.FIVE.packName());
		assertEquals(250, Frame.THREE.hardware().massGrams, 1e-9);
		assertTrue(Frame.THREE.carriesPayload());
		Warhead one = Warhead.of(WarheadType.HE, 1);
		assertNull(Loadout.canMount(Frame.THREE, false, one, false));
		assertEquals(Loadout.Problem.TOO_HEAVY, Loadout.canMount(Frame.THREE, false, Warhead.of(WarheadType.HE, 2), false));

		// The map isn't kept: changing it later doesn't change what's flown.
		specs.get("5in").massGrams = 5;
		assertEquals(800, Frame.FIVE.hardware().massGrams, 1e-9);

		FrameSpecs.reset();
		assertEquals(650, Frame.FIVE.hardware().massGrams, 1e-9);
		assertFalse(Frame.THREE.carriesPayload());
		assertEquals(Loadout.Problem.NO_PAYLOAD, Loadout.canMount(Frame.THREE, false, one, false));
	}

	@Test
	void jsonRoundTrips() {
		Map<String, FrameSpec> specs = FrameSpecs.parse("{\"7in\": {\"waterproof\": true, \"gravity\": 4.5}}");
		Map<String, FrameSpec> back = FrameSpecs.parse(FrameSpecs.toJson(specs));
		assertEquals(GSON.toJson(specs), GSON.toJson(back));
		assertTrue(back.get("7in").waterproof);
		assertEquals(4.5, back.get("7in").gravity, 1e-9);
		// Missing frames are filled in.
		assertEquals(GSON.toJson(FrameSpecs.defaults()), GSON.toJson(FrameSpecs.parse(FrameSpecs.toJson(null))));
	}

	@Test
	void nanFallsBackToTheDefault() {
		FrameSpec spec = FrameSpec.defaults(Frame.SEVEN);
		spec.massGrams = Double.NaN;
		spec.airFriction = Double.POSITIVE_INFINITY;
		spec.sanitize(FrameSpec.defaults(Frame.SEVEN));
		assertEquals(1050, spec.massGrams, 1e-9);
		assertEquals(0.45, spec.airFriction, 1e-9);
	}

	@Test
	void aMissingOrUnknownVtxIsTheFramesOwn() {
		Map<String, FrameSpec> specs = FrameSpecs.parse("{\"3in\": {\"vtx\": \"1g3\"}, \"5in\": {\"vtx\": \"9000w\"}, \"7in\": {}}");
		assertEquals(Vtx.GHZ1_3, specs.get("3in").vtx());
		assertEquals(Vtx.MW400, specs.get("5in").vtx());
		assertEquals(Vtx.W1, specs.get("7in").vtx());
		assertEquals(Vtx.W1, specs.get("10in").vtx());
		FrameSpecs.set(specs);
		assertEquals(Vtx.GHZ1_3, Frame.THREE.vtx());
		assertEquals("1g3", specs.get("3in").copy().vtx, "copied with the rest");
		FrameSpecs.reset();
		assertEquals(Vtx.MW25, Frame.THREE.vtx());
	}
}
