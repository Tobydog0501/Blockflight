package net.blockflight.physics;

import java.util.Random;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Quadcopter flight model. Pure Java (JOML only) so it can be unit tested and run on either side.
 *
 * <p>The model is deliberately "sim-like" rather than a full motor/PID simulation:
 * <ul>
 *   <li>Angular: the flight controller is assumed to track the commanded body rates with a first-order lag
 *   ({@code angularResponseMs}), plus prop-wash disturbance.</li>
 *   <li>Linear: thrust along body up (with spool-up lag and airspeed falloff), gravity, and anisotropic
 *   body-frame quadratic drag.</li>
 *   <li>Collision: axis-aligned box swept against the world, with restitution and Coulomb friction.</li>
 * </ul>
 */
public final class DronePhysics {
	/** Fixed simulation step: 500 Hz. */
	public static final double DT = 1.0 / 500.0;
	/** Scales the user-facing "air friction" number to a quadratic drag constant in N/(m/s)^2. */
	public static final double DRAG_SCALE = 0.03;
	private static final double GROUND_FRICTION = 0.6;
	/** Linear drag (1/s) while submerged. */
	private static final double WATER_DRAG = 4.0;

	public enum Event { NONE, CRASH, WATER }

	private final Random random = new Random();
	private final Vector3d washNoise = new Vector3d();
	private final Vector3d tmpA = new Vector3d();
	private final Vector3d tmpB = new Vector3d();
	private final Vector3d tmpC = new Vector3d();
	private final Quaterniond tmpQ = new Quaterniond();

	/**
	 * Advances the state by {@link #DT}.
	 *
	 * @return an event that the caller should react to (e.g. disarm on crash)
	 */
	public Event step(DroneState s, FlightInput in, DroneProfile p, Collider world) {
		final double dt = DT;
		Event event = Event.NONE;

		// ---------------- Angular ----------------
		Vector3d target = targetRates(s, in, p, tmpA);
		if (s.armed) {
			double k = 1.0 - Math.exp(-dt / Math.max(1e-4, p.angularResponseMs / 1000.0));
			s.omega.x += (target.x - s.omega.x) * k;
			s.omega.y += (target.y - s.omega.y) * k;
			s.omega.z += (target.z - s.omega.z) * k;
			applyPropWash(s, p, dt);
		} else if (s.onGround) {
			s.omega.mul(Math.pow(0.02, dt)); // friction with the ground kills spin quickly
			settleOnGround(s, dt);
		} else {
			s.omega.mul(Math.pow(0.6, dt)); // tumbling slowly loses energy in the air
		}
		integrateBodyRates(s.rot, s.omega, dt, tmpQ);

		// ---------------- Motors ----------------
		double command = 0;
		if (s.armed && !in.turtle) {
			command = ThrottleCurve.motorCommand(in.throttle, p);
		}
		double km = 1.0 - Math.exp(-dt / Math.max(1e-4, p.motorResponseMs / 1000.0));
		s.motor += (command - s.motor) * km;

		// ---------------- Forces ----------------
		double mass = p.massKg();
		Vector3d up = s.up(tmpB);
		double axialSpeed = Math.max(0, s.vel.dot(up));
		double eff = 1.0 - p.propEfficiencyFalloff * Math.min(1.0, axialSpeed / Math.max(1, p.propPitchSpeed));
		// Static thrust grows roughly with RPM squared, and RPM roughly with motor output.
		double thrust = s.motor * s.motor * p.maxThrustNewtons() * eff;

		Vector3d accel = tmpC.set(up).mul(thrust / mass);
		accel.y -= p.gravity;

		// Body-frame anisotropic quadratic drag.
		double speed = s.vel.length();
		if (speed > 1e-6) {
			Vector3d vb = s.rot.transformInverse(new Vector3d(s.vel));
			double k = p.airFriction * DRAG_SCALE * speed;
			vb.set(-vb.x * k * p.airGrip, -vb.y * k * p.topDrag, -vb.z * k);
			s.rot.transform(vb);
			accel.fma(1.0 / mass, vb);
		}

		double hw = p.hitboxSize / 2.0;
		double hh = p.hitboxHeight() / 2.0;
		s.inWater = world.inWater(s.pos, hw, hh);
		if (s.inWater) {
			// Heavy damping plus a little buoyancy.
			accel.fma(-WATER_DRAG, s.vel);
			accel.y += p.gravity * 0.9;
			s.omega.mul(Math.pow(0.01, dt));
			if (s.armed && !p.waterproof) {
				event = Event.WATER;
			}
		}

		s.vel.fma(dt, accel);

		// ---------------- Collision ----------------
		Vector3d delta = new Vector3d(s.vel).mul(dt);
		Vector3d allowed = world.collide(s.pos, hw, hh, delta, new Vector3d());
		s.pos.add(allowed);

		boolean hitX = Math.abs(allowed.x - delta.x) > 1e-7;
		boolean hitY = Math.abs(allowed.y - delta.y) > 1e-7;
		boolean hitZ = Math.abs(allowed.z - delta.z) > 1e-7;
		s.onGround = hitY && delta.y < 0;
		s.impactVelocity.set(hitX ? s.vel.x : 0, hitY ? s.vel.y : 0, hitZ ? s.vel.z : 0);

		double impact = 0;
		if (hitX) impact = Math.max(impact, resolveAxis(s, 0, p));
		if (hitY) impact = Math.max(impact, resolveAxis(s, 1, p));
		if (hitZ) impact = Math.max(impact, resolveAxis(s, 2, p));
		s.lastImpact = impact;

		if (impact > 3.0) {
			// Hard hits knock the quad around; gentle landings and small drops don't.
			double kick = Math.min(impact - 3.0, 30) * 0.6;
			s.omega.add(random.nextGaussian() * kick, random.nextGaussian() * kick * 0.3, random.nextGaussian() * kick);
		}
		if (impact > p.crashThreshold && !p.invincible && s.armed) {
			event = Event.CRASH;
		}
		return event;
	}

	/**
	 * Rotates {@code rot} by body-frame angular velocity {@code omega} over {@code dt}: rot = rot * exp(omega dt).
	 * (JOML's Quaterniond.integrate applies the rotation in the world frame, which is wrong for a quad's gyros.)
	 */
	public static void integrateBodyRates(Quaterniond rot, Vector3d omega, double dt, Quaterniond tmp) {
		double ax = omega.x * dt;
		double ay = omega.y * dt;
		double az = omega.z * dt;
		double angle = Math.sqrt(ax * ax + ay * ay + az * az);
		if (angle > 1e-12) {
			tmp.fromAxisAngleRad(ax / angle, ay / angle, az / angle, angle);
			rot.mul(tmp).normalize();
		}
	}

	/** Commanded body rates (rad/s) from the sticks, for the current flight mode. */
	Vector3d targetRates(DroneState s, FlightInput in, DroneProfile p, Vector3d dest) {
		double roll = Math.toRadians(Rates.rate(p.rateType, p.rollRates, in.roll));
		double pitch = Math.toRadians(Rates.rate(p.rateType, p.pitchRates, in.pitch));
		double yaw = Math.toRadians(Rates.rate(p.rateType, p.yawRates, in.yaw));

		if (in.turtle) {
			// Flip-over-after-crash: sticks directly spin the quad around roll/pitch.
			double r = Math.toRadians(300);
			return dest.set(-in.pitch * r, 0, -in.roll * r);
		}

		if (in.mode == FlightMode.ANGLE || in.mode == FlightMode.HORIZON) {
			// Current attitude relative to the horizon.
			Vector3d up = s.up(new Vector3d());
			Vector3d right = s.rot.transform(new Vector3d(1, 0, 0));
			Vector3d fwd = s.forward(new Vector3d());
			double curRoll = Math.toDegrees(Math.asin(Rates.clamp(-right.y, -1, 1)));
			double curPitch = Math.toDegrees(Math.asin(Rates.clamp(-fwd.y, -1, 1)));
			if (up.y < 0) {
				// Upside down: push back towards level by the shortest way.
				curRoll = curRoll >= 0 ? 180 - curRoll : -180 - curRoll;
			}
			double wantRoll = in.roll * p.maxAngle;
			double wantPitch = in.pitch * p.maxAngle;
			double levelRoll = Math.toRadians((wantRoll - curRoll) * p.selfLevelStrength);
			double levelPitch = Math.toRadians((wantPitch - curPitch) * p.selfLevelStrength);
			if (in.mode == FlightMode.ANGLE) {
				roll = levelRoll;
				pitch = levelPitch;
			} else {
				// Horizon: self-level near center stick, pure acro at full deflection.
				double w = 1.0 - Math.max(Math.abs(in.roll), Math.abs(in.pitch));
				roll = roll * (1 - w) + levelRoll * w;
				pitch = pitch * (1 - w) + levelPitch * w;
			}
		}

		// Sign conventions (right-hand rule in body frame):
		// roll right  = negative rotation about +Z (forward is -Z)
		// pitch fwd   = negative rotation about +X (nose down)
		// yaw right   = negative rotation about +Y
		return dest.set(-pitch, -yaw, -roll);
	}

	private void applyPropWash(DroneState s, DroneProfile p, double dt) {
		if (p.propWash <= 0) {
			return;
		}
		Vector3d up = s.up(new Vector3d());
		double sink = -s.vel.dot(up); // speed falling into our own wash
		if (sink < 1.5 || s.motor < 0.08) {
			washNoise.mul(Math.pow(0.001, dt));
			return;
		}
		double intensity = p.propWash * Math.min(1.0, (sink - 1.5) / 8.0) * (1.0 - Math.abs(s.motor - 0.4));
		// Smooth random walk so the wobble feels like oscillation, not white noise.
		washNoise.mul(Math.pow(0.0005, dt));
		washNoise.add(random.nextGaussian() * 60 * dt, random.nextGaussian() * 20 * dt, random.nextGaussian() * 60 * dt);
		double amp = Math.toRadians(250) * intensity;
		s.omega.fma(amp * dt * 60, washNoise);
	}

	/** A resting, disarmed quad slowly falls flat onto its top or bottom. */
	private void settleOnGround(DroneState s, double dt) {
		Vector3d up = s.up(new Vector3d());
		Vector3d targetUp = new Vector3d(0, up.y >= 0 ? 1 : -1, 0);
		double angle = up.angle(targetUp);
		if (angle < 1e-3) {
			return;
		}
		Vector3d axis = up.cross(targetUp, new Vector3d());
		if (axis.lengthSquared() < 1e-12) {
			return;
		}
		axis.normalize();
		double step = Math.min(angle, 6.0 * dt);
		tmpQ.identity().rotateAxis(step, axis.x, axis.y, axis.z);
		tmpQ.mul(s.rot, s.rot);
		s.rot.normalize();
	}

	/** Bounce plus Coulomb friction for a collision on one axis. Returns the impact speed. */
	private static double resolveAxis(DroneState s, int axis, DroneProfile p) {
		double vn = s.vel.get(axis);
		double impact = Math.abs(vn);
		double newVn = impact < 1.0 ? 0 : -vn * p.bounciness;
		double dvn = Math.abs(newVn - vn);
		s.vel.setComponent(axis, newVn);

		// Friction on the tangential components, proportional to the normal impulse.
		double t1 = s.vel.get((axis + 1) % 3);
		double t2 = s.vel.get((axis + 2) % 3);
		double tSpeed = Math.sqrt(t1 * t1 + t2 * t2);
		if (tSpeed > 1e-9) {
			double reduce = Math.min(tSpeed, GROUND_FRICTION * dvn);
			double scale = (tSpeed - reduce) / tSpeed;
			s.vel.setComponent((axis + 1) % 3, t1 * scale);
			s.vel.setComponent((axis + 2) % 3, t2 * scale);
		}
		return impact;
	}

	/** Motor output (0..1) at which a level quad hovers, ignoring drag. Useful for tests and the UI. */
	public static double hoverMotorFraction(DroneProfile p) {
		return Math.sqrt(p.massKg() * p.gravity / p.maxThrustNewtons());
	}
}
