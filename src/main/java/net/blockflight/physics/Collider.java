package net.blockflight.physics;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** World collision, implemented on top of Minecraft block shapes outside the physics package. */
public interface Collider {
	/**
	 * Moves an axis-aligned box centered at {@code center}, {@code half} its size to each side, by {@code delta}, stopping at
	 * obstacles like {@code Entity.collide}. Returns the movement actually allowed in {@code out}.
	 */
	Vector3d collide(Vector3d center, Vector3dc half, Vector3d delta, Vector3d out);

	/** Whether this point is in water. */
	boolean inWater(Vector3d center);

	/**
	 * If the box starts inside obstacles, moves {@code center} the shortest way out of them. Sweeps can't free such a box:
	 * they ignore whatever the box already overlaps, so it would sink through. Returns whether the box was moved.
	 */
	default boolean depenetrate(Vector3d center, Vector3dc half) {
		return false;
	}

	/**
	 * Whether a net or a cobweb has hold of this box, which a touch is enough for. It hangs there then, until the net is gone.
	 */
	default boolean holds(Vector3d center, Vector3dc half) {
		return false;
	}

	/** Whether a net has just caught this box, which has hit something: only if that was the net. */
	default boolean catches(Vector3d center, Vector3dc half) {
		return holds(center, half);
	}

	/** Whether this point is in a cobweb: that has no surface to hit. */
	default boolean inWeb(Vector3d center) {
		return false;
	}

	Collider NONE = new Collider() {
		@Override
		public Vector3d collide(Vector3d center, Vector3dc half, Vector3d delta, Vector3d out) {
			return out.set(delta);
		}

		@Override
		public boolean inWater(Vector3d center) {
			return false;
		}
	};
}
