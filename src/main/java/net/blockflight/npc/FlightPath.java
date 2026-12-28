package net.blockflight.npc;

import java.util.ArrayList;
import java.util.List;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * The way of a drone that a mob flies. It's worked out once, before the drone sets off, from the places it passes, and never changes after that: where the drone will
 * be is known for every moment. Corners are rounded, bends are flown slower, and it takes its time to get up to speed and to slow down. Lengths are in blocks, times in
 * seconds.
 */
public final class FlightPath {
	/** A place on the way, and how fast it's flown to from the one before. */
	public record Stop(double x, double y, double z, double speed) {
	}

	/** Where the drone is at a moment, how fast, and how that changes. */
	public record Moment(Vector3dc pos, Vector3dc vel, Vector3dc acc) {
	}

	/** How far apart the points are that the way is cut into, and how far (in points, to each side) a corner is rounded. */
	private static final double STEP = 0.5;
	private static final int ROUND = 8;
	/** How it's flown: the most it speeds up or slows down, and the most it's pushed aside in a bend (blocks per second, squared). */
	public enum Style {
		CALM(3, 4.5), QUICK(5, 7);

		final double pull;
		final double bend;

		Style(double pull, double bend) {
			this.pull = pull;
			this.bend = bend;
		}
	}

	private static final double SLOWEST = 0.6;
	/** What the air takes: a drone leans forward by this much of its speed. And the most it leans (degrees). */
	private static final double DRAG = 0.28;
	private static final double GRAVITY = 9.81;
	private static final double MOST_TILT = 50;

	private final Vector3d[] points;
	/** The speed at each point, and when it gets there. */
	private final double[] speeds;
	private final double[] times;

	/**
	 * @param from where it sets off, and {@code speed}, how fast it is there
	 * @param stops at least one
	 * @param halt whether it comes to a halt at the last one
	 */
	public FlightPath(Vector3dc from, double speed, List<Stop> stops, boolean halt, Style style) {
		List<Vector3d> raw = new ArrayList<>();
		List<Double> limits = new ArrayList<>();
		raw.add(new Vector3d(from));
		limits.add(stops.get(0).speed);
		for (Stop s : stops) {
			Vector3d a = raw.get(raw.size() - 1);
			Vector3d b = new Vector3d(s.x, s.y, s.z);
			int n = (int) Math.max(1, Math.ceil(a.distance(b) / STEP));
			for (int i = 1; i <= n; i++) {
				raw.add(a.lerp(b, (double) i / n, new Vector3d()));
				limits.add(s.speed);
			}
		}
		points = rounded(rounded(raw.toArray(new Vector3d[0])));
		int n = points.length;
		speeds = new double[n];
		for (int i = 0; i < n; i++) speeds[i] = Math.min(limits.get(i), inBend(i, style.bend));
		speeds[0] = Math.max(0, speed);
		if (halt) speeds[n - 1] = 0;
		// No faster than it can have got there, and no faster than it can still slow down from.
		for (int i = 1; i < n; i++) speeds[i] = Math.min(speeds[i], Math.sqrt(speeds[i - 1] * speeds[i - 1] + 2 * style.pull * points[i].distance(points[i - 1])));
		for (int i = n - 2; i > 0; i--) speeds[i] = Math.min(speeds[i], Math.sqrt(speeds[i + 1] * speeds[i + 1] + 2 * style.pull * points[i].distance(points[i + 1])));
		times = new double[n];
		for (int i = 1; i < n; i++) {
			times[i] = times[i - 1] + points[i].distance(points[i - 1]) / Math.max(SLOWEST / 2, (speeds[i] + speeds[i - 1]) / 2);
		}
	}

	/** Every point in the middle of its neighbours. The ends stay where they are. */
	private static Vector3d[] rounded(Vector3d[] in) {
		Vector3d[] out = new Vector3d[in.length];
		for (int i = 0; i < in.length; i++) {
			int w = Math.min(ROUND, Math.min(i, in.length - 1 - i));
			Vector3d sum = new Vector3d();
			for (int k = i - w; k <= i + w; k++) sum.add(in[k]);
			out[i] = sum.div(2 * w + 1);
		}
		return out;
	}

	/** How fast a bend can be flown. */
	private double inBend(int i, double bend) {
		if (i == 0 || i == points.length - 1) return Double.MAX_VALUE;
		Vector3d in = points[i].sub(points[i - 1], new Vector3d());
		Vector3d out = points[i + 1].sub(points[i], new Vector3d());
		double length = (in.length() + out.length()) / 2;
		if (in.length() < 1e-6 || out.length() < 1e-6) return SLOWEST;
		double turn = in.angle(out) / length;
		return turn < 1e-6 ? Double.MAX_VALUE : Math.max(SLOWEST, Math.sqrt(bend / turn));
	}

	/** How long it takes. */
	public double duration() {
		return times[times.length - 1];
	}

	/** Where it ends. */
	public Vector3dc end() {
		return points[points.length - 1];
	}

	private int before(double time) {
		int lo = 0;
		int hi = times.length - 2;
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (times[mid] <= time) {
				lo = mid;
			} else {
				hi = mid - 1;
			}
		}
		return lo;
	}

	private Vector3d position(double time) {
		double t = Math.max(0, Math.min(duration(), time));
		int i = before(t);
		double span = times[i + 1] - times[i];
		if (span <= 0) return new Vector3d(points[i]);
		double s = (t - times[i]) / span;
		// Its speed changes evenly from one point to the next.
		double a = speeds[i];
		double b = speeds[i + 1];
		double part = a + b < 1e-9 ? s : (2 * a * s + (b - a) * s * s) / (a + b);
		return points[i].lerp(points[i + 1], part, new Vector3d());
	}

	private static final double DT = 0.05;

	private Vector3d velocity(double time) {
		double a = Math.max(0, time - DT);
		double b = Math.min(duration(), time + DT);
		return b - a < 1e-9 ? new Vector3d() : position(b).sub(position(a)).div(b - a);
	}

	/** Where it is at a time after it set off. After the end it stays there. */
	public Moment at(double time) {
		double t = Math.max(0, Math.min(duration(), time));
		double a = Math.max(0, t - 2 * DT);
		double b = Math.min(duration(), t + 2 * DT);
		return new Moment(position(t), velocity(t), b - a < DT ? new Vector3d() : velocity(b).sub(velocity(a)).div(b - a));
	}

	/**
	 * How a quadcopter leans that moves like this: its props push it up and to where it's being pushed. {@code yaw}: where its nose points, in Minecraft's degrees.
	 */
	public static Quaterniond attitude(Vector3dc vel, Vector3dc acc, double yaw) {
		Vector3d up = new Vector3d(acc).fma(DRAG, vel).add(0, GRAVITY, 0);
		double flat = Math.hypot(up.x, up.z);
		double most = Math.max(1, up.y) * Math.tan(Math.toRadians(MOST_TILT));
		if (flat > most) {
			up.x *= most / flat;
			up.z *= most / flat;
		}
		up.y = Math.max(1, up.y);
		return new Quaterniond().rotationTo(new Vector3d(0, 1, 0), up.normalize()).rotateY(Math.toRadians(180 - yaw));
	}
}
