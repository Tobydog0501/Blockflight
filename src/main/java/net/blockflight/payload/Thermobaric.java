package net.blockflight.payload;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * The maths of a thermal (thermobaric) warhead, graded by how enclosed the blast point is.
 *
 * <p>The fuel cloud flows through open blocks ({@link #reach}): around corners and pillars, out of doors and windows,
 * never through walls. It hurts by walking distance. Its {@link #enclosure confinement} is the share of the cloud's
 * boundary that is wall rather than open air: W / (W + O), where W counts faces against a block and O counts faces
 * where the cloud ran out of reach in open air.
 *
 * <p>A drone always gets into a room through some opening, and a cloud counted past it would spill outside and look
 * open. So indoors (the blast block can't see the sky) the opening is the vent: a face into a sky-lit block counts as
 * open and the cloud isn't counted past it. A room entered through a window then scores almost 1, at any charge size,
 * while outdoors (open ground, beside a wall, a trench) the plain ratio applies.
 */
public final class Thermobaric {
	/** The largest fill radius (blocks), so huge creative blasts stay cheap. */
	public static final double MAX_RADIUS = 16;
	/** The confinement W / (W + O) of a blast just over flat open ground: what counts as 0 enclosure. */
	static final double OPEN_GROUND = 0.25;

	private Thermobaric() {
	}

	/** How far the fill reaches, in blocks of walking distance: 6 + power / 2, at most {@link #MAX_RADIUS}. */
	public static double radius(double power) {
		return Math.min(MAX_RADIUS, 6 + Math.max(0, power) / 2);
	}

	/**
	 * 0..1: how confined the cloud {@code reach} is. Over its blocks (indoors, only those that can't see the sky), each
	 * face against a block counts as wall (W), each face into open air the cloud didn't reach, or indoors into a sky-lit
	 * block, as open (O). W / (W + O) is about 0.25 just over open ground (the ground is wall) and 1 in a sealed room;
	 * that range is stretched to 0..1.
	 */
	public static double enclosure(Space space, Reach reach) {
		boolean indoor = !space.sky(reach.originX, reach.originY, reach.originZ);
		int[] faces = new int[2]; // wall, open
		reach.forEach((x, y, z, d) -> {
			if (indoor && space.sky(x, y, z)) return;
			for (int[] f : FACES) {
				int nx = x + f[0];
				int ny = y + f[1];
				int nz = z + f[2];
				if (!space.open(nx, ny, nz)) {
					faces[0]++;
				} else if (!Double.isFinite(reach.distance(nx, ny, nz)) || (indoor && space.sky(nx, ny, nz))) {
					faces[1]++;
				}
			}
		});
		int total = faces[0] + faces[1];
		double confinement = total == 0 ? 1 : (double) faces[0] / total;
		return Math.max(0, Math.min(1, (confinement - OPEN_GROUND) / (1 - OPEN_GROUND)));
	}

	private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	/** Damage to something this far (walking distance) from the blast: power × (1.5 + 3.5 × enclosure), fading out. */
	public static double damage(double power, double enclosure, double distance, double radius) {
		if (!(distance < radius) || radius <= 0) return 0;
		return power * (1.5 + 3.5 * enclosure) * (1 - distance / radius);
	}

	/** How long things in the fill burn (ticks): 2 s in the open, up to 8 s fully enclosed. */
	public static int fireTicks(double enclosure) {
		return (int) Math.round((2 + 6 * Math.max(0, Math.min(1, enclosure))) * 20);
	}

	/** The world as the fill sees it. */
	public interface Space {
		/** The fill can flow through this block (nothing to collide with). */
		boolean open(int x, int y, int z);

		/** Nothing above this block stops the sky (it's outdoors). */
		boolean sky(int x, int y, int z);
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
}
