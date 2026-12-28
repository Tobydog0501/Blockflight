package net.blockflight.fiber;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A few metres of the glass fiber that a drone trails: a thread from point to point. Each point starts where the drone was, and sinks from there until it lies on
 * something. All lengths are in blocks from a corner of the world that the pieces of a line needn't share, all times in ticks from when the piece was begun.
 */
public final class FiberPiece {
	/** A point has been laid here, at that time, and comes to rest at the height {@code rest}. */
	public record Point(double x, double y, double z, double rest, int laid) {
		/** Where it is now. */
		double height(double age) {
			return Math.max(rest, y - SINKING * Math.max(0, age - laid));
		}

		private Point towards(Point b, double t) {
			return new Point(x + (b.x - x) * t, y + (b.y - y) * t, z + (b.z - z) * t, rest + (b.rest - rest) * t, (int) Math.round(laid + (b.laid - laid) * t));
		}
	}

	/** Where something comes closest to the thread: how close, and where on it (the number of the point before, and how far on to the next one). */
	public record Near(double distance, double at) {
	}

	/** How fast it sinks (blocks a tick): a bare fiber, a quarter of a millimetre thick, falls through the air at about 1.1 m/s. */
	public static final double SINKING = 1.1 / 20;
	/** How far apart the points are, and how many there are in a piece at most. */
	public static final double SPACING = 2;
	public static final int POINTS = 4;
	/** Numbers are written as letters, in sixteenths of a block, from this one on: the ones from 0xD800 on don't survive being sent. */
	private static final int FIRST = 0x0800;
	private static final int NEGATIVE = 0x1000;
	private static final int LETTERS = 0xD000 - FIRST;
	private static final int UNIT = 16;
	private static final int LETTERS_PER_POINT = 6;
	public static final FiberPiece NONE = new FiberPiece(List.of());

	private final List<Point> points;

	public FiberPiece(List<Point> points) {
		this.points = List.copyOf(points);
	}

	public List<Point> points() {
		return points;
	}

	public boolean full() {
		return points.size() >= POINTS;
	}

	/** This one with a point more at its end. */
	public FiberPiece with(Point p) {
		List<Point> more = new ArrayList<>(points);
		more.add(p);
		return new FiberPiece(more);
	}

	// ------------------------------------------------------------------ as text

	/** All of it as a short text, to a sixteenth of a block. */
	public String write() {
		StringBuilder s = new StringBuilder();
		for (Point p : points) {
			letter(s, Math.round(p.x * UNIT) + NEGATIVE);
			letter(s, Math.round(p.y * UNIT) + NEGATIVE);
			letter(s, Math.round(p.z * UNIT) + NEGATIVE);
			letter(s, Math.round((p.y - p.rest) * UNIT));
			letter(s, p.laid / LETTERS);
			letter(s, p.laid % LETTERS);
		}
		return s.toString();
	}

	private static void letter(StringBuilder s, long v) {
		s.append((char) (FIRST + Math.max(0, Math.min(LETTERS - 1, v))));
	}

	/** Reads what {@link #write} wrote. What's not from there gives a piece without points. */
	public static FiberPiece read(String s) {
		if (s.isEmpty() || s.length() % LETTERS_PER_POINT != 0) {
			return NONE;
		}
		List<Point> points = new ArrayList<>();
		for (int i = 0; i < s.length(); i += LETTERS_PER_POINT) {
			int[] v = new int[LETTERS_PER_POINT];
			for (int k = 0; k < LETTERS_PER_POINT; k++) {
				v[k] = s.charAt(i + k) - FIRST;
				if (v[k] < 0 || v[k] >= LETTERS) return NONE;
			}
			double y = (double) (v[1] - NEGATIVE) / UNIT;
			points.add(new Point((double) (v[0] - NEGATIVE) / UNIT, y, (double) (v[2] - NEGATIVE) / UNIT, y - (double) v[3] / UNIT, v[4] * LETTERS + v[5]));
		}
		return new FiberPiece(points);
	}

	// ------------------------------------------------------------------ where it is

	/** Whether all of it has come to rest. */
	public boolean settled(double age) {
		for (Point p : points) {
			if (p.height(age) > p.rest) return false;
		}
		return true;
	}

	/** x, y and z of every point now. */
	public double[] now(double age) {
		double[] at = new double[3 * points.size()];
		for (int i = 0; i < points.size(); i++) {
			Point p = points.get(i);
			at[3 * i] = p.x;
			at[3 * i + 1] = p.height(age);
			at[3 * i + 2] = p.z;
		}
		return at;
	}

	/**
	 * How far along the line from a to b (0..1) it comes closest to a thread through these points ({@link #now}), if that's within {@code reach} of it; else -1. With
	 * several such places the first one.
	 */
	public static double hit(double[] at, double ax, double ay, double az, double bx, double by, double bz, double reach) {
		double first = -1;
		for (int i = 0; i + 5 < at.length; i += 3) {
			double[] st = closest(ax, ay, az, bx - ax, by - ay, bz - az, at[i], at[i + 1], at[i + 2], at[i + 3] - at[i], at[i + 4] - at[i + 1], at[i + 5] - at[i + 2]);
			if (st[2] <= reach * reach && (first < 0 || st[0] < first)) first = st[0];
		}
		return first;
	}

	/** Where a line from a to b comes closest to the thread. (A point: give it twice.) Null if there's no thread. */
	public static @Nullable Near near(double[] at, double ax, double ay, double az, double bx, double by, double bz) {
		Near best = null;
		for (int i = 0; i + 5 < at.length; i += 3) {
			double[] st = closest(ax, ay, az, bx - ax, by - ay, bz - az, at[i], at[i + 1], at[i + 2], at[i + 3] - at[i], at[i + 4] - at[i + 1], at[i + 5] - at[i + 2]);
			double d = Math.sqrt(st[2]);
			if (best == null || d < best.distance) best = new Near(d, i / 3 + st[1]);
		}
		return best;
	}

	/** Where two straight pieces, p + s u and q + t v with s and t from 0 to 1, are closest to each other: s, t and the square of the distance. */
	private static double[] closest(double px, double py, double pz, double ux, double uy, double uz, double qx, double qy, double qz, double vx, double vy, double vz) {
		double wx = px - qx;
		double wy = py - qy;
		double wz = pz - qz;
		double uu = ux * ux + uy * uy + uz * uz;
		double vv = vx * vx + vy * vy + vz * vz;
		double uv = ux * vx + uy * vy + uz * vz;
		double uw = ux * wx + uy * wy + uz * wz;
		double vw = vx * wx + vy * wy + vz * wz;
		double det = uu * vv - uv * uv;
		double s = uu < 1e-12 ? 0 : det < 1e-9 * uu * vv ? 0 : clamp((uv * vw - vv * uw) / det);
		double t = vv < 1e-12 ? 0 : clamp((uv * s + vw) / vv);
		if (uu >= 1e-12) s = clamp((uv * t - uw) / uu);
		double dx = wx + s * ux - t * vx;
		double dy = wy + s * uy - t * vy;
		double dz = wz + s * uz - t * vz;
		return new double[] {s, t, dx * dx + dy * dy + dz * dz};
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	// ------------------------------------------------------------------ cutting

	/**
	 * Cuts it at a place ({@link Near#at}): what's left on both sides, with a gap of this many blocks between. A side with nothing left to see is a piece without
	 * points.
	 */
	public List<FiberPiece> cut(double at, double gap) {
		if (points.size() < 2) {
			return List.of(this, NONE);
		}
		int i = (int) Math.max(0, Math.min(points.size() - 2, Math.floor(at)));
		Point a = points.get(i);
		Point b = points.get(i + 1);
		double length = Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y) + (b.z - a.z) * (b.z - a.z));
		double half = length < 1e-6 ? 1 : gap / 2 / length;
		double end = at - i - half;
		double begin = at - i + half;
		List<Point> before = new ArrayList<>(points.subList(0, i + 1));
		if (end > 0) before.add(a.towards(b, end));
		List<Point> after = new ArrayList<>();
		if (begin < 1) after.add(a.towards(b, begin));
		after.addAll(points.subList(i + 1, points.size()));
		return List.of(visible(before), visible(after));
	}

	private static FiberPiece visible(List<Point> points) {
		return points.size() < 2 ? NONE : new FiberPiece(points);
	}

	// ------------------------------------------------------------------ laying it

	/**
	 * The places from one point to another where the fiber gets a point, {@link #SPACING} apart, without the one it starts from: as many as fit in between, so the
	 * last one may be a little before {@code to}. x, y and z each.
	 */
	public static List<double[]> places(double ax, double ay, double az, double bx, double by, double bz) {
		double length = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
		int n = (int) Math.floor(length / SPACING + 1e-9);
		if (n == 0) {
			return Collections.emptyList();
		}
		List<double[]> out = new ArrayList<>(n);
		for (int i = 1; i <= n; i++) {
			double t = i * SPACING / length;
			out.add(new double[] {ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t});
		}
		return out;
	}
}
