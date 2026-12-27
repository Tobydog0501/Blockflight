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
 *   ({@code angularResponseMs}), plus prop-wash disturbance, as far as it has props left to do it with.</li>
 *   <li>Linear: thrust along body up (with spool-up lag and airspeed falloff), gravity, and anisotropic
 *   body-frame quadratic drag.</li>
 *   <li>Collision: an axis-aligned box around the tilted quad ({@link TiltBox}), swept against the world, with restitution
 *   and Coulomb friction.</li>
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
	/** Per-step spin decay: on the ground, tumbling in the air, in water. */
	private static final double GROUND_SPIN_DECAY = Math.pow(0.02, DT);
	private static final double AIR_SPIN_DECAY = Math.pow(0.6, DT);
	private static final double WATER_SPIN_DECAY = Math.pow(0.01, DT);
	/** Per-step decay of the prop-wash random walk: calm air, and while in the wash. */
	private static final double WASH_CALM_DECAY = Math.pow(0.001, DT);
	private static final double WASH_DECAY = Math.pow(0.0005, DT);

	/**
	 * Response time (ms) of the stock 5" ({@link DroneProfile#angularResponseMs}): prop wash shakes a quad that answers
	 * more slowly than this no harder than it shakes the 5".
	 */
	static final double WASH_REFERENCE_MS = 28;

	/** Per-step decay of the gust turbulence random walk. */
	private static final double TURBULENCE_DECAY = Math.pow(0.002, DT);
	/** Roll/pitch thrust imbalance (fraction of total) a flight controller can still hold level against. */
	static final double FC_AUTHORITY = 0.15;
	/** Rotation (rad/s) per unit of thrust imbalance beyond what the flight controller can correct. */
	private static final double IMBALANCE_RATE = Math.toRadians(3000);
	/** Prop positions in the body frame (forward = -Z, right = +X), unit length, by DroneState.FRONT_LEFT etc. */
	private static final double[][] PROP_DIR = {
		{-Math.sqrt(0.5), -Math.sqrt(0.5)}, {Math.sqrt(0.5), -Math.sqrt(0.5)},
		{-Math.sqrt(0.5), Math.sqrt(0.5)}, {Math.sqrt(0.5), Math.sqrt(0.5)},
	};

	/** What the caller should react to. BATTERY_EMPTY: the pack just went flat and the motors cut. TANGLED: a net has just caught it. */
	public enum Event { NONE, CRASH, WATER, BATTERY_EMPTY, TANGLED }

	private final Random random;
	private final TiltBox box = new TiltBox();
	private final Vector3d washNoise = new Vector3d();
	private final Vector3d turbulenceNoise = new Vector3d();
	private final Vector3d vibrationNoise = new Vector3d();
	private final Vector3d tmpA = new Vector3d();
	private final Vector3d tmpB = new Vector3d();
	private final Vector3d tmpC = new Vector3d();
	private final Vector3d tmpD = new Vector3d();
	private final Vector3d tmpE = new Vector3d();
	private final Vector3d tmpF = new Vector3d();
	private final Quaterniond tmpQ = new Quaterniond();
	// First-order lag factors per step, cached for the response times they were computed from.
	private double angularMs = Double.NaN;
	private double angularK;
	private double motorMs = Double.NaN;
	private double motorK;

	public DronePhysics() {
		this.random = new Random();
	}

	/** Repeatable prop wash and crash tumbles, for tests. */
	DronePhysics(long seed) {
		this.random = new Random(seed);
	}

	/**
	 * Advances the state by {@link #DT}.
	 *
	 * @return an event that the caller should react to (e.g. disarm on crash)
	 */
	public Event step(DroneState s, FlightInput in, DroneProfile p, Collider world) {
		final double dt = DT;
		Event event = Event.NONE;
		if (s.tangled) {
			if (world.holds(s.pos, TiltBox.half(s.rot, p, tmpA))) {
				hang(s, p, dt);
				return event;
			}
			s.tangled = false; // the net is gone
		}

		// ---------------- Angular ----------------
		box.beforeTurn(s, p);
		boolean propsHurt = p.propDamage && s.worstPropHealth() < 1;
		// How much of a hold the motors have on the quad: full while the props add up to at least a whole one, none with every
		// prop gone (or the motors off). The rest is left to the ground and the air.
		double hold = !s.armed ? 0 : propsHurt ? Math.min(1, 4 * s.meanPropHealth()) : 1;
		if (hold > 0) {
			Vector3d target = targetRates(s, in, p, tmpA);
			double uneven = propsHurt ? hold * freeToTip(s, p) : 0;
			if (uneven > 0) {
				addImbalance(s, uneven, target);
			}
			double k = angularK(p.angularResponseMs) * hold;
			s.omega.x += (target.x - s.omega.x) * k;
			s.omega.y += (target.y - s.omega.y) * k;
			s.omega.z += (target.z - s.omega.z) * k;
			applyPropWash(s, p, hold, dt);
			if (uneven > 0) {
				applyVibration(s, uneven, dt);
			}
		}
		if (hold < 1) {
			coast(s, 1 - hold, dt);
		}
		if (in.turbulence > 0 && !s.onGround) {
			applyTurbulence(s, in.turbulence, dt);
		}
		integrateBodyRates(s.rot, s.omega, dt, tmpQ);
		Vector3d half = box.afterTurn(s, p, world);

		// ---------------- Motors ----------------
		double command = 0;
		if (s.armed && !in.turtle && !(p.batteryEnabled && s.batteryEmpty)) {
			command = ThrottleCurve.motorCommand(in.throttle, p);
		}
		double km = motorK(p.motorResponseMs);
		s.motor += (command - s.motor) * km;
		double power = 1;
		if (p.batteryEnabled) {
			if (Battery.step(s, p, dt)) {
				event = Event.BATTERY_EMPTY;
			}
			power = Battery.thrustScale(s, p);
		}
		if (p.propDamage) {
			power *= s.meanPropHealth();
		}

		// ---------------- Forces ----------------
		double mass = p.massKg();
		Vector3d up = s.up(tmpB);
		// The props and the drag work on the airspeed (velocity relative to the wind).
		Vector3d air = tmpF.set(s.vel).sub(in.wind);
		double axialSpeed = Math.max(0, air.dot(up));
		double eff = 1.0 - p.propEfficiencyFalloff * Math.min(1.0, axialSpeed / Math.max(1, p.propPitchSpeed));
		// Static thrust grows roughly with RPM squared, and RPM roughly with motor output.
		double thrust = s.motor * s.motor * p.maxThrustNewtons() * eff * power;

		Vector3d accel = tmpC.set(up).mul(thrust / mass);
		accel.y -= p.gravity;

		// Body-frame anisotropic quadratic drag.
		double speed = air.length();
		if (speed > 1e-6) {
			Vector3d vb = s.rot.transformInverse(tmpD.set(air));
			double k = p.airFriction * DRAG_SCALE * speed;
			vb.set(-vb.x * k * p.airGrip, -vb.y * k * p.topDrag, -vb.z * k);
			s.rot.transform(vb);
			accel.fma(1.0 / mass, vb);
		}

		s.inWater = world.inWater(s.pos);
		if (s.inWater) {
			// Heavy damping plus a little buoyancy.
			accel.fma(-WATER_DRAG, s.vel);
			accel.y += p.gravity * 0.9;
			s.omega.mul(WATER_SPIN_DECAY);
			if (s.armed && !p.waterproof) {
				event = Event.WATER;
			}
		}

		s.vel.fma(dt, accel);

		// ---------------- Collision ----------------
		Vector3d delta = tmpD.set(s.vel).mul(dt);
		Vector3d allowed = world.collide(s.pos, half, delta, tmpE);
		s.pos.add(allowed);

		boolean hitX = Math.abs(allowed.x - delta.x) > 1e-7;
		boolean hitY = Math.abs(allowed.y - delta.y) > 1e-7;
		boolean hitZ = Math.abs(allowed.z - delta.z) > 1e-7;
		s.onGround = hitY && delta.y < 0;
		s.impactVelocity.set(hitX ? s.vel.x : 0, hitY ? s.vel.y : 0, hitZ ? s.vel.z : 0);

		// A net catches what has hit it, and not already what ends a step right in front of it: the impact fuse has to know how hard it hit. In a cobweb there's nothing to hit.
		boolean hit = hitX || hitY || hitZ;
		if (world.inWeb(s.pos) || hit && world.catches(s.pos, half)) {
			if (!hit) s.impactVelocity.set(s.vel);
			s.tangled = true;
			s.onGround = false;
			hold(s);
			return Event.TANGLED;
		}

		double impact = 0;
		if (hitX) impact = Math.max(impact, resolveAxis(s, 0, p));
		if (hitY) impact = Math.max(impact, resolveAxis(s, 1, p));
		if (hitZ) impact = Math.max(impact, resolveAxis(s, 2, p));

		if (impact > 3.0) {
			// Hard hits knock the quad around; gentle landings and small drops don't.
			double kick = Math.min(impact - 3.0, 30) * 0.6;
			s.omega.add(random.nextGaussian() * kick, random.nextGaussian() * kick * 0.3, random.nextGaussian() * kick);
		}
		if (p.propDamage && !p.invincible && impact > p.propToughness) {
			damageProps(s, p);
		}
		if (impact > p.crashThreshold && !p.invincible && s.armed) {
			event = Event.CRASH;
		}
		return event;
	}

	/** Caught in a net: it stays where and as it is. Only its pack recovers. */
	private static void hang(DroneState s, DroneProfile p, double dt) {
		s.impactVelocity.zero();
		hold(s);
		if (p.batteryEnabled) {
			Battery.step(s, p, dt);
		}
	}

	private static void hold(DroneState s) {
		s.vel.zero();
		s.omega.zero();
		s.motor = 0; // the props are wound up in it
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

	private double angularK(double ms) {
		if (ms != angularMs) {
			angularMs = ms;
			angularK = 1.0 - Math.exp(-DT / Math.max(1e-4, ms / 1000.0));
		}
		return angularK;
	}

	private double motorK(double ms) {
		if (ms != motorMs) {
			motorMs = ms;
			motorK = 1.0 - Math.exp(-DT / Math.max(1e-4, ms / 1000.0));
		}
		return motorK;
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
			Vector3d up = s.up(tmpD);
			Vector3d right = s.rot.transform(tmpE.set(1, 0, 0));
			Vector3d fwd = s.forward(tmpF);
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

	/**
	 * What the ground and the air do to a quad its motors don't hold: it's laid flat, or its spin slows down.
	 *
	 * @param share how much of that it gets, 1 with the motors off
	 */
	private void coast(DroneState s, double share, double dt) {
		if (s.onGround) {
			s.omega.mul(Math.pow(GROUND_SPIN_DECAY, share)); // friction with the ground kills spin quickly
			settleOnGround(s, dt * share);
		} else {
			s.omega.mul(Math.pow(AIR_SPIN_DECAY, share)); // tumbling slowly loses energy in the air
		}
	}

	private void applyPropWash(DroneState s, DroneProfile p, double hold, double dt) {
		if (p.propWash <= 0) {
			return;
		}
		Vector3d up = s.up(tmpD);
		double sink = -s.vel.dot(up); // speed falling into our own wash
		if (sink < 1.5 || s.motor < 0.08) {
			washNoise.mul(WASH_CALM_DECAY);
			return;
		}
		double intensity = p.propWash * Math.min(1.0, (sink - 1.5) / 8.0) * (1.0 - Math.abs(s.motor - 0.4));
		// Smooth random walk so the wobble feels like oscillation, not white noise.
		washNoise.mul(WASH_DECAY);
		washNoise.add(random.nextGaussian() * 60 * dt, random.nextGaussian() * 20 * dt, random.nextGaussian() * 60 * dt);
		double amp = Math.toRadians(250) * intensity * washScale(p) * hold;
		s.omega.fma(amp * dt * 60, washNoise);
	}

	/**
	 * How hard the wash kicks this quad, relative to the stock 5". The kick goes straight into the rotation rate and the
	 * flight controller takes {@link DroneProfile#angularResponseMs} to take it out again, so on its own a slow quad
	 * would wobble more. But a quad is slow because it's big (heavy props, more inertia), and the same turbulence turns
	 * it less: so the kick shrinks with the response time and a slow quad wobbles no more than the 5" (the frame's
	 * {@link DroneProfile#propWash} then says how much). A payload is different: hovering heavier takes more thrust,
	 * which makes a stronger downwash (its speed grows with the square root of the thrust), so the kick grows with the
	 * square root of the weight carried. For the 5" the two cancel, so it flies as it always has, loaded or not; the 7"
	 * and 10" shake about 60 % as hard as the 5" empty, and at full load a little less than the empty 5" (PropWashTest).
	 */
	static double washScale(DroneProfile p) {
		double settle = Math.min(1.0, WASH_REFERENCE_MS / Math.max(1e-3, p.angularResponseMs));
		double empty = p.massGrams - p.payloadGrams;
		double load = p.payloadGrams > 0 && empty > 0 ? Math.sqrt(p.massGrams / empty) : 1.0;
		return settle * load;
	}

	/**
	 * Chips the props that took a hit: the ones facing the direction the quad moved into the obstacle. A hit on the
	 * top of the frame reaches all four, a landing on its belly none.
	 */
	private void damageProps(DroneState s, DroneProfile p) {
		double speed = s.impactVelocity.length();
		if (speed <= p.propToughness) {
			return;
		}
		Vector3d dir = s.rot.transformInverse(tmpE.set(s.impactVelocity).div(speed));
		double amount = Math.min(1.0, (speed - p.propToughness) / 10.0);
		double top = Math.max(0, dir.y);
		for (int i = 0; i < 4; i++) {
			double side = Math.max(0, dir.x * PROP_DIR[i][0] + dir.z * PROP_DIR[i][1]);
			double exposure = Math.min(1.0, side + top);
			s.propHealth[i] = Math.max(0, s.propHealth[i] - amount * exposure);
		}
	}

	/**
	 * How much (0..1) uneven props can move the quad: freely in the air, but on the ground its weight holds it down until
	 * they lift about half of it.
	 */
	private static double freeToTip(DroneState s, DroneProfile p) {
		double weight = p.massKg() * p.gravity;
		if (!s.onGround || weight <= 0) {
			return 1;
		}
		double thrust = s.motor * s.motor * p.maxThrustNewtons() * s.meanPropHealth();
		return Rates.clamp(2 * thrust / weight - 1, 0, 1);
	}

	/**
	 * Uneven props push the quad over towards the weak side. The flight controller makes up for a small imbalance
	 * (only the vibration remains); past that the quad rolls, pitches or spins away from what the sticks ask.
	 *
	 * @param uneven how much of that they can do, 0..1
	 */
	private static void addImbalance(DroneState s, double uneven, Vector3d target) {
		double[] h = s.propHealth;
		double total = Math.max(1e-6, h[0] + h[1] + h[2] + h[3]);
		double right = ((h[0] + h[2]) - (h[1] + h[3])) / total; // > 0: the right side is weaker
		double front = ((h[2] + h[3]) - (h[0] + h[1])) / total; // > 0: the front is weaker
		double yaw = ((h[0] + h[3]) - (h[1] + h[2])) / total;
		double torque = Math.min(1.0, s.motor * 2.5) * uneven; // idle props push little
		target.z -= beyondAuthority(right) * IMBALANCE_RATE * torque; // roll right = negative Z
		target.x -= beyondAuthority(front) * IMBALANCE_RATE * torque; // nose down = negative X
		target.y -= beyondAuthority(yaw) * IMBALANCE_RATE * 0.3 * torque;
	}

	private static double beyondAuthority(double imbalance) {
		return Math.signum(imbalance) * Math.max(0, Math.abs(imbalance) - FC_AUTHORITY);
	}

	/** Damaged props shake the quad, more the worse they are and the faster they spin ({@code uneven} as in addImbalance). */
	private void applyVibration(DroneState s, double uneven, double dt) {
		double amp = (1.0 - s.meanPropHealth()) * s.motor * uneven;
		if (amp <= 0) {
			return;
		}
		vibrationNoise.mul(WASH_DECAY);
		vibrationNoise.add(random.nextGaussian() * 60 * dt, random.nextGaussian() * 20 * dt, random.nextGaussian() * 60 * dt);
		s.omega.fma(Math.toRadians(400) * amp * dt * 60, vibrationNoise);
	}

	/** Gusts knock the quad around a little, like prop wash. */
	private void applyTurbulence(DroneState s, double turbulence, double dt) {
		turbulenceNoise.mul(TURBULENCE_DECAY);
		turbulenceNoise.add(random.nextGaussian() * 40 * dt, random.nextGaussian() * 15 * dt, random.nextGaussian() * 40 * dt);
		s.omega.fma(Math.toRadians(90) * Math.min(1, turbulence) * dt * 60, turbulenceNoise);
	}

	/** A resting, disarmed quad slowly falls flat onto its top or bottom. */
	private void settleOnGround(DroneState s, double dt) {
		Vector3d up = s.up(tmpD);
		Vector3d targetUp = tmpE.set(0, up.y >= 0 ? 1 : -1, 0);
		double angle = up.angle(targetUp);
		if (angle < 1e-3) {
			return;
		}
		Vector3d axis = up.cross(targetUp, tmpF);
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
