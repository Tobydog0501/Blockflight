package net.blockflight.entity;

import org.joml.Quaterniond;
import org.joml.Quaternionfc;
import org.joml.Vector3d;

/**
 * Where a drone was in the last moments, and how it lay in the air: a point for every server tick, just as it was sent to the players around. They see it that much
 * later, so this is what was on their screens.
 */
final class DroneTrail {
	/** How far back it goes (ticks). */
	static final int TICKS = 24;
	/** Further than that (blocks) nothing flies in a tick: it was put somewhere else. */
	private static final double JUMP = 8;

	private final double[] x = new double[TICKS];
	private final double[] y = new double[TICKS];
	private final double[] z = new double[TICKS];
	private final Quaterniond[] rot = new Quaterniond[TICKS];
	private long newest = Long.MIN_VALUE;
	private int known;

	/** Where its centre is at this game time. Every tick, or the trail starts anew. */
	void add(long time, double cx, double cy, double cz, Quaternionfc q) {
		if (time == newest) return;
		if (time != newest + 1 || known > 0 && distance(index(newest), cx, cy, cz) > JUMP) known = 0;
		newest = time;
		known = Math.min(TICKS, known + 1);
		int i = index(time);
		x[i] = cx;
		y[i] = cy;
		z[i] = cz;
		rot[i] = new Quaterniond(q.x(), q.y(), q.z(), q.w());
	}

	/** Whether there's anything to go by: none for a drone that hasn't ticked yet. */
	boolean isEmpty() {
		return known == 0;
	}

	/** Where it was so many ticks before its newest point; if that's longer ago than is known, where it was first. */
	Vector3d position(double ago, Vector3d to) {
		double a = Math.max(0, Math.min(known - 1, ago));
		int i = index(newest - (long) Math.floor(a));
		int j = index(newest - (long) Math.ceil(a));
		double t = a - Math.floor(a);
		return to.set(x[i] + (x[j] - x[i]) * t, y[i] + (y[j] - y[i]) * t, z[i] + (z[j] - z[i]) * t);
	}

	/** How it lay in the air then. */
	Quaterniond rotation(double ago, Quaterniond to) {
		double a = Math.max(0, Math.min(known - 1, ago));
		return rot[index(newest - (long) Math.floor(a))].slerp(rot[index(newest - (long) Math.ceil(a))], a - Math.floor(a), to);
	}

	private double distance(int i, double cx, double cy, double cz) {
		return Math.sqrt((x[i] - cx) * (x[i] - cx) + (y[i] - cy) * (y[i] - cy) + (z[i] - cz) * (z[i] - cz));
	}

	private static int index(long time) {
		return (int) Math.floorMod(time, (long) TICKS);
	}
}
