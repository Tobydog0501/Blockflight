package net.blockflight.ai;

import org.jspecify.annotations.Nullable;

/**
 * Aims a mob's projectile at a moving target: which way to shoot so that the projectile, moving the way vanilla moves
 * it tick by tick (drag, gravity, a fireball's acceleration), meets the target where it will be. Pure math in blocks and
 * ticks, no Minecraft classes.
 */
public final class Ballistics {
	/** Longest flight considered; a target further away (in ticks) can't be hit. */
	static final int MAX_TICKS = 100;
	/** Highest elevation tried (degrees): the low arc is always below it. */
	private static final double MAX_ELEVATION = 85;

	private Ballistics() {
	}

	/**
	 * How a projectile moves each tick, as vanilla does it.
	 *
	 * @param speed        launch speed (blocks/tick)
	 * @param gravity      taken off the vertical speed each tick
	 * @param drag         the speed is multiplied by this each tick (vanilla's air drag / inertia)
	 * @param acceleration added along the direction of flight each tick (fireballs)
	 * @param moveFirst    arrows move and then slow down and fall; throwables and fireballs fall, speed up and slow down,
	 *                     and then move (on 1.21.1 they move first too)
	 */
	public record Model(double speed, double gravity, double drag, double acceleration, boolean moveFirst) {
		/** Arrows and tridents (AbstractArrow). */
		public static Model arrow(double speed) {
			return new Model(speed, 0.05, 0.99, 0, true);
		}

		/** Thrown potions (ThrowableProjectile with the potion's gravity). */
		public static Model thrown(double speed, double gravity) {
			//? if >=1.21.11 {
			return new Model(speed, gravity, 0.99, 0, false);
			//?} else {
			/*return new Model(speed, gravity, 0.99, 0, true);
			*///?}
		}

		/** Fireballs (AbstractHurtingProjectile): launched at the acceleration, speeding up by it every tick. */
		public static Model hurting(double acceleration, double inertia) {
			//? if >=1.21.11 {
			return new Model(acceleration, 0, inertia, acceleration, false);
			//?} else {
			/*return new Model(acceleration, 0, inertia, acceleration, true);
			*///?}
		}

		/**
		 * Gun bullets (TaCZ's EntityKineticBullet): like an arrow they move first, then lose {@code friction} of their
		 * speed and fall by {@code gravity}.
		 */
		public static Model bullet(double speed, double gravity, double friction) {
			return new Model(speed, gravity, 1 - friction, 0, true);
		}

		/** Wind charges: a constant speed, no gravity. */
		public static Model straight(double speed) {
			return new Model(speed, 0, 1, 0, false);
		}
	}

	/** Which way to shoot (not normalized) and how many ticks the projectile takes to get there. */
	public record Shot(double x, double y, double z, double ticks) {
	}

	/**
	 * Aims from {@code (fx, fy, fz)} at a target now at {@code (tx, ty, tz)} moving {@code (vx, vy, vz)} blocks per
	 * tick, leading it by the flight time. Null if it can't be reached.
	 */
	public static @Nullable Shot aim(Model m, double fx, double fy, double fz, double tx, double ty, double tz, double vx, double vy, double vz) {
		double t = 0;
		Shot shot = null;
		for (int i = 0; i < 12; i++) {
			shot = aimAt(m, tx + vx * t - fx, ty + vy * t - fy, tz + vz * t - fz);
			if (shot == null) {
				return null;
			}
			if (Math.abs(shot.ticks - t) < 0.005) {
				break;
			}
			t = shot.ticks;
		}
		return shot;
	}

	/** Aims at a fixed point, {@code (dx, dy, dz)} away. Null if it can't be reached. */
	static @Nullable Shot aimAt(Model m, double dx, double dy, double dz) {
		double h = Math.sqrt(dx * dx + dz * dz);
		double dist = Math.sqrt(h * h + dy * dy);
		if (m.gravity == 0 || h < 1e-6) {
			double ticks = ticksToCover(m, dist);
			return Double.isNaN(ticks) ? null : new Shot(dx, dy, dz, ticks);
		}
		// Start at the straight line (which falls short under gravity) and raise the elevation until the shot reaches
		// the target's height at its distance: the low arc.
		double lo = Math.atan2(dy, h);
		double loMiss = heightAt(m, lo, h)[0] - dy;
		if (!(loMiss < 0)) {
			// NaN: never gets that far. Positive can't happen with gravity, but then the straight line is good enough.
			return Double.isNaN(loMiss) ? null : new Shot(dx, dy, dz, heightAt(m, lo, h)[1]);
		}
		double step = Math.toRadians(2);
		double hi = lo;
		double hiMiss = loMiss;
		while (hiMiss < 0) {
			lo = hi;
			hi += step;
			if (hi > Math.toRadians(MAX_ELEVATION)) {
				return null;
			}
			hiMiss = heightAt(m, hi, h)[0] - dy;
			if (Double.isNaN(hiMiss)) {
				hiMiss = -1; // too slow to get there this low: keep raising
			}
		}
		for (int i = 0; i < 30; i++) {
			double mid = (lo + hi) / 2;
			double miss = heightAt(m, mid, h)[0] - dy;
			if (Double.isNaN(miss) || miss < 0) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		double[] end = heightAt(m, hi, h);
		if (Double.isNaN(end[0])) {
			return null;
		}
		double c = Math.cos(hi);
		return new Shot(dx / h * c, Math.sin(hi), dz / h * c, end[1]);
	}

	/**
	 * Flies a shot at {@code elevation} (radians) in a vertical plane until it has covered {@code h} blocks
	 * horizontally. Returns {height there, ticks taken}, or NaN height if it never gets that far.
	 */
	static double[] heightAt(Model m, double elevation, double h) {
		double u = 0;
		double w = 0;
		double vu = m.speed * Math.cos(elevation);
		double vw = m.speed * Math.sin(elevation);
		for (int tick = 0; tick < MAX_TICKS; tick++) {
			double pu = u;
			double pw = w;
			if (m.moveFirst) {
				u += vu;
				w += vw;
			} else {
				vw -= m.gravity;
			}
			if (m.acceleration != 0) {
				double len = Math.sqrt(vu * vu + vw * vw);
				if (len > 0) {
					vu += vu / len * m.acceleration;
					vw += vw / len * m.acceleration;
				}
			}
			vu *= m.drag;
			vw *= m.drag;
			if (m.moveFirst) {
				vw -= m.gravity;
			} else {
				u += vu;
				w += vw;
			}
			if (u >= h) {
				double f = (h - pu) / (u - pu);
				return new double[] {pw + (w - pw) * f, tick + f};
			}
		}
		return new double[] {Double.NaN, Double.NaN};
	}

	/** Ticks for a shot without gravity to fly {@code dist} blocks; NaN if it takes too long. */
	static double ticksToCover(Model m, double dist) {
		// Along a straight line the model is one-dimensional; gravity is ignored (only used straight up or down).
		double[] r = heightAt(new Model(m.speed, 0, m.drag, m.acceleration, m.moveFirst), 0, dist);
		return r[1];
	}
}
