package net.blockflight.physics;

/**
 * Walks the blocks a ray passes through, in order (Amanatides &amp; Woo). Starts in the block the ray starts in;
 * {@link #next()} moves to the next one.
 */
public final class VoxelWalk {
	public int x;
	public int y;
	public int z;
	/** Where the ray enters and leaves the current block, as distances along it (for a unit direction). */
	public double enter;
	public double exit;
	private final int stepX;
	private final int stepY;
	private final int stepZ;
	private final double deltaX;
	private final double deltaY;
	private final double deltaZ;
	private double nextX;
	private double nextY;
	private double nextZ;

	public VoxelWalk(double ox, double oy, double oz, double dx, double dy, double dz) {
		x = (int) Math.floor(ox);
		y = (int) Math.floor(oy);
		z = (int) Math.floor(oz);
		stepX = dx > 0 ? 1 : -1;
		stepY = dy > 0 ? 1 : -1;
		stepZ = dz > 0 ? 1 : -1;
		deltaX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dx);
		deltaY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dy);
		deltaZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dz);
		nextX = dx == 0 ? Double.POSITIVE_INFINITY : (dx > 0 ? x + 1 - ox : ox - x) * deltaX;
		nextY = dy == 0 ? Double.POSITIVE_INFINITY : (dy > 0 ? y + 1 - oy : oy - y) * deltaY;
		nextZ = dz == 0 ? Double.POSITIVE_INFINITY : (dz > 0 ? z + 1 - oz : oz - z) * deltaZ;
		exit = Math.min(nextX, Math.min(nextY, nextZ));
	}

	public void next() {
		enter = exit;
		if (nextX <= nextY && nextX <= nextZ) {
			x += stepX;
			nextX += deltaX;
		} else if (nextY <= nextZ) {
			y += stepY;
			nextY += deltaY;
		} else {
			z += stepZ;
			nextZ += deltaZ;
		}
		exit = Math.min(nextX, Math.min(nextY, nextZ));
	}

	/**
	 * {@code n} directions spread evenly over the sphere (a Fibonacci lattice), as x, y, z triples.
	 */
	public static double[] sphere(int n) {
		double[] d = new double[3 * n];
		double golden = Math.PI * (3 - Math.sqrt(5));
		for (int i = 0; i < n; i++) {
			double y = 1 - 2 * (i + 0.5) / n;
			double r = Math.sqrt(Math.max(0, 1 - y * y));
			double phi = golden * i;
			d[3 * i] = r * Math.cos(phi);
			d[3 * i + 1] = y;
			d[3 * i + 2] = r * Math.sin(phi);
		}
		return d;
	}
}
