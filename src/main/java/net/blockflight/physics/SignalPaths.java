package net.blockflight.physics;

/**
 * How much video signal the world between the pilot and the drone takes. The straight line costs what each block on
 * it costs per block of path ({@link Field}). When that line is blocked, the signal may also get there along a path
 * that bends once around the obstacle, out of a window, over a hill or round a building: each such path costs its
 * blocks plus {@link Vtx#bendLoss} for the bend, and the cheapest path wins. There is no cap, so a drone sealed in metal,
 * deep underwater or deep in a cave loses the picture.
 *
 * <p>Bent paths go through one waypoint ({@link #COUNT} of them): around the drone and around the pilot (16 directions
 * at 3 and 8 blocks: the signal leaving a room or a hole), and off the middle of the line (over and around things in
 * between). A {@link Search} spreads them over ticks: each call re-checks the straight line, the last best waypoint
 * and the next {@link #SLICE} waypoints, so the whole set is refreshed every few ticks.
 */
public final class SignalPaths {
	/** The world as the signal sees it. */
	public interface Field {
		/** Signal {@code vtx} loses per block of path through the block at x, y, z (0 = air). */
		double loss(int x, int y, int z, Vtx vtx);
	}

	/** Remembers the best path between calls and where the next slice of waypoints starts. */
	public static final class Search {
		private int best = -1;
		private int cursor;

		/** Forget the last path (a new flight). */
		public void reset() {
			best = -1;
			cursor = 0;
		}

		/** The waypoint of the best path last time, -1 for the straight line. */
		public int best() {
			return best;
		}
	}

	private static final double[] SPHERE = VoxelWalk.sphere(16);
	private static final double[] AROUND_RADII = {3, 8};
	private static final int AROUND = SPHERE.length / 3 * AROUND_RADII.length;
	private static final double[] MID_T = {0.25, 0.5, 0.75};
	/** Off the middle of the line: up, up-left, up-right, left, right (angle from "up" around the line). */
	private static final double[] MID_ANGLES = {0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2};
	private static final int MID = MID_T.length * MID_ANGLES.length * 2;
	/** Number of bent paths. */
	public static final int COUNT = 2 * AROUND + MID;
	/** Waypoints tried per call besides the straight line and the last best one. */
	public static final int SLICE = 24;

	private SignalPaths() {
	}

	/**
	 * Signal lost between the pilot's eye p and the drone d, at most {@code cap}: the cheapest of the straight line, the
	 * last best bent path and this call's slice of bent paths.
	 */
	public static double loss(Field field, Vtx vtx, double px, double py, double pz, double dx, double dy, double dz,
		Search search, double cap) {
		double best = Math.min(cap, straight(field, vtx, px, py, pz, dx, dy, dz, cap));
		if (best <= 0) {
			search.best = -1;
			return 0;
		}
		Frame f = new Frame(px, py, pz, dx, dy, dz);
		if (f.length < 1e-6) {
			return best;
		}
		int bestIndex = -1;
		double[] w = new double[3];
		int n = Math.min(COUNT, SLICE) + 1;
		for (int k = 0; k < n; k++) {
			int i;
			if (k == 0) {
				if (search.best < 0) continue;
				i = search.best;
			} else {
				i = (search.cursor + k - 1) % COUNT;
				if (i == search.best) continue;
			}
			double total = bent(field, vtx, f, i, w, best);
			if (total < best) {
				best = total;
				bestIndex = i;
			}
		}
		search.cursor = (search.cursor + Math.min(COUNT, SLICE)) % COUNT;
		search.best = bestIndex;
		return best;
	}

	/** The cheapest path over every waypoint at once (what {@link #loss} settles on when nothing moves). */
	public static double fullLoss(Field field, Vtx vtx, double px, double py, double pz, double dx, double dy, double dz, double cap) {
		double best = Math.min(cap, straight(field, vtx, px, py, pz, dx, dy, dz, cap));
		Frame f = new Frame(px, py, pz, dx, dy, dz);
		if (best <= 0 || f.length < 1e-6) {
			return Math.max(0, best);
		}
		double[] w = new double[3];
		for (int i = 0; i < COUNT; i++) {
			best = Math.min(best, bent(field, vtx, f, i, w, best));
		}
		return best;
	}

	/** The cost of the path through waypoint i, or something at least {@code bound} once it can't beat it. */
	private static double bent(Field field, Vtx vtx, Frame f, int i, double[] w, double bound) {
		f.waypoint(i, w);
		double ax = w[0] - f.px;
		double ay = w[1] - f.py;
		double az = w[2] - f.pz;
		double bx = f.dx - w[0];
		double by = f.dy - w[1];
		double bz = f.dz - w[2];
		double la = Math.sqrt(ax * ax + ay * ay + az * az);
		double lb = Math.sqrt(bx * bx + by * by + bz * bz);
		if (la < 1e-6 || lb < 1e-6) {
			return bound;
		}
		double cos = (ax * bx + ay * by + az * bz) / (la * lb);
		double total = vtx.bendLoss(Math.acos(Math.max(-1, Math.min(1, cos))));
		if (total >= bound) {
			return bound;
		}
		total += straight(field, vtx, f.px, f.py, f.pz, w[0], w[1], w[2], bound - total);
		if (total >= bound) {
			return bound;
		}
		return total + straight(field, vtx, w[0], w[1], w[2], f.dx, f.dy, f.dz, bound - total);
	}

	/**
	 * Signal lost along the segment a → b: each block's loss times the length of the segment inside it. Stops counting
	 * once it reaches {@code bound}.
	 */
	public static double straight(Field field, Vtx vtx, double ax, double ay, double az, double bx, double by, double bz, double bound) {
		double ex = bx - ax;
		double ey = by - ay;
		double ez = bz - az;
		double len = Math.sqrt(ex * ex + ey * ey + ez * ez);
		if (len < 1e-9) {
			return 0;
		}
		VoxelWalk walk = new VoxelWalk(ax, ay, az, ex / len, ey / len, ez / len);
		double total = 0;
		while (walk.enter < len) {
			double inside = Math.min(walk.exit, len) - walk.enter;
			if (inside > 0) {
				double loss = field.loss(walk.x, walk.y, walk.z, vtx);
				if (loss > 0) {
					total += loss * inside;
					if (total >= bound) {
						return total;
					}
				}
			}
			walk.next();
		}
		return total;
	}

	/** The line from the pilot to the drone, with two directions square to it to place waypoints by. */
	private static final class Frame {
		final double px, py, pz, dx, dy, dz;
		final double length;
		/** Along the line, "up" square to it, and "left" square to both. */
		final double ux, uy, uz, vx, vy, vz, sx, sy, sz;

		Frame(double px, double py, double pz, double dx, double dy, double dz) {
			this.px = px;
			this.py = py;
			this.pz = pz;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			double ex = dx - px;
			double ey = dy - py;
			double ez = dz - pz;
			length = Math.sqrt(ex * ex + ey * ey + ez * ez);
			double inv = length < 1e-9 ? 0 : 1 / length;
			ux = ex * inv;
			uy = ey * inv;
			uz = ez * inv;
			// Up, minus its part along the line; for a line that is nearly vertical, use x instead.
			double rx = 0;
			double ry = 1;
			double rz = 0;
			if (Math.abs(uy) > 0.95) {
				rx = 1;
				ry = 0;
			}
			double along = rx * ux + ry * uy + rz * uz;
			double wx = rx - along * ux;
			double wy = ry - along * uy;
			double wz = rz - along * uz;
			double wl = Math.sqrt(wx * wx + wy * wy + wz * wz);
			vx = wx / wl;
			vy = wy / wl;
			vz = wz / wl;
			sx = uy * vz - uz * vy;
			sy = uz * vx - ux * vz;
			sz = ux * vy - uy * vx;
		}

		void waypoint(int i, double[] out) {
			if (i < 2 * AROUND) {
				boolean atDrone = i < AROUND;
				int j = i % AROUND;
				int dir = j % (SPHERE.length / 3);
				double r = AROUND_RADII[j / (SPHERE.length / 3)];
				out[0] = (atDrone ? dx : px) + r * SPHERE[3 * dir];
				out[1] = (atDrone ? dy : py) + r * SPHERE[3 * dir + 1];
				out[2] = (atDrone ? dz : pz) + r * SPHERE[3 * dir + 2];
				return;
			}
			int j = i - 2 * AROUND;
			double t = MID_T[j / (MID_ANGLES.length * 2)];
			double angle = MID_ANGLES[(j / 2) % MID_ANGLES.length];
			double h = (j % 2 == 0) ? Math.max(3, 0.15 * length) : Math.max(6, 0.35 * length);
			double c = Math.cos(angle) * h;
			double s = Math.sin(angle) * h;
			out[0] = px + (dx - px) * t + c * vx + s * sx;
			out[1] = py + (dy - py) * t + c * vy + s * sy;
			out[2] = pz + (dz - pz) * t + c * vz + s * sz;
		}
	}
}
