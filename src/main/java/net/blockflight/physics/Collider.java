package net.blockflight.physics;

import org.joml.Vector3d;

/** World collision, implemented on top of Minecraft block shapes outside the physics package. */
public interface Collider {
	/**
	 * Moves an axis-aligned box centered at {@code center} with the given half extents by {@code delta},
	 * stopping at obstacles like {@code Entity.collide}. Returns the movement actually allowed in {@code out}.
	 */
	Vector3d collide(Vector3d center, double halfWidth, double halfHeight, Vector3d delta, Vector3d out);

	/** Whether the box overlaps water. */
	boolean inWater(Vector3d center, double halfWidth, double halfHeight);

	/**
	 * If the box starts inside obstacles, lifts {@code center} up onto them. Sweeps can't free such a box: they ignore
	 * whatever the box already overlaps, so it would sink through. Returns whether the box was moved.
	 */
	default boolean depenetrate(Vector3d center, double halfWidth, double halfHeight) {
		return false;
	}

	Collider NONE = new Collider() {
		@Override
		public Vector3d collide(Vector3d center, double halfWidth, double halfHeight, Vector3d delta, Vector3d out) {
			return out.set(delta);
		}

		@Override
		public boolean inWater(Vector3d center, double halfWidth, double halfHeight) {
			return false;
		}
	};
}
