package net.blockflight.physics;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/**
 * The box a quad collides with blocks as: the smallest one, lined up with the block grid, around a flat disc that tilts with
 * the quad ({@link DroneProfile#hitboxSize} wide, {@link DroneProfile#hitboxHeight} thick). On its side the quad is thin and
 * fits through a narrow gap; pitched over it is taller. Yaw makes no difference.
 *
 * <p>Turning changes the box, and that must never put it inside a block: sweeps ignore whatever a box already overlaps, so
 * the quad would fall through. Each {@link DronePhysics} has one of these, which sees to that every step: a quad that turns
 * against a block is pushed off it, and where there's no room to turn it doesn't.
 */
public final class TiltBox {
	/** Sweeps shorter than 1e-7 report no movement at all, so always look a little further than needed. */
	private static final double SKIN = 1e-6;

	private final Quaterniond rotBefore = new Quaterniond();
	private final Vector3d start = new Vector3d();
	/** Half the size of the box before and after the turn, and on the way there. */
	private final Vector3d before = new Vector3d();
	private final Vector3d after = new Vector3d();
	private final Vector3d now = new Vector3d();
	private final Vector3d sweep = new Vector3d();
	private final Vector3d moved = new Vector3d();

	/** Half the size of the box around a quad of this profile at this attitude. */
	public static Vector3d half(Quaterniondc rot, DroneProfile p, Vector3d dest) {
		double r = p.hitboxSize / 2.0;
		double h = p.hitboxHeight() / 2.0;
		rot.transform(dest.set(0, 1, 0));
		return dest.set(half(dest.x, r, h), half(dest.y, r, h), half(dest.z, r, h));
	}

	/** Half the size of a disc (radius r, half thickness h) along an axis its own axis has the component u on. */
	private static double half(double u, double r, double h) {
		return r * Math.sqrt(Math.max(0, 1 - u * u)) + h * Math.abs(u);
	}

	/** Call before the quad turns in a step. */
	void beforeTurn(DroneState s, DroneProfile p) {
		rotBefore.set(s.rot);
		half(s.rot, p, before);
	}

	/**
	 * Call after it turned. Makes room for the new box by moving the quad off what it grew into, or turns it back (and stops
	 * the spin) if there is none. A quad lying on the ground stays in contact with it while it flattens.
	 *
	 * @return half the size of the box from now on (valid until the next step)
	 */
	Vector3d afterTurn(DroneState s, DroneProfile p, Collider world) {
		half(s.rot, p, after);
		start.set(s.pos);
		before.min(after, now); // it gets thinner first, then wider
		if (!grow(s, 1, world) || !grow(s, 0, world) || !grow(s, 2, world)) {
			s.pos.set(start);
			s.rot.set(rotBefore);
			s.omega.zero();
			return after.set(before);
		}
		double drop = before.y - after.y;
		if (drop > 0 && s.onGround) {
			world.collide(s.pos, after, sweep.set(0, -(drop + SKIN), 0), moved);
			s.pos.y += Math.max(moved.y, -drop);
		}
		return after;
	}

	/** Widens the box along one axis, moving the quad if one side is in the way. False if there's no room. */
	private boolean grow(DroneState s, int axis, Collider world) {
		double d = after.get(axis) - now.get(axis);
		if (d <= 0) {
			return true;
		}
		double ahead = room(s, axis, 2 * d + SKIN, world);
		double behind = -room(s, axis, -(2 * d + SKIN), world);
		if (ahead + behind < 2 * d) {
			return false;
		}
		s.pos.setComponent(axis, s.pos.get(axis) + Math.min(Math.max(0, d - behind), ahead - d));
		now.setComponent(axis, after.get(axis));
		return true;
	}

	/** How far the box can move along an axis, up to {@code reach} (signed). */
	private double room(DroneState s, int axis, double reach, Collider world) {
		return world.collide(s.pos, now, sweep.zero().setComponent(axis, reach), moved).get(axis);
	}
}
