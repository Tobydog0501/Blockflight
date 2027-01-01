package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.Map;
import net.blockflight.model.ObjModel;
import net.blockflight.model.ObjModel.Part;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Draws a drone the way it looks right now ({@link DroneLook}) from its frame's model: the pack, the antenna of its video transmitter and the payload if they're
 * on it, the camera at its uptilt, the props turning and as broken as they are. There's a detailed model and a simple one for far away.
 */
public final class DroneMesh {
	/** How much of a blade is left in each of the model's blade parts (tools/models/parts.py, BROKEN). */
	private static final float[] LEFT = {1, 0.92F, 0.82F, 0.70F, 0.58F, 0.46F, 0.34F, 0.24F, 0.15F};
	private static final Map<Frame, DroneMesh> NEAR = new EnumMap<>(Frame.class);
	private static final Map<Frame, DroneMesh> FAR = new EnumMap<>(Frame.class);

	/** Up to this much motor output the blades can still be made out; from {@link #BLUR_FROM} on they start to blur into a disc. */
	private static final float BLADES_UNTIL = 0.12F;
	private static final float BLUR_FROM = 0.02F;
	private static final Identifier DISC = Mesh.texture("prop_disc");
	/** The colour of each frame's props (tools/models/mats.py, FRAME). */
	private static final int[] PROP_COLORS = {0x5CB352, 0xD23A2F, 0x3C86E0, 0xF2BC34};

	private final Frame size;
	private final Mesh mesh;
	private final Mesh payloads;
	private final Part frame;
	private final Part arms;
	private final Part legs;
	private final Part feet;
	private final Part camera;
	private final Part bell;
	private final Part pack;
	private final Part glow;
	private final Part[] blades = new Part[LEFT.length];
	private final Map<Vtx, Part> antennas = new EnumMap<>(Vtx.class);
	private final float[] cameraPivot;
	/** From the middle to a motor, along x and along z. */
	private final float reach;
	/** From a motor's axis to a blade's tip, and how high the middle of the blades is. */
	private final float radius;
	private final float propHeight;

	private DroneMesh(Frame size, boolean far) {
		this.size = size;
		mesh = Mesh.get("drone_" + size.id + (far ? "_far" : ""));
		payloads = Mesh.get(far ? "payloads_far" : "payloads");
		ObjModel m = mesh.model;
		frame = m.part("frame");
		arms = m.part("arms");
		legs = m.part("legs");
		feet = m.part("feet");
		camera = m.part("camera");
		bell = m.part("bell");
		pack = m.part("pack");
		glow = m.part("glow");
		for (int i = 0; i < LEFT.length; i++) blades[i] = m.part("blade_" + Math.round(LEFT[i] * 100));
		for (Vtx v : Vtx.values()) antennas.put(v, m.part("vtx_" + v.id));
		cameraPivot = m.pivot("camera");
		reach = m.pivot("motor")[0];
		float[] b = blades[0].bounds();
		radius = b[3];
		propHeight = (b[1] + b[4]) / 2;
	}

	public static DroneMesh of(Frame frame, boolean far) {
		return (far ? FAR : NEAR).computeIfAbsent(frame, f -> new DroneMesh(f, far));
	}

	/** How many centimetres across, from prop tip to prop tip: that becomes one block for an item. */
	public float width() {
		return mesh.model.size;
	}

	/** Draws it with its middle at the pose's origin, where one unit is one centimetre. */
	public void draw(DroneLook look, PoseStack pose, Mesh.Sink sink, int light, int overlay) {
		sink.draw(pose, Mesh.solid(mesh.texture), (p, out) -> solid(look, Mesh.At.of(p), out, light, overlay, 0));
		if (look.warhead != null || look.dropper || look.scout) {
			sink.draw(pose, Mesh.solid(payloads.texture), (p, out) -> payload(look, Mesh.At.of(p), out, light, overlay, 0));
		}
		if (look.motor > BLUR_FROM) {
			sink.draw(pose, Mesh.seeThrough(DISC), (p, out) -> discs(look, Mesh.At.of(p), out, light, overlay));
		}
	}

	/** Everything but the payload and the blur of the props. {@code color}: all of it in one colour, or 0. */
	private void solid(DroneLook look, Mesh.At at, VertexConsumer out, int light, int overlay, int color) {
		Mesh.draw(frame, at, out, light, overlay, color);
		Mesh.draw(arms, at, out, light, overlay, color);
		legs(look.longerLegs, at, out, light, overlay, color);
		Mesh.draw(camera, at.move(cameraPivot).turnX((float) Math.toRadians(look.cameraAngle)), out, light, overlay, color);
		Mesh.draw(antennas.get(look.vtx), at, out, light, overlay, color);
		if (look.pack) {
			Mesh.draw(pack, at, out, light, overlay, color);
			Mesh.draw(glow, at, out, Mesh.FULL_BRIGHT, overlay, color);
		}
		for (int i = 0; i < 4; i++) {
			Mesh.At motor = motor(at, i, look);
			Mesh.draw(bell, motor, out, light, overlay, color);
			if (look.motor >= BLADES_UNTIL) continue;
			for (int b = 0; b < 3; b++) {
				Part blade = blades[broken(DroneState.bladeLength(look.props[i], i, b))];
				// The blades are made for props that turn counterclockwise; the other two have the mirror image.
				Mesh.At turned = turnsLeft(i) ? motor : motor.mirror();
				Mesh.draw(blade, turned.turnY(b * (float) (Math.PI * 2 / 3)), out, light, overlay, color);
			}
		}
	}

	/** The legs, this much longer than normal: their struts are stretched down from the arms, and the feet go with them. */
	private void legs(float longer, Mesh.At at, VertexConsumer out, int light, int overlay, int color) {
		float[] b = legs.bounds();
		float top = b[4];
		Mesh.At strut = longer == 0 ? at : at.move(0, top, 0).stretch(1 + longer / (top - b[1])).move(0, -top, 0);
		Mesh.draw(legs, strut, out, light, overlay, color);
		Mesh.draw(feet, longer == 0 ? at : at.move(0, -longer, 0), out, light, overlay, color);
	}

	/** Diagonal motors turn the same way. */
	private static boolean turnsLeft(int motor) {
		return motor == 0 || motor == 3;
	}

	private Mesh.At motor(Mesh.At at, int i, DroneLook look) {
		return at.move(i % 2 == 0 ? -reach : reach, 0, i < 2 ? -reach : reach).turnY((turnsLeft(i) ? 1 : -1) * look.propAngle + i);
	}

	/** Which blade part has about this much left; a chipped blade never looks whole. */
	private static int broken(float length) {
		if (length >= 1) return 0;
		int best = 1;
		for (int i = 2; i < LEFT.length; i++) {
			if (Math.abs(LEFT[i] - length) < Math.abs(LEFT[best] - length)) best = i;
		}
		return best;
	}

	/** Props that turn too fast to see: a disc each, as wide as the longest blade that's left. */
	private void discs(DroneLook look, Mesh.At at, VertexConsumer out, int light, int overlay) {
		float strength = Mth.clamp((look.motor - BLUR_FROM) / (BLADES_UNTIL - BLUR_FROM), 0, 1);
		for (int i = 0; i < 4; i++) {
			float longest = 0;
			float sum = 0;
			for (int b = 0; b < 3; b++) {
				float l = DroneState.bladeLength(look.props[i], i, b);
				longest = Math.max(longest, l);
				sum += l / 3;
			}
			int alpha = (int) (255 * strength * (0.35F + 0.65F * sum));
			int argb = alpha << 24 | PROP_COLORS[size.ordinal()];
			float r = radius * longest;
			// The blur follows the blades, only slower, or it would seem to stand still or run backwards.
			Mesh.At disc = at.move(i % 2 == 0 ? -reach : reach, propHeight, i < 2 ? -reach : reach).turnY((turnsLeft(i) ? 1 : -1) * look.propAngle * 0.31F + i);
			float ny = disc.normal().m11();
			for (int k = 0; k < 4; k++) {
				float x = k == 0 || k == 1 ? -r : r;
				float z = k == 1 || k == 2 ? r : -r;
				var m = disc.pose();
				Mesh.corner(out, m.m00() * x + m.m20() * z + m.m30(), m.m01() * x + m.m21() * z + m.m31(), m.m02() * x + m.m22() * z + m.m32(), argb,
					k == 0 || k == 1 ? 0 : 1, k == 1 || k == 2 ? 1 : 0, overlay, light, disc.normal().m10(), ny, disc.normal().m12());
			}
		}
	}

	// ------------------------------------------------------------------ payload

	/** The underside of a 5" where the payload hangs (DroneHitboxes.BELLY). */
	private static final float BELLY = -1.5F;
	private static final float SLOT_FRONT = -4.8F;
	private static final float SLOT_STEP = 2.4F;

	/** What hangs under it. The payloads are made for a 5" and grow with the frame. */
	private void payload(DroneLook look, Mesh.At at, VertexConsumer out, int light, int overlay, int color) {
		Mesh.At belly = at.scale(size.modelScale).move(0, BELLY, 0);
		if (look.warhead != null) {
			Mesh.draw(payloads.model.part(look.warhead), belly.scale(look.payloadScale), out, light, overlay, color);
		} else if (look.scout) {
			Mesh.draw(payloads.model.part("scout"), belly, out, light, overlay, color);
		} else if (look.dropper) {
			Mesh.draw(payloads.model.part("dropper"), belly, out, light, overlay, color);
			for (int slot = 0; slot < look.bombs.length; slot++) {
				Mesh.draw(payloads.model.part("bomb_" + look.bombs[slot]), belly.move(0, 0, SLOT_FRONT + slot * SLOT_STEP), out, light, overlay, color);
			}
		}
	}

	/** The outline of a glowing drone, in one colour. */
	//? if >=1.21.11 {
	public void outline(DroneLook look, PoseStack pose, Mesh.Sink sink, int argb) {
		Mesh.solid(mesh.texture).outline().ifPresent(type -> sink.draw(pose, type, (p, out) -> solid(look, Mesh.At.of(p), out, Mesh.FULL_BRIGHT, 0, argb)));
		Mesh.solid(payloads.texture).outline().ifPresent(type -> sink.draw(pose, type, (p, out) -> payload(look, Mesh.At.of(p), out, Mesh.FULL_BRIGHT, 0, argb)));
	}
	//?}
}
