package net.blockflight.audio;

/**
 * Somebody who listens: where they are, and which way their right ear points (a unit vector).
 */
public record Ears(double x, double y, double z, double rightX, double rightY, double rightZ) {
	/** Nearer than this (blocks) a sound comes from everywhere, not only from one side. */
	private static final double CLOSE = 0.5;

	double distance(double sx, double sy, double sz) {
		return Math.sqrt((sx - x) * (sx - x) + (sy - y) * (sy - y) + (sz - z) * (sz - z));
	}

	/** How far to the side it is: -1 left, 1 right. */
	double side(double sx, double sy, double sz) {
		double across = (sx - x) * rightX + (sy - y) * rightY + (sz - z) * rightZ;
		return across / Math.max(CLOSE, distance(sx, sy, sz));
	}
}
