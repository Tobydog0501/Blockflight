package net.blockflight.entity;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * Where a drone can be hit: five boxes that fit the quad you see and turn with it. One is the main frame with its battery,
 * camera and payload; the others are the props, each with its motor and the end of its arm. A prop that's gone has none.
 * Measured from the drones' models (assets/blockflight/meshes; ModelFilesTest checks that they still fit). Legs, wires and
 * antennas stick out.
 *
 * <p>The boxes are in blocks from the quad's centre, along its own axes: right +X, up +Y, nose -Z. Points are from the centre
 * too, but along the world's axes, so everything that takes one takes the quad's attitude as well.
 */
public final class DroneHitboxes {
	/** A {@link Box#part} that isn't a prop (those are 0..3, like {@link net.blockflight.physics.DroneState#FRONT_LEFT}). */
	public static final int FRAME = -1;
	/** What {@link #partOn} says when there's no part on a line. */
	public static final int NONE = -2;

	/** One unit of the model (a centimetre on a 5") in blocks. */
	private static final double UNIT = 0.01;
	/** Model units from the centre to a motor, along X and along Z, and from there to the tip of a blade. */
	private static final double ARM = 8.5;
	private static final double BLADE = 6.3;
	/** From the underside of a motor to the top of its prop. */
	private static final double MOTOR_LOW = -1.35;
	private static final double PROP_HIGH = 2.15;
	/** The underside of the frame, where a payload hangs. */
	private static final double BELLY = -1.5;
	/** A fiber spool at the tail: how far it reaches to the sides, down and back (tools/models/parts.py, spool). */
	private static final double SPOOL_WIDE = 2.2;
	private static final double SPOOL_LOW = -2.6;
	private static final double SPOOL_BACK = 11.1;
	/** The weight (g) a warhead's model is drawn for; its volume follows its weight. */
	private static final double WARHEAD_GRAMS = 900;
	/** Room between a payload and the ground the drone stands on, for which its legs get longer. */
	private static final double CLEARANCE = 0.3;
	/** Halvings when looking for the nearest part, plenty for blocks. */
	private static final int NEAREST_STEPS = 20;

	/** The box of one part: {@link #FRAME}, or a prop. */
	public record Box(int part, double x0, double y0, double z0, double x1, double y1, double z1) {
	}

	/** What hangs under the frame, in the one place there is for it. A Dummy Payload has the shape of an HE warhead. */
	public enum Hanging {
		NOTHING, HE, THERMAL, AP, DROPPER, SCOUT;

		public static Hanging of(@Nullable WarheadType warhead) {
			return warhead == null ? NOTHING : switch (warhead) {
				case HE -> HE;
				case THERMAL -> THERMAL;
				case AP -> AP;
			};
		}

		private static Hanging of(@Nullable WarheadType warhead, int bombs) {
			return warhead == null && bombs >= 0 ? DROPPER : of(warhead);
		}
	}

	private final List<Box> boxes;
	private final double longerLegs;

	private DroneHitboxes(List<Box> boxes, double longerLegs) {
		this.boxes = List.copyOf(boxes);
		this.longerLegs = longerLegs;
	}

	/**
	 * @param warhead the warhead under the frame, or null
	 * @param payloadGrams its weight, which sets its size
	 * @param bombs warheads in the payload dropper, -1 for no dropper
	 * @param brokenProps bit i: prop i is gone
	 */
	public static DroneHitboxes of(Frame frame, @Nullable WarheadType warhead, double payloadGrams, int bombs, int brokenProps) {
		return of(frame, warhead, payloadGrams, bombs, brokenProps, false);
	}

	/** @param spool with a spool of fiber at its tail */
	public static DroneHitboxes of(Frame frame, @Nullable WarheadType warhead, double payloadGrams, int bombs, int brokenProps, boolean spool) {
		return carrying(frame, Hanging.of(warhead, bombs), payloadGrams, bombs, brokenProps, spool);
	}

	public static DroneHitboxes carrying(Frame frame, Hanging hanging, double payloadGrams, int bombs, int brokenProps, boolean spool) {
		double unit = UNIT * frame.modelScale;
		List<Box> boxes = new ArrayList<>(5);
		double[] body = body(hanging, payloadGrams, bombs);
		if (spool) {
			body[0] = Math.min(body[0], -SPOOL_WIDE);
			body[1] = Math.min(body[1], SPOOL_LOW);
			body[3] = Math.max(body[3], SPOOL_WIDE);
			body[5] = Math.max(body[5], SPOOL_BACK);
		}
		boxes.add(new Box(FRAME, body[0] * unit, body[1] * unit, body[2] * unit, body[3] * unit, body[4] * unit, body[5] * unit));
		for (int i = 0; i < 4; i++) {
			if ((brokenProps >> i & 1) != 0) continue;
			double x = i % 2 == 0 ? -ARM : ARM;
			double z = i < 2 ? -ARM : ARM;
			boxes.add(new Box(i, (x - BLADE) * unit, MOTOR_LOW * unit, (z - BLADE) * unit, (x + BLADE) * unit, PROP_HIGH * unit, (z + BLADE) * unit));
		}
		return new DroneHitboxes(boxes, legsCarrying(frame, hanging, payloadGrams, bombs));
	}

	/** The frame with what hangs under it, in model units: x, y, z from and to. */
	private static double[] body(Hanging hanging, double payloadGrams, int bombs) {
		double[] body = {-2, BELLY, -8.5, 2, 4, 6};
		double size = Math.cbrt(Math.max(0, payloadGrams) / WARHEAD_GRAMS);
		switch (hanging) {
			case HE -> hang(body, size, 1.5, 3, -10, 2);
			case THERMAL -> hang(body, size, 2, 4, -8, 1);
			case AP -> hang(body, size, 2, 4, -9, 2);
			case DROPPER -> hang(body, 1, 1, bombs > 0 ? 3.4 : 1, -6.5, 6.5);
			case SCOUT -> hang(body, 1, 1.4, 2.7, -7.6, -1.6);
			case NOTHING -> {
			}
		}
		return body;
	}

	/** Makes the frame's box reach around something hanging under it. */
	private static void hang(double[] body, double size, double halfWidth, double depth, double front, double back) {
		body[0] = Math.min(body[0], -halfWidth * size);
		body[1] = Math.min(body[1], BELLY - depth * size);
		body[2] = Math.min(body[2], front * size);
		body[3] = Math.max(body[3], halfWidth * size);
		body[5] = Math.max(body[5], back * size);
	}

	/** How far (blocks) below its centre a drone's feet are, with its normal legs. It rests on the ground at that height. */
	public static double legs(Frame frame) {
		return frame.defaultHardware().hitboxHeight() / 2;
	}

	/**
	 * How much longer (blocks) than normal the legs are, so that what hangs under the drone clears the ground: 0 if there's room
	 * for it. A dropper always has the legs for its bombs, or they would get shorter in flight with the last one gone. The
	 * parameters are those of {@link #of}.
	 */
	public static double longerLegs(Frame frame, @Nullable WarheadType warhead, double payloadGrams, int bombs) {
		return legsCarrying(frame, Hanging.of(warhead, bombs), payloadGrams, bombs);
	}

	/** The same for anything that can hang there. */
	public static double legsCarrying(Frame frame, Hanging hanging, double payloadGrams, int bombs) {
		if (hanging == Hanging.NOTHING) {
			return 0;
		}
		double lowest = -body(hanging, payloadGrams, Math.max(1, bombs))[1];
		return Math.max(0, (lowest + CLEARANCE) * UNIT * frame.modelScale - legs(frame));
	}

	/** {@link #longerLegs(Frame, WarheadType, double, int)} of this drone. */
	public double longerLegs() {
		return longerLegs;
	}

	/** How wide the drone is (blocks) from prop tip to prop tip. */
	public static float width(Frame frame) {
		return (float) (2 * (ARM + BLADE) * UNIT * frame.modelScale);
	}

	/**
	 * How much of its health (0..1) a prop loses to a shot. An arrow, bolt or trident is as thick as a blade is wide and
	 * breaks it off; anything else takes a tenth per point of damage, and at least that.
	 */
	public static float propLoss(boolean arrow, float damage) {
		return arrow || !Float.isFinite(damage) ? 1 : Math.max(0.1F, Math.min(1, damage / 10));
	}

	/** How far (blocks) from its middle the drone reaches, however it's turned. */
	double reach() {
		double far = 0;
		for (Box b : boxes) {
			double x = Math.max(-b.x0, b.x1);
			double y = Math.max(-b.y0, b.y1);
			double z = Math.max(-b.z0, b.z1);
			far = Math.max(far, Math.sqrt(x * x + y * y + z * z));
		}
		return far;
	}

	/** The boxes, the frame's first. */
	public List<Box> boxes() {
		return boxes;
	}

	/** The box lined up with the world that just holds all parts: x, y, z from and to. */
	public double[] bounds(Quaterniondc rot) {
		Vector3d x = rot.transform(new Vector3d(1, 0, 0));
		Vector3d y = rot.transform(new Vector3d(0, 1, 0));
		Vector3d z = rot.transform(new Vector3d(0, 0, 1));
		double inf = Double.POSITIVE_INFINITY;
		double[] out = {inf, inf, inf, -inf, -inf, -inf};
		for (Box b : boxes) {
			for (int i = 0; i < 3; i++) {
				double middle = (x.get(i) * (b.x0 + b.x1) + y.get(i) * (b.y0 + b.y1) + z.get(i) * (b.z0 + b.z1)) / 2;
				double half = (Math.abs(x.get(i)) * (b.x1 - b.x0) + Math.abs(y.get(i)) * (b.y1 - b.y0) + Math.abs(z.get(i)) * (b.z1 - b.z0)) / 2;
				out[i] = Math.min(out[i], middle - half);
				out[i + 3] = Math.max(out[i + 3], middle + half);
			}
		}
		return out;
	}

	/**
	 * How far along the line from {@code from} to {@code to} (0..1) it first gets into a part, each {@code margin} bigger on
	 * all sides. 0 if it starts inside one, -1 if it misses them all.
	 */
	public double firstHit(Quaterniondc rot, double margin, Vector3dc from, Vector3dc to) {
		Vector3d a = rot.transformInverse(from, new Vector3d());
		Vector3d way = rot.transformInverse(to, new Vector3d()).sub(a);
		double first = -1;
		for (Box b : boxes) {
			double t = enter(b, margin, a, way);
			if (t >= 0 && (first < 0 || t < first)) first = t;
		}
		return first;
	}

	/**
	 * The part a shot along this line hits: the first one it goes through. If it misses them all it still hits, as it's thicker
	 * than a line, the one it passes closest to if that's within {@code reach}. {@link #NONE} if there is none.
	 */
	public int partOn(Quaterniondc rot, Vector3dc from, Vector3dc to, double reach) {
		Vector3d a = rot.transformInverse(from, new Vector3d());
		Vector3d way = rot.transformInverse(to, new Vector3d()).sub(a);
		int part = NONE;
		double first = Double.POSITIVE_INFINITY;
		for (Box b : boxes) {
			double t = enter(b, 0, a, way);
			if (t >= 0 && t < first) {
				first = t;
				part = b.part;
			}
		}
		if (part != NONE) {
			return part;
		}
		double nearest = Double.POSITIVE_INFINITY;
		for (Box b : boxes) {
			if (enter(b, Math.min(reach, nearest), a, way) < 0) continue; // further off than the last one
			double miss = 0;
			double hit = Math.min(reach, nearest);
			for (int i = 0; i < NEAREST_STEPS; i++) {
				double middle = (miss + hit) / 2;
				if (enter(b, middle, a, way) >= 0) hit = middle;
				else miss = middle;
			}
			if (hit < nearest) {
				nearest = hit;
				part = b.part;
			}
		}
		return part;
	}

	/** Where (0..1) a line from {@code a} along {@code way} gets into a box, {@code margin} bigger on all sides; -1 if it doesn't. */
	private static double enter(Box b, double margin, Vector3d a, Vector3d way) {
		double in = 0;
		double out = 1;
		for (int i = 0; i < 3; i++) {
			double lo = (i == 0 ? b.x0 : i == 1 ? b.y0 : b.z0) - margin - a.get(i);
			double hi = (i == 0 ? b.x1 : i == 1 ? b.y1 : b.z1) + margin - a.get(i);
			double d = way.get(i);
			if (Math.abs(d) < 1e-12) {
				if (lo > 0 || hi < 0) return -1;
				continue;
			}
			in = Math.max(in, Math.min(lo / d, hi / d));
			out = Math.min(out, Math.max(lo / d, hi / d));
		}
		return in <= out ? in : -1;
	}
}
