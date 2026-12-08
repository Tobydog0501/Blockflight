package net.blockflight.physics;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Betaflight-style GPS Rescue: an autopilot that flies the quad home in angle mode. It climbs to a safe altitude,
 * flies back over the home point, descends slowly and reports {@link Phase#LANDED} on touchdown (the caller then
 * disarms). Close to home it just lands where it is.
 */
public final class GpsRescue {
	public enum Phase { CLIMB, RETURN, DESCEND, LANDED }

	/** Closer than this (m, horizontally) to home when the rescue starts, the quad lands where it is. */
	public static final double MIN_DISTANCE = 10;
	private static final double CLIMB_SPEED = 5;
	private static final double FINAL_DESCENT_SPEED = 1;
	/** Over home (m, horizontally) before it starts to descend. */
	private static final double ARRIVE_RADIUS = 3;
	private static final double MAX_TILT_DEG = 35;
	/** Seconds without progress on the way home before it climbs higher to clear what's in the way. */
	private static final double STUCK_SECONDS = 3;

	/** Ground speed on the way home (m/s). */
	public double speed = 12;
	/** Descent speed (m/s). */
	public double descentSpeed = 2;

	private Phase phase = Phase.LANDED;
	private final Vector3d target = new Vector3d();
	private double altitude;
	private double verticalIntegral;
	private final Vector3d velocityIntegral = new Vector3d();
	private double stuckSeconds;
	private double landedSeconds;
	private final Vector3d tmpA = new Vector3d();
	private final Vector3d tmpB = new Vector3d();

	/**
	 * Takes over.
	 *
	 * @param safeAltitude world Y to fly home at (never lower than where the quad already is)
	 */
	public void start(DroneState s, Vector3dc home, double safeAltitude) {
		double dx = home.x() - s.pos.x;
		double dz = home.z() - s.pos.z;
		boolean near = dx * dx + dz * dz < MIN_DISTANCE * MIN_DISTANCE;
		target.set(near ? s.pos.x : home.x(), home.y(), near ? s.pos.z : home.z());
		altitude = Math.max(safeAltitude, s.pos.y);
		phase = near ? Phase.DESCEND : Phase.CLIMB;
		verticalIntegral = 0;
		velocityIntegral.zero();
		stuckSeconds = 0;
		landedSeconds = 0;
	}

	public Phase phase() {
		return phase;
	}

	/** Raises the altitude it flies home at (e.g. higher terrain ahead). Never lowers it. */
	public void raiseAltitude(double y) {
		altitude = Math.max(altitude, y);
	}

	public double altitude() {
		return altitude;
	}

	/** Works out the sticks for one physics step ({@link DronePhysics#DT}) and writes them, in angle mode, to out. */
	public void control(DroneState s, DroneProfile p, FlightInput out, double dt) {
		out.mode = FlightMode.ANGLE;
		out.turtle = false;
		if (phase == Phase.LANDED) {
			out.set(0, 0, 0, 0);
			return;
		}
		double dx = target.x - s.pos.x;
		double dz = target.z - s.pos.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		double vh = Math.sqrt(s.vel.x * s.vel.x + s.vel.z * s.vel.z);

		// What happens next, and the horizontal/vertical speeds it asks for.
		Vector3d wantVel = tmpA.zero();
		double wantVz;
		switch (phase) {
			case CLIMB -> {
				// Brake and hold still while climbing; head home once high enough.
				wantVz = Math.min(CLIMB_SPEED, (altitude - s.pos.y) * 1.2);
				if (s.pos.y > altitude - 1.5) {
					phase = Phase.RETURN;
				}
			}
			case RETURN -> {
				double v = Math.min(speed, 0.6 * dist);
				wantVel.set(dx / Math.max(1e-6, dist) * v, 0, dz / Math.max(1e-6, dist) * v);
				wantVz = Math.max(-descentSpeed, Math.min(CLIMB_SPEED, (altitude - s.pos.y) * 1.2));
				stuckSeconds = vh < 1 && dist > ARRIVE_RADIUS * 2 ? stuckSeconds + dt : 0;
				if (stuckSeconds > STUCK_SECONDS) {
					altitude += 8; // something is in the way: go over it
					stuckSeconds = 0;
				}
				if (dist < ARRIVE_RADIUS && vh < 2.5) {
					phase = Phase.DESCEND;
				}
			}
			default -> { // DESCEND
				double v = Math.min(3, 0.8 * dist);
				wantVel.set(dx / Math.max(1e-6, dist) * v, 0, dz / Math.max(1e-6, dist) * v);
				wantVz = s.pos.y - target.y > 3 ? -descentSpeed : -Math.min(descentSpeed, FINAL_DESCENT_SPEED);
				landedSeconds = s.onGround ? landedSeconds + dt : 0;
				if (landedSeconds > 0.25) {
					phase = Phase.LANDED;
					out.set(0, 0, 0, 0);
					return;
				}
			}
		}

		// Horizontal: tilt towards the acceleration that closes the velocity error (PI, so wind is held off too).
		Vector3d err = tmpB.set(wantVel.x - s.vel.x, 0, wantVel.z - s.vel.z);
		velocityIntegral.fma(dt * 0.4, err);
		clampLength(velocityIntegral, 4);
		double ax = err.x * 1.2 + velocityIntegral.x;
		double az = err.z * 1.2 + velocityIntegral.z;
		Vector3d fwd = s.forward(tmpB);
		double fx = fwd.x;
		double fz = fwd.z;
		double fl = Math.sqrt(fx * fx + fz * fz);
		if (fl < 1e-3) {
			fx = 0;
			fz = -1;
		} else {
			fx /= fl;
			fz /= fl;
		}
		// Right of forward (Y up): (-fz, fx).
		double aForward = ax * fx + az * fz;
		double aRight = ax * -fz + az * fx;
		double g = Math.max(0.1, p.gravity);
		double maxTilt = Math.min(MAX_TILT_DEG, p.maxAngle);
		double pitchDeg = clamp(Math.toDegrees(Math.atan(aForward / g)), -maxTilt, maxTilt);
		double rollDeg = clamp(Math.toDegrees(Math.atan(aRight / g)), -maxTilt, maxTilt);
		double roll = clamp(rollDeg / p.maxAngle, -1, 1);
		double pitch = clamp(pitchDeg / p.maxAngle, -1, 1);

		// Yaw: face where it's going (home), gently.
		double yaw = 0;
		if (phase == Phase.RETURN && dist > ARRIVE_RADIUS) {
			double cross = fz * dx - fx * dz; // (forward x toHome).y
			double dot = fx * dx + fz * dz;
			double angle = Math.atan2(cross, dot); // > 0: home is to the left
			yaw = clamp(-angle * 0.5, -0.35, 0.35);
		}

		// Vertical: PI on climb rate around the hover throttle, compensating for tilt, battery and props.
		double vzErr = wantVz - s.vel.y;
		verticalIntegral = clamp(verticalIntegral + vzErr * dt * 1.5, -4, 4);
		double accel = clamp(vzErr * 2.5 + verticalIntegral, -0.8 * g, 1.5 * g);
		double tilt = Math.toRadians(Math.max(Math.abs(pitchDeg), Math.abs(rollDeg)));
		double power = p.batteryEnabled ? Battery.thrustScale(s, p) : 1.0;
		if (p.propDamage) {
			power *= Math.max(0.05, s.meanPropHealth());
		}
		double hover = DronePhysics.hoverMotorFraction(p) / Math.sqrt(Math.max(0.05, power) * Math.max(0.3, Math.cos(tilt)));
		double motor = clamp(hover * Math.sqrt(Math.max(0, (g + accel) / g)), 0, 1);
		out.set(roll, pitch, yaw, stickFor(motor, p));
	}

	/** The throttle stick that gives this motor command (the inverse of {@link ThrottleCurve#motorCommand}). */
	public static double stickFor(double motor, DroneProfile p) {
		if (motor <= ThrottleCurve.motorCommand(0, p)) return 0;
		if (motor >= ThrottleCurve.motorCommand(1, p)) return 1;
		double lo = 0;
		double hi = 1;
		for (int i = 0; i < 24; i++) {
			double mid = (lo + hi) / 2;
			if (ThrottleCurve.motorCommand(mid, p) < motor) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		return (lo + hi) / 2;
	}

	private static void clampLength(Vector3d v, double max) {
		double l = v.length();
		if (l > max) v.mul(max / l);
	}

	private static double clamp(double v, double min, double max) {
		return Math.max(min, Math.min(max, v));
	}
}
