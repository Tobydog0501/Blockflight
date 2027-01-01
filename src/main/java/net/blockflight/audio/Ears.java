package net.blockflight.audio;

/**
 * Somebody who listens: where they are, and which way their right ear and their face point (unit vectors).
 */
public record Ears(double x, double y, double z, double rightX, double rightY, double rightZ, double aheadX, double aheadY, double aheadZ) {
	/** Nearer than this (blocks) a sound comes from everywhere, not only from one side. */
	private static final double CLOSE = 0.5;

	/** With the head level. */
	public Ears(double x, double y, double z, double rightX, double rightY, double rightZ) {
		this(x, y, z, rightX, rightY, rightZ, rightZ, 0, -rightX);
	}

	public double distance(double sx, double sy, double sz) {
		return Math.sqrt((sx - x) * (sx - x) + (sy - y) * (sy - y) + (sz - z) * (sz - z));
	}

	/** How far to the side it is: -1 left, 1 right. */
	double side(double sx, double sy, double sz) {
		double across = (sx - x) * rightX + (sy - y) * rightY + (sz - z) * rightZ;
		return across / Math.max(CLOSE, distance(sx, sy, sz));
	}

	/** How far ahead it is: 1 where they face, 0 to the side, above or below, -1 behind. */
	public double ahead(double sx, double sy, double sz) {
		double along = (sx - x) * aheadX + (sy - y) * aheadY + (sz - z) * aheadZ;
		return along / Math.max(CLOSE, distance(sx, sy, sz));
	}
}
