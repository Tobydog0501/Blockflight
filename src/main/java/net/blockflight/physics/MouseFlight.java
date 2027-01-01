package net.blockflight.physics;

import org.joml.Vector3d;

/**
 * Keyboard and mouse in angle mode, for pilots without a radio. The nose goes where the mouse points and stays there, like the view of a player who looks around, and the quad tilts forward
 * and back by as much as the mouse was pushed. The tilt stays, as with a thumb that holds the stick, until the pilot lets go of it.
 */
public final class MouseFlight {
	/** So far (degrees) the mouse can be ahead of a quad that turns more slowly. From half a turn on, the nose would come round the other way. */
	private static final double MOST_AHEAD = 150;
	/** The quad turns in as many of its response times ({@link DroneProfile#angularResponseMs}) as it takes not to swing past. */
	private static final double UNHURRIED = 3;

	/** How far it's tilted forward (degrees). */
	private double tilt;
	/** Where the nose is to point (degrees, like {@link DroneState#yawDegrees()}). */
	private double heading;
	private final Vector3d tmp = new Vector3d();

	/** The mouse was moved: the nose goes this much further to the right, and it's tilted this much further forward (degrees). */
	public void move(DroneState s, double right, double forward, double maxAngle) {
		double nose = s.yawDegrees();
		heading = nose + Rates.clamp(wrap(heading - nose) + right, -MOST_AHEAD, MOST_AHEAD);
		tilt = Rates.clamp(tilt + forward, -maxAngle, maxAngle);
	}

	/** Lets go of the stick: the quad levels out. */
	public void level() {
		tilt = 0;
	}

	/** Something else flies the quad: once the mouse does again, it starts level, and with the nose where it points then. */
	public void letGo(DroneState s) {
		tilt = 0;
		heading = s.yawDegrees();
	}

	/** Adds the mouse to the sticks of the keyboard. Its yaw keys (A and D) tilt the quad sideways here, because the mouse does the turning. */
	public void sticks(FlightInput sticks, DroneState s, DroneProfile p) {
		double maxAngle = Rates.clamp(p.maxAngle, 1, 89);
		double max = Math.toRadians(maxAngle);
		double right = Math.sin(Rates.clamp(sticks.roll + sticks.yaw, -1, 1) * max);
		double forward = Math.sin(Rates.clamp(sticks.pitch + tilt / maxAngle, -1, 1) * max);
		// The greatest angle counts for both together: full forward and full sideways at once would lay the quad on its side.
		double less = Math.min(1, Math.sin(max) / Math.max(1e-9, Math.hypot(right, forward)));
		sticks.roll = Math.asin(right * less) / max;
		sticks.pitch = Math.asin(forward * less) / max;
		sticks.yaw = yawStick(s, p);
	}

	/** The yaw stick that turns the nose to where the mouse points. Asked for every physics step, so that the quad turns the same at any frame rate. */
	public double yawStick(DroneState s, DroneProfile p) {
		if (s.up(tmp).y <= 0) return 0; // upside down, left is right: it has to come round first
		// A tilted quad turns about its own axis, which swings the nose round faster than about the world's.
		Vector3d nose = s.forward(tmp);
		double level = Math.hypot(nose.x, nose.z);
		double seconds = UNHURRIED * Math.max(1, p.angularResponseMs) / 1000;
		return Rates.stickFor(p.rateType, p.yawRates, wrap(heading - s.yawDegrees()) * level / seconds);
	}

	/** An angle as -180..180 degrees: the short way round. */
	private static double wrap(double degrees) {
		return degrees - 360 * Math.rint(degrees / 360);
	}
}
