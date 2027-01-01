package net.blockflight.physics;

import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * The kamikaze drone's impact fuse: it fires on a real hit with the front of the drone.
 *
 * <p>"Front" is the FPV camera's axis (body forward tilted up by the camera angle) rather than the bare nose. At speed
 * a quad flies pitched far forward, and the uptilted camera is what points along the flight path, so whatever is in
 * the middle of the goggles is what sets it off. Level landings, backing or sliding sideways into something, and
 * glancing scrapes don't.
 *
 * <p>Left behind armed, the drone falls and tumbles instead of flying at something, so then a hit of {@link #MIN_SPEED} from
 * any side does it (DroneEntity). Lying on the ground is far below that: gravity presses it down at 0.02 m/s.
 */
public final class ImpactFuse {
	/** Slowest hit, in m/s into the obstacle, that fires the fuse. */
	public static final double MIN_SPEED = 2.0;
	/** The hit must come from within this angle of the camera axis. */
	public static final double MAX_ANGLE_DEG = 60;
	private static final double MIN_COS = Math.cos(Math.toRadians(MAX_ANGLE_DEG));

	/** What becomes of a hit: it sets a warhead off, or why not. */
	public enum Verdict { GOES_OFF, TOO_SLOW, NOT_THE_NOSE }

	private ImpactFuse() {
	}

	/** See {@link #triggers}. */
	public static Verdict judge(Vector3dc velocityIntoObstacle, Quaterniondc rot, double cameraAngleDeg) {
		if (triggers(velocityIntoObstacle, rot, cameraAngleDeg)) return Verdict.GOES_OFF;
		return velocityIntoObstacle.length() >= MIN_SPEED ? Verdict.NOT_THE_NOSE : Verdict.TOO_SLOW;
	}

	/**
	 * @param velocityIntoObstacle world-frame velocity (m/s) towards what was hit, e.g. {@link DroneState#impactVelocity}
	 * @param rot                  the drone's orientation
	 * @param cameraAngleDeg       FPV camera uptilt in degrees
	 */
	public static boolean triggers(Vector3dc velocityIntoObstacle, Quaterniondc rot, double cameraAngleDeg) {
		double speed = velocityIntoObstacle.length();
		if (!(speed >= MIN_SPEED)) {
			return false;
		}
		return velocityIntoObstacle.dot(cameraAxis(rot, cameraAngleDeg, new Vector3d())) / speed >= MIN_COS;
	}

	/** World-frame direction the FPV camera looks along. */
	public static Vector3d cameraAxis(Quaterniondc rot, double cameraAngleDeg, Vector3d dest) {
		double a = Math.toRadians(cameraAngleDeg);
		return rot.transform(dest.set(0, Math.sin(a), -Math.cos(a)));
	}
}
