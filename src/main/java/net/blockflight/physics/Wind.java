package net.blockflight.physics;

import org.joml.Vector3d;

/**
 * The wind, worked out from the game time and the place alone, so every client on a server feels the same wind without
 * any syncing. Each in-game day has its own direction and strength, blending into the next; gusts come and go on
 * top of that; the wind is weaker near the ground (log wind profile) and stronger in rain and thunder.
 */
public final class Wind {
	/** Mean wind (m/s) 10 m above the ground at 100% strength, on an average day. */
	public static final double BASE_SPEED = 2.5;
	/** Surface roughness length (m) of the log wind profile. */
	private static final double ROUGHNESS = 0.3;
	private static final double REFERENCE_HEIGHT = 10;
	private static final double MAX_HEIGHT_FACTOR = 1.8;
	private static final double TICKS_PER_DAY = 24000;

	private Wind() {
	}

	/**
	 * Wind (m/s, world frame) at a place and time.
	 *
	 * @param gameTime level game time in ticks (plus the partial tick, for smoothness)
	 * @param heightAboveGround metres above the ground under the drone; 0 or less is calm
	 * @param weather rain (0..1) and thunder (0..1) folded into one multiplier, see {@link #weatherFactor}
	 * @param strength 0..2: 1 = the default wind
	 * @param gusts 0..1: how much it gusts
	 */
	public static Vector3d at(double gameTime, double x, double z, double heightAboveGround, double weather, double strength,
		double gusts, Vector3d dest) {
		dest.zero();
		if (strength <= 0 || heightAboveGround <= ROUGHNESS) {
			return dest;
		}
		double day = gameTime / TICKS_PER_DAY;
		long d0 = (long) Math.floor(day);
		double blend = smooth(day - d0);
		// Direction: unwrap the angle between the two days so the blend takes the short way round.
		double a0 = hash(d0) * 2 * Math.PI;
		double a1 = hash(d0 + 1) * 2 * Math.PI;
		double da = Math.atan2(Math.sin(a1 - a0), Math.cos(a1 - a0));
		double angle = a0 + da * blend;
		double mean = BASE_SPEED * (0.4 + 1.2 * lerp(hash(d0 * 31 + 7), hash((d0 + 1) * 31 + 7), blend));

		// Gusts: smooth noise in time, shifted a little by position so nearby places agree but far ones differ.
		double t = gameTime / 20.0 + (x * 0.011 + z * 0.017);
		double g = noise(t, 0.31, 0.83, 1.97, 0.0);
		double turn = noise(t, 0.13, 0.47, 1.21, 1.7);
		double lift = noise(t, 0.41, 1.13, 2.63, 4.1);
		double speed = mean * Math.max(0, 1 + gusts * 0.7 * g) * strength * weather * heightFactor(heightAboveGround);
		angle += Math.toRadians(30) * gusts * turn;
		dest.set(Math.cos(angle) * speed, speed * 0.15 * gusts * lift, Math.sin(angle) * speed);
		return dest;
	}

	/** How hard gusts shake the quad (0..1) in this wind. */
	public static double turbulence(Vector3d wind, double gusts) {
		return Math.min(1, gusts * wind.length() / 10.0);
	}

	/** Wind multiplier for the weather: 1 in clear skies, 1.6 in rain, 2.5 in a thunderstorm. */
	public static double weatherFactor(double rain, double thunder) {
		return 1 + 0.6 * clamp01(rain) + 0.9 * clamp01(thunder);
	}

	/** Log wind profile, 1 at 10 m above the ground. */
	public static double heightFactor(double h) {
		if (h <= ROUGHNESS) return 0;
		return Math.min(MAX_HEIGHT_FACTOR, Math.log(h / ROUGHNESS) / Math.log(REFERENCE_HEIGHT / ROUGHNESS));
	}

	/** Sum of three sines at unrelated frequencies: smooth, never quite repeating, about -1..1. */
	private static double noise(double t, double f1, double f2, double f3, double phase) {
		return (Math.sin(t * f1 + phase) * 0.5 + Math.sin(t * f2 + phase * 2.3) * 0.3 + Math.sin(t * f3 + phase * 3.7) * 0.2);
	}

	/** 0..1 from a whole number, the same everywhere. */
	private static double hash(long n) {
		long h = n * 0x9E3779B97F4A7C15L;
		h ^= h >>> 31;
		h *= 0xBF58476D1CE4E5B9L;
		h ^= h >>> 29;
		return (h >>> 11) / (double) (1L << 53);
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	private static double lerp(double a, double b, double t) {
		return a + (b - a) * t;
	}

	private static double clamp01(double v) {
		return Math.max(0, Math.min(1, v));
	}
}
