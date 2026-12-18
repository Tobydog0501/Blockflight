package net.blockflight.payload;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * The maths of a thermal (thermobaric) warhead, graded by how enclosed the blast point is.
 *
 * <p>A drone always gets into a room through some opening, so "closed or open" would almost never say closed. Instead
 * the {@link #enclosure enclosure score} counts how many of {@link #RAYS} evenly spread rays from the blast point hit a
 * block within the {@link #radius}: on open ground only the downward half does (score 0), in a room entered through a
 * window nearly all do (score about 0.9). The fill then flows through open blocks ({@link #reach}), around corners and
 * pillars and out of doors and windows but never through walls, and hurts by walking distance.
 */
public final class Thermobaric {
	public static final int RAYS = 64;
	/** The largest fill radius (blocks), so huge creative blasts stay cheap. */
	public static final double MAX_RADIUS = 16;
	private static final double[][] DIRECTIONS = fibonacciSphere(RAYS);

	private Thermobaric() {
	}

	/** How far the fill reaches, in blocks of walking distance: 6 + power / 2, at most {@link #MAX_RADIUS}. */
	public static double radius(double power) {
		return Math.min(MAX_RADIUS, 6 + Math.max(0, power) / 2);
	}

	/** {@link #RAYS} unit vectors spread evenly over the sphere. Shared: don't change them. */
	public static double[][] directions() {
		return DIRECTIONS;
	}

	/**
	 * 0..1 from how many rays hit a block: half of them (open ground, where only the ground is in reach) or fewer is 0,
	 * all of them is 1.
	 */
	public static double enclosure(int hits, int rays) {
		if (rays <= 0) return 0;
		double f = (double) hits / rays;
		return Math.max(0, Math.min(1, (f - 0.5) / 0.5));
	}

	/** Damage to something this far (walking distance) from the blast: power × (1.5 + 3.5 × enclosure), fading out. */
	public static double damage(double power, double enclosure, double distance, double radius) {
		if (!(distance < radius) || radius <= 0) return 0;
		return power * (1.5 + 3.5 * enclosure) * (1 - distance / radius);
	}

	/** How long things in the fill burn (ticks): 2 s in the open, up to 8 s fully enclosed. */
	public static int fireTicks(double enclosure) {
		return (int) Math.round((2 + 6 * Math.max(0, Math.min(1, enclosure))) * 20);
	}

	/** Which blocks the fill can flow through. */
	public interface Space {
		boolean open(int x, int y, int z);
	}

	/**
	 * Walking distances from the start block through open blocks, up to {@code radius}. Moves go to the 6 face
	 * neighbours (1 block) and the 12 edge neighbours (√2), the latter only if both blocks beside the edge are open, so
	 * the fill never squeezes between two diagonal blocks. The start block counts as open.
	 */
	public static Reach reach(Space space, int x, int y, int z, double radius) {
		Reach reach = new Reach(x, y, z, (int) Math.ceil(Math.max(0, radius)));
		float limit = (float) radius;
		PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
		reach.dist[reach.index(0, 0, 0)] = 0;
		queue.add(new double[] {0, 0, 0, 0});
		float diagonal = (float) Math.sqrt(2);
		while (!queue.isEmpty()) {
			double[] e = queue.poll();
			int dx = (int) e[1];
			int dy = (int) e[2];
			int dz = (int) e[3];
			float d = (float) e[0];
			if (d > reach.dist[reach.index(dx, dy, dz)]) continue;
			for (int ox = -1; ox <= 1; ox++) {
				for (int oy = -1; oy <= 1; oy++) {
					for (int oz = -1; oz <= 1; oz++) {
						int axes = Math.abs(ox) + Math.abs(oy) + Math.abs(oz);
						if (axes == 0 || axes == 3) continue;
						int nx = dx + ox;
						int ny = dy + oy;
						int nz = dz + oz;
						if (!reach.inside(nx, ny, nz)) continue;
						float nd = d + (axes == 1 ? 1F : diagonal);
						if (nd > limit || nd >= reach.dist[reach.index(nx, ny, nz)]) continue;
						if (!space.open(x + nx, y + ny, z + nz)) continue;
						if (axes == 2) {
							// Both blocks beside the edge must be open.
							int ax = ox != 0 ? ox : 0;
							int ay = ox == 0 ? oy : 0;
							int az = ox == 0 && oy == 0 ? oz : 0;
							int bx = ox - ax;
							int by = oy - ay;
							int bz = oz - az;
							if (!space.open(x + dx + ax, y + dy + ay, z + dz + az) || !space.open(x + dx + bx, y + dy + by, z + dz + bz)) {
								continue;
							}
						}
						reach.dist[reach.index(nx, ny, nz)] = nd;
						queue.add(new double[] {nd, nx, ny, nz});
					}
				}
			}
		}
		return reach;
	}

	/** The result of {@link #reach}: walking distance to each block around the start. */
	public static final class Reach {
		public final int originX;
		public final int originY;
		public final int originZ;
		private final int r;
		private final int size;
		private final float[] dist;

		Reach(int x, int y, int z, int r) {
			this.originX = x;
			this.originY = y;
			this.originZ = z;
			this.r = r;
			this.size = 2 * r + 1;
			this.dist = new float[size * size * size];
			Arrays.fill(dist, Float.POSITIVE_INFINITY);
		}

		private boolean inside(int dx, int dy, int dz) {
			return Math.abs(dx) <= r && Math.abs(dy) <= r && Math.abs(dz) <= r;
		}

		private int index(int dx, int dy, int dz) {
			return ((dx + r) * size + (dy + r)) * size + (dz + r);
		}

		/** Walking distance to the block at world coordinates, or infinity if the fill doesn't get there. */
		public double distance(int x, int y, int z) {
			int dx = x - originX;
			int dy = y - originY;
			int dz = z - originZ;
			return inside(dx, dy, dz) ? dist[index(dx, dy, dz)] : Double.POSITIVE_INFINITY;
		}

		/** Calls {@code visit} for every block the fill reaches, with its walking distance. */
		public void forEach(Visitor visit) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dy = -r; dy <= r; dy++) {
					for (int dz = -r; dz <= r; dz++) {
						float d = dist[index(dx, dy, dz)];
						if (d != Float.POSITIVE_INFINITY) {
							visit.accept(originX + dx, originY + dy, originZ + dz, d);
						}
					}
				}
			}
		}

		public interface Visitor {
			void accept(int x, int y, int z, double distance);
		}
	}

	private static double[][] fibonacciSphere(int n) {
		double[][] out = new double[n][];
		double golden = Math.PI * (3 - Math.sqrt(5));
		for (int i = 0; i < n; i++) {
			double y = 1 - (i + 0.5) * 2.0 / n;
			double r = Math.sqrt(1 - y * y);
			double a = golden * i;
			out[i] = new double[] {Math.cos(a) * r, y, Math.sin(a) * r};
		}
		return out;
	}
}
