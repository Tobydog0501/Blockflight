package net.blockflight.npc;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.npc.FlightPath.Stop;
import net.blockflight.npc.FlightPath.Style;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** The ways that mobs' drones take ({@link FlightPath}): around a place and home again, or to a spot. All of them go up first, and over whatever is on the way. */
public final class Routes {
	/** How high the ground is: the height of the first free block over everything that stands there. */
	public interface Ground {
		int top(int x, int z);
	}

	/** How far (blocks) a scout keeps above what's under its circle, and any drone above what's on its way. */
	private static final double OVER_CIRCLE = 9;
	private static final double OVER_WAY = 8;
	/** How high it goes at least before it sets off, above where it stood. */
	private static final double UP = 10;
	private static final double CLIMB = 6;
	private static final double LAND = 2.5;
	/** How far it goes down on its circle from one corner to the next, until it's at its height. */
	private static final double SINK = 2;
	/** How steep the last leg to a spot goes down (degrees), and how far past the spot it would go on: it has to hit something. */
	private static final double DOWN = 38;
	private static final double PAST = 2.5;
	private static final int CORNERS = 32;

	private Routes() {
	}

	/** The highest ground on the straight way from here to there. */
	static double highest(Ground ground, double x0, double z0, double x1, double z1) {
		double length = Math.hypot(x1 - x0, z1 - z0);
		int n = (int) Math.ceil(length) + 1;
		double top = Double.NEGATIVE_INFINITY;
		for (int i = 0; i <= n; i++) {
			double x = x0 + (x1 - x0) * i / n;
			double z = z0 + (z1 - z0) * i / n;
			for (int side = -1; side <= 1; side++) {
				// (To both sides too: a drone is wider than a line.)
				double ox = length < 1e-6 ? 0 : -(z1 - z0) / length * side;
				double oz = length < 1e-6 ? 0 : (x1 - x0) / length * side;
				top = Math.max(top, ground.top((int) Math.floor(x + ox), (int) Math.floor(z + oz)));
			}
		}
		return top;
	}

	/** How high a scout circles there: {@code above} over the ground in the middle, but clear of everything under its circle. */
	static double circleHeight(Ground ground, double x, double z, double radius, double above) {
		double top = ground.top((int) Math.floor(x), (int) Math.floor(z)) + above;
		for (int i = 0; i < 4 * CORNERS; i++) {
			double a = Math.PI * i / (2 * CORNERS);
			for (double r = radius - 2; r <= radius + 2; r += 2) {
				top = Math.max(top, ground.top((int) Math.floor(x + r * Math.cos(a)), (int) Math.floor(z + r * Math.sin(a))) + OVER_CIRCLE);
			}
		}
		return top;
	}

	/**
	 * A scout's flight: up, over to a circle around a place, round and round it, back and down to where it stood.
	 *
	 * @param seconds how long it's on its circle, about
	 */
	public static FlightPath scouting(Vector3dc home, double x, double z, double radius, double above, double speed, double seconds, boolean clockwise, Ground ground) {
		double height = circleHeight(ground, x, z, radius, above);
		double begin = Math.atan2(home.z() - z, home.x() - x);
		int corners = (int) Math.max(CORNERS, Math.ceil(seconds * speed / (2 * Math.PI * radius) * CORNERS));
		List<Stop> way = new ArrayList<>();
		// On its circle where that's nearest to home, or from inside: a scout can also circle around its own pilot.
		double ex = x + radius * Math.cos(begin);
		double ez = z + radius * Math.sin(begin);
		double over = Math.max(home.y() + UP, highest(ground, home.x(), home.z(), ex, ez) + OVER_WAY);
		way.add(new Stop(home.x(), over, home.z(), CLIMB));
		// It stays over everything on the way, also over what stands right beside its circle, and only goes down on the circle: that's clear of the ground at any height.
		double high = Math.max(over, height);
		way.add(new Stop(ex, high, ez, speed));
		for (int i = 1; i <= corners; i++) {
			double a = begin + (clockwise ? 1 : -1) * 2 * Math.PI * i / CORNERS;
			high = Math.max(height, high - SINK);
			way.add(new Stop(x + radius * Math.cos(a), high, z + radius * Math.sin(a), speed));
		}
		Stop last = way.get(way.size() - 1);
		home(way, new Vector3d(last.x(), last.y(), last.z()), home, speed, ground);
		return new FlightPath(home, 0, way, true, Style.CALM);
	}

	/** Back home from wherever it is in the air, moving like this. */
	public static FlightPath back(Vector3dc from, Vector3dc velocity, Vector3dc home, double speed, Ground ground) {
		List<Stop> way = new ArrayList<>();
		// A little on in the direction it's flying: it can't turn on the spot.
		Vector3d on = new Vector3d(from).add(new Vector3d(velocity.x(), Math.max(0, velocity.y()), velocity.z()).mul(0.8));
		way.add(new Stop(on.x, on.y, on.z, speed));
		home(way, on, home, speed, ground);
		return new FlightPath(from, velocity.length(), way, true, Style.CALM);
	}

	private static void home(List<Stop> way, Vector3dc from, Vector3dc home, double speed, Ground ground) {
		double over = Math.max(home.y() + UP, highest(ground, from.x(), from.z(), home.x(), home.z()) + OVER_WAY);
		if (over > from.y()) way.add(new Stop(from.x(), over, from.z(), CLIMB));
		way.add(new Stop(home.x(), over, home.z(), speed));
		way.add(new Stop(home.x(), home.y() + 1.5, home.z(), LAND));
		way.add(new Stop(home.x(), home.y(), home.z(), LAND / 2));
	}

	/** To a spot: up, over everything on the way, and from there in a straight line down to it. That's where it ends, or at whatever is in the way. */
	public static FlightPath toSpot(Vector3dc home, Vector3dc spot, double speed, Ground ground) {
		double dx = spot.x() - home.x();
		double dz = spot.z() - home.z();
		double far = Math.hypot(dx, dz);
		double over = Math.max(Math.max(home.y(), spot.y()) + UP, highest(ground, home.x(), home.z(), spot.x(), spot.z()) + OVER_WAY);
		// Where it starts to go down: near the spot it's as steep as it has to be.
		double run = Math.min((over - spot.y()) / Math.tan(Math.toRadians(DOWN)), Math.max(0, far - 3));
		double ux = far < 1e-6 ? 1 : dx / far;
		double uz = far < 1e-6 ? 0 : dz / far;
		Vector3d brink = new Vector3d(spot.x() - ux * run, over, spot.z() - uz * run);
		Vector3d down = new Vector3d(spot).sub(brink).normalize();
		List<Stop> way = new ArrayList<>();
		way.add(new Stop(home.x(), over, home.z(), CLIMB));
		way.add(new Stop(brink.x, brink.y, brink.z, speed));
		way.add(new Stop(spot.x() + down.x * PAST, spot.y() + down.y * PAST, spot.z() + down.z * PAST, speed));
		return new FlightPath(home, 0, way, false, Style.QUICK);
	}
}
