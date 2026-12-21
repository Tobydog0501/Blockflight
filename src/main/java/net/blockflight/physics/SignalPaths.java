package net.blockflight.physics;

/**
 * How much video signal the world between the pilot and the drone takes. The straight line costs what each block on
 * it costs per block of path ({@link Field}). When that line is blocked, the signal may also get there along a path
 * that bends once around the obstacle, out of a window or a door, over a hill or round a building: each such path
 * costs its blocks plus {@link Vtx#bendLoss} for the bend, and the cheapest path wins. There is no cap, so a drone
 * sealed in metal, deep underwater or deep in a cave loses the picture.
 *
 * <p>Bend points come from three places. Points just round the first thing blocking the straight line, from either
 * end. Escape rays: short rays fanned out from the drone and from the pilot that stop where they hit something; one
 * that gets out (through a window, a door, past a corner) ends at a bend point. The fan turns a little every pass, so
 * small openings are found too. And points off the middle of the line, for going over and round things in between. A
 * {@link Search} spreads the work over ticks: each call re-checks the straight line and the best bend point so far
 * (and slides it to a better spot), then a slice of the rest.
 */
public final class SignalPaths {
	/** The world as the signal sees it. */
	public interface Field {
		/** Signal {@code vtx} loses per block of path through the block at x, y, z (0 = air). */
		double loss(int x, int y, int z, Vtx vtx);
	}

	/** Remembers the best path between calls and where the next slice starts. */
	public static final class Search {
		/** Whether the best path last time bent (false: the straight line). */
		private boolean bent;
		/**
		 * The bend point to start from next time, in the world: the best one found, kept for a while even when the
		 * straight line beats it (the drone may come back) and while a move has pushed it into an edge (it slides out).
		 */
		private boolean remembered;
		private double wx, wy, wz;
		/** Calls in a row in which the remembered point wasn't the best path. */
		private int unused;
		/** Where the drone was last call, to carry the remembered point along with it. */
		private boolean hasDrone;
		private double lastDx, lastDy, lastDz;
		private int midCursor;
		private int fanCursor;
		private int pilotCursor;
		private int pass;
		private final double[] rotation = new double[9];
		private int rotationPass = -1;

		/** Forget the last path (a new flight). */
		public void reset() {
			bent = false;
			remembered = false;
			unused = 0;
			hasDrone = false;
			midCursor = 0;
			fanCursor = 0;
			pilotCursor = 0;
			pass = 0;
		}

		private void remember(double x, double y, double z, boolean used) {
			remembered = true;
			wx = x;
			wy = y;
			wz = z;
			unused = used ? 0 : unused + 1;
			if (unused > FORGET_AFTER) {
				remembered = false;
			}
		}

		/** Whether the best path last time bent (false: the straight line). */
		public boolean bent() {
			return bent;
		}

		/** The fan's directions this pass: the base fan turned by the golden angle per pass about a fixed tilted axis. */
		private double[] rotation() {
			if (rotationPass != pass) {
				rotationPass = pass;
				SignalPaths.rotation(pass * GOLDEN_ANGLE, rotation);
			}
			return rotation;
		}
	}

	/**
	 * Points off the middle of the line: at a quarter, half, three quarters; up, up-left, up-right, left, right, and down
	 * (under a bridge or an overhang), down-left, down-right; close, nearer and far from the line.
	 */
	private static final double[] MID_T = {0.25, 0.5, 0.75};
	private static final double[] MID_ANGLES = {0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2, Math.PI, 3 * Math.PI / 4,
		-3 * Math.PI / 4};
	/** Number of midline bend points. */
	private static final int MID_HEIGHTS = 3;
	public static final int MID_COUNT = MID_T.length * MID_ANGLES.length * MID_HEIGHTS;
	/** Escape-ray directions per fan. */
	public static final int FAN = 192;
	private static final double[] FAN_DIRS = VoxelWalk.sphere(FAN);
	/** How far an escape ray goes, and how much it may lose before it counts as stopped. */
	private static final double RAY_REACH = 10;
	private static final double RAY_LOSS = 0.05;
	/** An escape ray that stops closer than this found no way out. */
	private static final double MIN_ESCAPE = 2;
	/** Work per call: midline points, rays from the drone, rays from the pilot. */
	public static final int MID_SLICE = 12;
	public static final int DRONE_RAYS = 24;
	public static final int PILOT_RAYS = 8;
	/** Calls for every midline point and every ray of one fan to have been tried. */
	public static final int TICKS_PER_PASS = FAN / DRONE_RAYS;
	private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
	/** Calls (about two seconds) a remembered bend point is kept while it isn't the best path. */
	private static final int FORGET_AFTER = 40;
	/** How far (blocks) to each side of the first obstacle on the straight line to try bending. */
	private static final double[] AROUND = {0.15, 0.6};

	private SignalPaths() {
	}

	/**
	 * Signal lost between the pilot's eye p and the drone d, at most {@code cap}: the cheapest of the straight line, the
	 * best bent path so far and this call's slice of bent paths.
	 */
	public static double loss(Field field, Vtx vtx, double px, double py, double pz, double dx, double dy, double dz,
		Search search, double cap) {
		double best = Math.min(cap, straight(field, vtx, px, py, pz, dx, dy, dz, cap));
		Frame f = new Frame(px, py, pz, dx, dy, dz);
		double mx = search.hasDrone ? dx - search.lastDx : 0;
		double my = search.hasDrone ? dy - search.lastDy : 0;
		double mz = search.hasDrone ? dz - search.lastDz : 0;
		search.hasDrone = true;
		search.lastDx = dx;
		search.lastDy = dy;
		search.lastDz = dz;
		if (best <= 0 || f.length < 1e-6) {
			search.bent = false;
			if (search.remembered) {
				search.remember(search.wx, search.wy, search.wz, false); // for when the line is blocked again
			}
			return Math.max(0, best);
		}
		double[] w = new double[3];
		Found found = new Found();
		// The remembered bend point: where it was (an opening or a corner stays put) or carried along with the drone,
		// whichever is cheaper now, slid to a better spot. Measured in full (up to the cap, not just against the
		// straight line) so that one a move pushed into an edge still slides back out rather than being dropped.
		Found seed = new Found();
		if (search.remembered) {
			double seedCost = cap;
			w[0] = search.wx;
			w[1] = search.wy;
			w[2] = search.wz;
			double total = bent(field, vtx, f, w, cap);
			if (total < seedCost) {
				seedCost = total;
				seed.set(w);
			}
			if (mx != 0 || my != 0 || mz != 0) {
				w[0] = search.wx + mx;
				w[1] = search.wy + my;
				w[2] = search.wz + mz;
				total = bent(field, vtx, f, w, cap);
				if (total < seedCost) {
					seedCost = total;
					seed.set(w);
				}
			}
			if (!seed.bent) {
				seed.set(search.wx, search.wy, search.wz); // buried for now: keep it in case the drone goes back
			} else {
				for (double step : NUDGES) {
					seedCost = nudge(field, vtx, f, seed, step, w, seedCost);
				}
				if (seedCost < best) {
					best = seedCost;
					found.set(seed.x, seed.y, seed.z);
				}
			}
		}
		// Just round the first thing in the way, from the pilot's end and from the drone's: where a line that has just
		// become blocked (the drone sank below an edge) bends.
		best = aroundObstacle(field, vtx, f, true, w, best, found);
		best = aroundObstacle(field, vtx, f, false, w, best, found);
		for (int k = 0; k < MID_SLICE; k++) {
			int i = (search.midCursor + k) % MID_COUNT;
			f.mid(i, w);
			double total = bent(field, vtx, f, w, best);
			if (total < best) {
				best = total;
				found.set(w);
			}
		}
		search.midCursor = (search.midCursor + MID_SLICE) % MID_COUNT;
		double[] rot = search.rotation();
		double[] dir = new double[3];
		for (int k = 0; k < DRONE_RAYS + PILOT_RAYS; k++) {
			boolean fromDrone = k < DRONE_RAYS;
			int j = fromDrone ? (search.fanCursor + k) % FAN : (search.pilotCursor + k - DRONE_RAYS) % FAN;
			rotate(rot, FAN_DIRS, j, dir);
			best = tryRay(field, vtx, f, fromDrone, dir, w, best, found);
		}
		search.pilotCursor = (search.pilotCursor + PILOT_RAYS) % FAN;
		search.fanCursor += DRONE_RAYS;
		if (search.fanCursor >= FAN) {
			search.fanCursor -= FAN;
			search.pass++;
		}
		search.bent = found.bent;
		if (found.bent) {
			search.remember(found.x, found.y, found.z, true);
		} else if (seed.bent) {
			search.remember(seed.x, seed.y, seed.z, false);
		}
		return best;
	}

	/**
	 * Bend points a little to each side (square to the line) of where the straight line first meets something that
	 * costs signal, walking from the pilot's end or from the drone's.
	 */
	private static double aroundObstacle(Field field, Vtx vtx, Frame f, boolean fromPilot, double[] w, double best, Found found) {
		double ax = fromPilot ? f.px : f.dx;
		double ay = fromPilot ? f.py : f.dy;
		double az = fromPilot ? f.pz : f.dz;
		double sign = fromPilot ? 1 : -1;
		double ux = f.ux * sign;
		double uy = f.uy * sign;
		double uz = f.uz * sign;
		double t = firstObstacle(field, vtx, ax, ay, az, ux, uy, uz, f.length);
		if (t < 0) {
			return best;
		}
		double cx = ax + ux * t;
		double cy = ay + uy * t;
		double cz = az + uz * t;
		for (double d : AROUND) {
			for (int k = 0; k < 4; k++) {
				double a = (k & 1) == 0 ? d : -d;
				boolean up = k < 2;
				w[0] = cx + a * (up ? f.vx : f.sx);
				w[1] = cy + a * (up ? f.vy : f.sy);
				w[2] = cz + a * (up ? f.vz : f.sz);
				double total = bent(field, vtx, f, w, best);
				if (total < best) {
					best = total;
					found.set(w);
				}
			}
		}
		return best;
	}

	/** How far along the ray from a (unit direction u) the first block that costs signal starts, or -1 within len. */
	private static double firstObstacle(Field field, Vtx vtx, double ax, double ay, double az, double ux, double uy, double uz, double len) {
		VoxelWalk walk = new VoxelWalk(ax, ay, az, ux, uy, uz);
		while (walk.enter < len) {
			if (walk.exit > walk.enter && field.loss(walk.x, walk.y, walk.z, vtx) > 0) {
				return walk.enter;
			}
			walk.next();
		}
		return -1;
	}

	/**
	 * The cheapest path with every midline point and a dense fan of escape rays (what {@link #loss} gets close to
	 * when nothing moves). For tests and tools; far too slow for every tick.
	 */
	public static double fullLoss(Field field, Vtx vtx, double px, double py, double pz, double dx, double dy, double dz, double cap) {
		double best = Math.min(cap, straight(field, vtx, px, py, pz, dx, dy, dz, cap));
		Frame f = new Frame(px, py, pz, dx, dy, dz);
		if (best <= 0 || f.length < 1e-6) {
			return Math.max(0, best);
		}
		double[] w = new double[3];
		Found found = new Found();
		for (int i = 0; i < MID_COUNT; i++) {
			f.mid(i, w);
			double total = bent(field, vtx, f, w, best);
			if (total < best) {
				best = total;
				found.set(w);
			}
		}
		double[] dense = VoxelWalk.sphere(2048);
		double[] dir = new double[3];
		for (int j = 0; j < dense.length / 3; j++) {
			System.arraycopy(dense, 3 * j, dir, 0, 3);
			best = tryRay(field, vtx, f, true, dir, w, best, found);
			best = tryRay(field, vtx, f, false, dir, w, best, found);
		}
		// Slide the best bend point downhill until no nudge helps.
		for (int round = 0; found.bent && round < 200; round++) {
			double before = best;
			for (double step : NUDGES) {
				best = nudge(field, vtx, f, found, step, w, best);
			}
			if (best >= before - 1e-9) break;
		}
		return best;
	}

	/** Where the best path found so far bends. */
	private static final class Found {
		boolean bent;
		double x, y, z;

		void set(double[] w) {
			set(w[0], w[1], w[2]);
		}

		void set(double px, double py, double pz) {
			bent = true;
			x = px;
			y = py;
			z = pz;
		}
	}

	/** An escape ray from the drone or the pilot; if it gets out, the path bending where it stops. */
	private static double tryRay(Field field, Vtx vtx, Frame f, boolean fromDrone, double[] dir, double[] w, double best, Found found) {
		double ax = fromDrone ? f.dx : f.px;
		double ay = fromDrone ? f.dy : f.py;
		double az = fromDrone ? f.dz : f.pz;
		// The bend only gets sharper the farther out the ray stops, so it is smallest MIN_ESCAPE out: skip rays that can't win.
		w[0] = ax + dir[0] * MIN_ESCAPE;
		w[1] = ay + dir[1] * MIN_ESCAPE;
		w[2] = az + dir[2] * MIN_ESCAPE;
		if (bendAt(vtx, f, w) >= best) {
			return best;
		}
		double reach = escape(field, vtx, ax, ay, az, dir);
		if (reach < MIN_ESCAPE) {
			return best;
		}
		w[0] = ax + dir[0] * reach;
		w[1] = ay + dir[1] * reach;
		w[2] = az + dir[2] * reach;
		double total = bent(field, vtx, f, w, best);
		if (total < best) {
			found.set(w);
			return total;
		}
		return best;
	}

	/** Steps (blocks) by which the best bend point is nudged, coarse to fine. */
	private static final double[] NUDGES = {1.0, 0.35, 0.12, 0.04};

	/**
	 * Tries the bend point moved by {@code step} each way along the line, up and down, sideways, and along its own legs,
	 * keeping every move that makes it cheaper than {@code best} (its cost): the best path usually just grazes an edge,
	 * which a fixed set of points rarely hits.
	 */
	private static double nudge(Field field, Vtx vtx, Frame f, Found found, double step, double[] w, double best) {
		// Also along the point's own lines to the drone and to the pilot: sliding it there keeps that leg where it is,
		// which is how it creeps round an edge (a move along a fixed axis alone would clip the edge or bend more).
		double[] toDrone = unit(found.x - f.dx, found.y - f.dy, found.z - f.dz);
		double[] toPilot = unit(found.x - f.px, found.y - f.py, found.z - f.pz);
		double[][] axes = {{f.ux, f.uy, f.uz}, {f.vx, f.vy, f.vz}, {f.sx, f.sy, f.sz}, toDrone, toPilot};
		for (double[] e : axes) {
			for (int sign = -1; sign <= 1; sign += 2) {
				w[0] = found.x + sign * step * e[0];
				w[1] = found.y + sign * step * e[1];
				w[2] = found.z + sign * step * e[2];
				double total = bent(field, vtx, f, w, best);
				if (total < best) {
					best = total;
					found.set(w);
				}
			}
		}
		return best;
	}

	private static double[] unit(double x, double y, double z) {
		double l = Math.sqrt(x * x + y * y + z * z);
		return l < 1e-9 ? new double[] {0, 0, 0} : new double[] {x / l, y / l, z / l};
	}

	/** How far a ray from a gets (up to RAY_REACH) before it has lost RAY_LOSS of the signal. */
	private static double escape(Field field, Vtx vtx, double ax, double ay, double az, double[] dir) {
		VoxelWalk walk = new VoxelWalk(ax, ay, az, dir[0], dir[1], dir[2]);
		double lost = 0;
		while (walk.enter < RAY_REACH) {
			double inside = Math.min(walk.exit, RAY_REACH) - walk.enter;
			double loss = field.loss(walk.x, walk.y, walk.z, vtx);
			if (loss > 0) {
				lost += loss * inside;
				if (lost > RAY_LOSS) {
					return walk.enter;
				}
			}
			walk.next();
		}
		return RAY_REACH;
	}

	/** The bend at w on the path pilot → w → drone. */
	private static double bendAt(Vtx vtx, Frame f, double[] w) {
		double ax = w[0] - f.px;
		double ay = w[1] - f.py;
		double az = w[2] - f.pz;
		double bx = f.dx - w[0];
		double by = f.dy - w[1];
		double bz = f.dz - w[2];
		double la = Math.sqrt(ax * ax + ay * ay + az * az);
		double lb = Math.sqrt(bx * bx + by * by + bz * bz);
		if (la < 1e-6 || lb < 1e-6) {
			return Double.POSITIVE_INFINITY;
		}
		double cos = (ax * bx + ay * by + az * bz) / (la * lb);
		return vtx.bendLoss(Math.acos(Math.max(-1, Math.min(1, cos))));
	}

	/** The cost of the path pilot → w → drone, or something at least {@code bound} once it can't beat it. */
	private static double bent(Field field, Vtx vtx, Frame f, double[] w, double bound) {
		double total = bendAt(vtx, f, w);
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

	/** A rotation by {@code angle} about a fixed tilted axis, as a row-major 3x3 matrix. */
	private static void rotation(double angle, double[] m) {
		double x = 0.267261, y = 0.534522, z = 0.801784; // (1, 2, 3) normalised
		double c = Math.cos(angle);
		double s = Math.sin(angle);
		double t = 1 - c;
		m[0] = t * x * x + c;
		m[1] = t * x * y - s * z;
		m[2] = t * x * z + s * y;
		m[3] = t * x * y + s * z;
		m[4] = t * y * y + c;
		m[5] = t * y * z - s * x;
		m[6] = t * x * z - s * y;
		m[7] = t * y * z + s * x;
		m[8] = t * z * z + c;
	}

	private static void rotate(double[] m, double[] dirs, int j, double[] out) {
		double x = dirs[3 * j];
		double y = dirs[3 * j + 1];
		double z = dirs[3 * j + 2];
		out[0] = m[0] * x + m[1] * y + m[2] * z;
		out[1] = m[3] * x + m[4] * y + m[5] * z;
		out[2] = m[6] * x + m[7] * y + m[8] * z;
	}

	/** The line from the pilot to the drone, with two directions square to it to place midline points by. */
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

		void mid(int i, double[] out) {
			double t = MID_T[i / (MID_ANGLES.length * MID_HEIGHTS)];
			double angle = MID_ANGLES[(i / MID_HEIGHTS) % MID_ANGLES.length];
			double h = switch (i % MID_HEIGHTS) {
				case 0 -> Math.max(1.5, 0.08 * length);
				case 1 -> Math.max(3, 0.18 * length);
				default -> Math.max(6, 0.38 * length);
			};
			double c = Math.cos(angle) * h;
			double s = Math.sin(angle) * h;
			out[0] = px + (dx - px) * t + c * vx + s * sx;
			out[1] = py + (dy - py) * t + c * vy + s * sy;
			out[2] = pz + (dz - pz) * t + c * vz + s * sz;
		}
	}
}
