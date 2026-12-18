package net.blockflight.payload;

import org.jspecify.annotations.Nullable;

/**
 * Where a dropped warhead lands: steps the same motion as Minecraft's thrown items (each tick: gravity 0.03 block/tick²,
 * then air drag 0.99, then the move) until the path meets the ground. Units are blocks and ticks. Used for the down
 * camera's landing marker.
 */
public final class DropPredictor {
	public static final double GRAVITY = 0.03;
	public static final double DRAG = 0.99;
	public static final int MAX_TICKS = 400;

	private DropPredictor() {
	}

	/** Finds where a straight piece of the path first hits something. */
	public interface Ground {
		/** The point where the segment from (x0,y0,z0) to (x1,y1,z1) first meets a block, or null. */
		double @Nullable [] clip(double x0, double y0, double z0, double x1, double y1, double z1);
	}

	/**
	 * @param vx velocity in blocks per tick
	 * @return {x, y, z, ticks} of the landing point, or null if it doesn't land within {@link #MAX_TICKS}
	 */
	public static double @Nullable [] predict(double x, double y, double z, double vx, double vy, double vz, Ground ground) {
		for (int tick = 1; tick <= MAX_TICKS; tick++) {
			vy -= GRAVITY;
			vx *= DRAG;
			vy *= DRAG;
			vz *= DRAG;
			double nx = x + vx;
			double ny = y + vy;
			double nz = z + vz;
			double[] hit = ground.clip(x, y, z, nx, ny, nz);
			if (hit != null) {
				return new double[] {hit[0], hit[1], hit[2], tick};
			}
			x = nx;
			y = ny;
			z = nz;
		}
		return null;
	}
}
