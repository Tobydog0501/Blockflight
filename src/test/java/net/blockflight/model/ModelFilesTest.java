package net.blockflight.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import net.blockflight.entity.DroneHitboxes;
import net.blockflight.entity.DroneHitboxes.Hanging;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The models that tools/gen_models.py wrote: they can be read, have what the game draws, and fit the drone's hitboxes. */
class ModelFilesTest {
	private static final List<String> ITEMS = List.of("radio", "goggles", "handheld_jammer", "vtx_1w", "vtx_1g3", "fiber_spool", "spare_props", "radar_map", "handheld_radar",
		"interceptor_missile", "direction_finder", "drone_crew", "lipo_3in", "lipo_5in", "lipo_7in", "lipo_10in");
	private static final String[] BLADES = {"100", "92", "82", "70", "58", "46", "34", "24", "15"};
	private static final double CM = 0.01;
	/** The underside of a 5", and the bombs of a dropper (client/render/DroneMesh.java). */
	private static final float BELLY = -1.5F;
	private static final float SLOT_FRONT = -4.8F;
	private static final float SLOT_STEP = 2.4F;

	/** The list of models names every file, and each only once. */
	@Test
	void theListIsComplete() throws Exception {
		TreeSet<String> files = new TreeSet<>();
		try (var folder = Files.list(Path.of(ModelFilesTest.class.getResource("/assets/blockflight/meshes").toURI()))) {
			folder.forEach(p -> files.add(p.getFileName().toString().replace(".obj", "")));
		}
		assertEquals(files, new TreeSet<>(ObjModel.all()));
		assertEquals(files.size(), ObjModel.all().size());
		assertTrue(files.containsAll(ITEMS));
	}

	private static BufferedImage texture(String path) throws IOException {
		try (InputStream in = ModelFilesTest.class.getResourceAsStream("/assets/blockflight/textures/" + path + ".png")) {
			assertNotNull(in, path);
			return ImageIO.read(in);
		}
	}

	@Test
	void everyModelIsSound() throws IOException {
		for (String name : ObjModel.all()) {
			ObjModel m = ObjModel.load(name);
			BufferedImage image = texture("entity/" + m.texture);
			for (String map : new String[] {"_n", "_s"}) {
				BufferedImage other = texture("entity/" + m.texture + map);
				assertEquals(image.getWidth() + "x" + image.getHeight(), other.getWidth() + "x" + other.getHeight(), name + map);
			}
			assertTrue(m.size > 1 && m.size < 200, name + ": " + m.size);
			for (Map.Entry<String, ObjModel.Part> e : m.parts().entrySet()) {
				ObjModel.Part part = e.getValue();
				String what = name + "/" + e.getKey();
				for (int f = 0; f < part.faces(); f++) {
					Vector3f n = new Vector3f(part.normals[3 * f], part.normals[3 * f + 1], part.normals[3 * f + 2]);
					assertEquals(1, n.length(), 0.01, what + " normal of face " + f);
					Vector3f[] c = new Vector3f[4];
					for (int k = 0; k < 4; k++) {
						int i = (4 * f + k) * ObjModel.STRIDE;
						c[k] = new Vector3f(part.corners[i], part.corners[i + 1], part.corners[i + 2]);
						assertTrue(part.corners[i + 3] >= 0 && part.corners[i + 3] <= 1 && part.corners[i + 4] >= 0 && part.corners[i + 4] <= 1, what + " texture");
						assertTrue(part.corners[i + 5] > 0.2 && part.corners[i + 5] <= 1, what + " shade " + part.corners[i + 5]);
					}
					// Its corners go counterclockwise seen from outside, or it would only show from inside.
					Vector3f across = new Vector3f(c[2]).sub(c[0]).cross(new Vector3f(c[3]).sub(c[1]));
					assertTrue(across.length() > 1e-5, what + " has no size: face " + f);
					assertTrue(across.normalize().dot(n) > 0.95, what + " is inside out: face " + f);
				}
			}
		}
	}

	/** What the game asks for by name is there (it draws nothing for a part that's missing). */
	@Test
	void everyPartIsThere() {
		for (Frame f : Frame.values()) {
			for (String far : new String[] {"", "_far"}) {
				ObjModel m = ObjModel.load("drone_" + f.id + far);
				List<String> parts = new ArrayList<>(List.of("frame", "arms", "legs", "camera", "bell", "pack"));
				if (far.isEmpty()) parts.addAll(List.of("feet", "glow"));
				for (String b : BLADES) parts.add("blade_" + b);
				for (Vtx v : Vtx.values()) parts.add("vtx_" + v.id);
				for (String p : parts) assertTrue(m.part(p).faces() > 0, f + far + " has no " + p);
				assertEquals(3, m.pivot("motor").length);
				assertEquals(3, m.pivot("camera").length);
			}
		}
		for (String name : new String[] {"payloads", "payloads_far"}) {
			ObjModel m = ObjModel.load(name);
			for (String p : new String[] {"dropper", "dummy", "scout"}) assertTrue(m.part(p).faces() > 0, name + " has no " + p);
			for (WarheadType t : WarheadType.values()) {
				for (String p : new String[] {t.id, t.id + "_creative", "bomb_" + t.id, "bomb_" + t.id + "_creative"}) assertTrue(m.part(p).faces() > 0, name + " has no " + p);
			}
		}
		for (String name : ITEMS) assertTrue(ObjModel.load(name).part("item").faces() > 0, name);
		assertTrue(ObjModel.load("goggles").part("worn").faces() > 0);
		assertTrue(ObjModel.load("radar_antenna").part("antenna").faces() > 0);
		for (int i = 0; i < 8; i++) assertTrue(ObjModel.load("alarm_light").part("side_" + i).faces() > 0, "side " + i);
	}

	/** Broken blades get shorter and shorter, down to a stump. */
	@Test
	void brokenBladesAreShorter() {
		for (Frame f : Frame.values()) {
			ObjModel m = ObjModel.load("drone_" + f.id);
			float whole = m.part("blade_100").bounds()[3];
			float last = Float.MAX_VALUE;
			for (String b : BLADES) {
				float length = m.part("blade_" + b).bounds()[3];
				assertTrue(length < last, f + " blade " + b);
				assertEquals(Integer.parseInt(b) / 100F, length / whole, 0.08F, f + " blade " + b);
				last = length;
			}
		}
	}

	private static int faces(ObjModel m, String antenna) {
		int n = 0;
		for (String p : new String[] {"frame", "arms", "legs", "feet", "camera", "pack", "glow", antenna}) n += m.part(p).faces();
		return n + 4 * (m.part("bell").faces() + 3 * m.part("blade_100").faces());
	}

	/** As many faces as a gun of TaCZ, and few far away. */
	@Test
	void theyStayCheapToDraw() {
		for (Frame f : Frame.values()) {
			for (Vtx v : Vtx.values()) {
				int near = faces(ObjModel.load("drone_" + f.id), "vtx_" + v.id);
				int far = faces(ObjModel.load("drone_" + f.id + "_far"), "vtx_" + v.id);
				assertTrue(near <= 2100, f + ": " + near);
				assertTrue(far <= 400, f + " far away: " + far);
			}
		}
		for (String name : ITEMS) {
			int n = Arrays.stream(new String[] {"item", "glow"}).mapToInt(p -> ObjModel.load(name).part(p).faces()).sum();
			assertTrue(n <= 1000, name + ": " + n);
		}
	}

	// ------------------------------------------------------------------ hitboxes

	/** The box around parts of a drone, in centimetres. */
	private static final class Reach {
		private final double[] box = {1e9, 1e9, 1e9, -1e9, -1e9, -1e9};

		private void add(ObjModel.Part part, Matrix4f at) {
			for (int i = 0; i < part.corners.length; i += ObjModel.STRIDE) {
				Vector3f p = at.transformPosition(new Vector3f(part.corners[i], part.corners[i + 1], part.corners[i + 2]));
				for (int a = 0; a < 3; a++) {
					box[a] = Math.min(box[a], p.get(a));
					box[a + 3] = Math.max(box[a + 3], p.get(a));
				}
			}
		}
	}

	private static Map<Integer, double[]> filled(Frame frame, WarheadType warhead, double grams, int bombs) {
		ObjModel m = ObjModel.load("drone_" + frame.id);
		ObjModel payloads = ObjModel.load("payloads");
		Map<Integer, double[]> out = new TreeMap<>();
		Reach body = new Reach();
		for (String p : new String[] {"frame", "pack"}) body.add(m.part(p), new Matrix4f());
		float[] eye = m.pivot("camera");
		body.add(m.part("camera"), new Matrix4f().translate(eye[0], eye[1], eye[2]).rotateX((float) Math.toRadians(30)));
		Matrix4f belly = new Matrix4f().scale(frame.modelScale).translate(0, BELLY, 0);
		if (warhead != null) {
			body.add(payloads.part(warhead.id), new Matrix4f(belly).scale((float) Math.cbrt(grams / 900)));
		} else if (bombs >= 0) {
			body.add(payloads.part("dropper"), belly);
			for (int i = 0; i < bombs; i++) {
				for (WarheadType t : WarheadType.values()) body.add(payloads.part("bomb_" + t.id), new Matrix4f(belly).translate(0, 0, SLOT_FRONT + i * SLOT_STEP));
			}
		}
		out.put(DroneHitboxes.FRAME, body.box);
		float reach = m.pivot("motor")[0];
		for (int i = 0; i < 4; i++) {
			Reach prop = new Reach();
			Matrix4f motor = new Matrix4f().translate(i % 2 == 0 ? -reach : reach, 0, i < 2 ? -reach : reach);
			// All the way round, as the prop turns.
			for (int a = 0; a < 360; a += 5) {
				Matrix4f turned = new Matrix4f(motor).rotateY((float) Math.toRadians(a));
				prop.add(m.part("bell"), turned);
				prop.add(m.part("blade_100"), turned);
			}
			out.put(i, prop.box);
		}
		return out;
	}

	/** How far (centimetres, on a 5") a part may stick out of its box, by side: x, y, z from and to. Bands and screws do a little, the pack's leads more, at the back. */
	private static final double[] OUT = {0.1, 0.1, 0.1, 0.1, 0.1, 0.9};
	/** How much room there may be in it: the frame's box is made for the widest one, a prop's also holds the motor's base and the end of the arm under it. */
	private static final double[] FRAME_ROOM = {0.6, 0.6, 1.3, 0.6, 1.3, 1.3};
	private static final double[] PROP_ROOM = {0.5, 1.6, 0.5, 0.5, 0.6, 0.5};

	/**
	 * A drone rests on its feet, and whatever hangs under it clears the ground: its legs get longer for a payload that wouldn't
	 * fit, but no longer than that takes.
	 */
	@Test
	void payloadsClearTheGround() {
		ObjModel payloads = ObjModel.load("payloads");
		StringBuilder bad = new StringBuilder();
		for (Frame frame : Frame.values()) {
			double feet = -DroneHitboxes.legs(frame) / CM;
			assertEquals(feet, ObjModel.load("drone_" + frame.id).part("feet").bounds()[1], 0.02, frame + " stands on its feet");
			assertEquals(feet, ObjModel.load("drone_" + frame.id + "_far").part("legs").bounds()[1], 0.15, frame + " stands on its legs far away");
			assertEquals(0, DroneHitboxes.longerLegs(frame, null, 0, -1), frame + " with nothing under it");
			for (int load = 0; load <= 3 * 9; load++) {
				// 0: a dropper with bombs, then each warhead with 1 to 8 TNT and the creative one's 1.2 kg. On every frame, as a server may allow it.
				WarheadType warhead = load == 0 ? null : WarheadType.values()[(load - 1) / 9];
				double grams = load == 0 ? 0 : (load - 1) % 9 == 8 ? 1200 : 300 * ((load - 1) % 9 + 1);
				float lowest = warhead != null ? payloads.part(warhead.id).bounds()[1] * (float) Math.cbrt(grams / 900)
					: Math.min(payloads.part("bomb_he").bounds()[1], Math.min(payloads.part("bomb_thermal").bounds()[1], payloads.part("bomb_ap").bounds()[1]));
				double longer = DroneHitboxes.longerLegs(frame, warhead, grams, load == 0 ? 5 : -1) / CM;
				double room = (BELLY + lowest) * frame.modelScale - (feet - longer);
				if (room < 0.15 * frame.modelScale || longer > 0 && room > 0.45 * frame.modelScale) {
					bad.append(String.format(Locale.ROOT, "%s, %s of %.0f g: legs %.2f cm longer, %.2f cm of room%n", frame, warhead, grams, longer, room));
				}
			}
		}
		assertTrue(bad.isEmpty(), "\n" + bad);
	}

	/** A dummy fits into the space of an HE warhead, and a Scout Component into its own, on every frame; both clear the ground. */
	@Test
	void dummyAndScoutFitTheirSpace() {
		for (String file : new String[] {"payloads", "payloads_far"}) {
			ObjModel payloads = ObjModel.load(file);
			for (Hanging hanging : new Hanging[] {Hanging.HE, Hanging.SCOUT}) {
				String part = hanging == Hanging.HE ? "dummy" : "scout";
				float[] got = payloads.part(part).bounds();
				DroneHitboxes.Box b = DroneHitboxes.carrying(Frame.FIVE, hanging, 900, 0, 0, false).boxes().get(0);
				double k = Frame.FIVE.modelScale * CM;
				String what = file + " " + part + " " + Arrays.toString(got) + " in " + b;
				assertTrue(got[0] * k >= b.x0() - 0.1 * k && got[3] * k <= b.x1() + 0.1 * k, what + " to the sides");
				assertTrue((BELLY + got[1]) * k >= b.y0() - 0.1 * k && (BELLY + got[1]) * k < b.y0() + 0.4 * k, what + " below");
				assertTrue(got[2] * k >= b.z0() - 0.1 * k && got[5] * k <= b.z1() + 0.1 * k, what + " lengthwise");
				for (Frame frame : Frame.values()) {
					double feet = DroneHitboxes.legs(frame) / CM + DroneHitboxes.legsCarrying(frame, hanging, 900, 0) / CM;
					assertTrue(feet > -(BELLY + got[1]) * frame.modelScale, what + ": on the ground under a " + frame);
				}
			}
		}
	}

	/** So can a spool of fiber at its tail, but for the fiber that hangs out of it. */
	@Test
	void theSpoolIsInTheHitbox() {
		for (Frame frame : Frame.values()) {
			if (!frame.carriesPayload()) continue;
			DroneHitboxes.Box b = DroneHitboxes.of(frame, null, 0, -1, 0, true).boxes().get(0);
			float[] spool = ObjModel.load("drone_" + frame.id).part("vtx_fiber").bounds();
			double k = frame.modelScale;
			assertTrue(spool[0] > b.x0() / CM - 0.1 * k && spool[3] < b.x1() / CM + 0.1 * k, frame + " to the sides");
			assertTrue(spool[1] > b.y0() / CM - 0.1 * k && spool[4] < b.y1() / CM + 0.1 * k, frame + " up and down");
			assertTrue(spool[5] > b.z1() / CM - 0.3 * k && spool[5] < b.z1() / CM + 2.6 * k, frame + " behind: " + spool[5] + " of " + b.z1() / CM);
		}
	}

	/** Where you see a drone you can hit it, whatever it carries, and hardly anywhere else. */
	@Test
	void theHitboxesFitTheModels() {
		StringBuilder bad = new StringBuilder();
		for (Frame frame : Frame.values()) {
			for (int load = -2; load < 7; load++) {
				if (load > -2 && !frame.carriesPayload()) continue;
				// -2: nothing, -1: an empty dropper, 0: a full one, then each warhead with 1 and with 8 TNT.
				WarheadType warhead = load >= 1 ? WarheadType.values()[(load - 1) / 2] : null;
				double grams = load >= 1 ? load % 2 == 1 ? 300 : 2400 : 0;
				int bombs = load == -1 ? 0 : load == 0 ? 5 : -1;
				Map<Integer, double[]> filled = filled(frame, warhead, grams, bombs);
				for (DroneHitboxes.Box b : DroneHitboxes.of(frame, warhead, grams, bombs, 0).boxes()) {
					double[] want = {b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()};
					double[] got = filled.get(b.part());
					boolean prop = b.part() != DroneHitboxes.FRAME;
					for (int a = 0; a < 6; a++) {
						double box = want[a] / CM / frame.modelScale;
						double model = got[a] / frame.modelScale;
						double inside = a < 3 ? model - box : box - model;
						if (inside < -OUT[a] || inside > (prop ? PROP_ROOM : FRAME_ROOM)[a]) {
							bad.append(String.format(Locale.ROOT, "%s, load %d, part %d, side %d: box %.2f, model %.2f%n", frame, load, b.part(), a, box, model));
						}
					}
				}
			}
		}
		assertTrue(bad.isEmpty(), "\n" + bad);
	}
}
