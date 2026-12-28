package net.blockflight.npc;

import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.LevelCollider;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.TiltBox;
import net.blockflight.server.Jamming;
import net.blockflight.server.PilotSessions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * A mob's drone in the air: tick by tick it moves on along its {@link FlightPath}, which was fixed when it set off, and leans as a real one would. If a block is in the
 * way it crashes, or goes off if it's armed. Jammed, or with a broken prop, it falls, by the physics that every drone without a pilot has.
 */
public final class NpcFlight {
	public enum State { FLYING, LANDED, LOST }

	private static final double TICK = 0.05;
	/** So long before the end of its way (seconds) touching the ground is landing. */
	private static final double LANDING = 2.5;
	/** How quickly it leans (the part of the way each tick) and turns (degrees a tick). */
	private static final double LEAN = 0.35;
	private static final double TURN = 9;
	/** With a prop worse than this it can't be held any more. */
	static final float PROP = 0.5F;
	/** How long (seconds) a pack lasts. */
	private static final double PACK = 330;
	/** An armed one doesn't go off this close (blocks) to where it set off: that's its own pilot. */
	private static final double SAFE = 6;
	/** Half as wide as a drone (blocks). */
	private static final double WIDE = 0.15;

	private final FlightPath path;
	private final boolean toSpot;
	/** What it keeps its nose to while it circles, or null: ahead. */
	private final @Nullable Vector3dc middle;
	private final Vector3dc from;
	private final Jamming.Nearby jammers = new Jamming.Nearby();
	private final Quaterniond rot = new Quaterniond();
	private double yaw = Double.NaN;
	private int ticks;
	private long ticked = Long.MAX_VALUE;
	private State state = State.FLYING;

	/** @param toSpot it isn't meant to land */
	public NpcFlight(FlightPath path, boolean toSpot, @Nullable Vector3dc middle) {
		this.path = path;
		this.toSpot = toSpot;
		this.middle = middle;
		this.from = path.at(0).pos();
	}

	public State state() {
		return state;
	}

	/** How long it has been in the air (seconds), and how long the whole flight is. */
	public double time() {
		return ticks * TICK;
	}

	public double duration() {
		return path.duration();
	}

	/** Whether it hasn't moved for this many ticks: the drone is where the world stands still, too far from any player. */
	boolean stuck(long now, int most) {
		if (ticked == Long.MAX_VALUE) ticked = now;
		return now - ticked > most;
	}

	/** Once a server tick, from the drone itself. */
	public void tick(ServerLevel level, DroneEntity drone) {
		if (state != State.FLYING) {
			return;
		}
		if (ticks == 0 && Double.isNaN(yaw)) {
			yaw = drone.getYRot();
			rot.set(FlightPath.attitude(new Vector3d(), new Vector3d(), yaw));
		}
		ticks++;
		ticked = level.getGameTime();
		FlightPath.Moment m = path.at(time());
		face(m);
		rot.slerp(FlightPath.attitude(m.vel(), m.acc(), yaw), LEAN);

		DroneProfile hardware = drone.frame().hardware();
		Vector3d half = TiltBox.half(rot, hardware, new Vector3d());
		Vector3d at = new Vector3d(drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ());
		Vector3d step = new Vector3d(m.pos()).sub(at);
		LevelCollider collider = new LevelCollider(level);
		collider.depenetrate(at, half);
		Vector3d went = collider.collide(at, half, step, new Vector3d());
		boolean blocked = went.distanceSquared(step) > 1e-6;
		at.add(went);
		boolean caught = collider.holds(at, half);
		boolean landing = !toSpot && path.duration() - time() < LANDING;
		drone.applyState(at.x, at.y, at.z, m.vel().x(), m.vel().y(), m.vel().z(), rot, motor(m), true);
		if (ticks % 20 == 0) {
			drone.setWear((float) Math.max(0.05, 1 - time() / PACK), drone.propHealth(), 0);
		}

		Vec3 somebody = toSpot && drone.isPayloadArmed() && at.distance(from) > SAFE ? touched(level, drone, at, went) : null;
		if (somebody != null) {
			drone.goOff(level, somebody.x, somebody.y, somebody.z);
			state = State.LOST;
		} else if (caught || blocked && !landing) {
			crash(level, drone, at);
		} else if (time() >= path.duration() || landing && blocked) {
			if (toSpot) {
				letGo(drone); // there was nothing to hit: it falls down there
			} else {
				state = State.LANDED;
				drone.endNpcFlight();
			}
		} else {
			Jamming.update(level, drone, jammers);
			if (drone.jam() >= 1 || broken(drone)) letGo(drone);
		}
	}

	/** Turns its nose to the middle of its circle, or to where it's flying. */
	private void face(FlightPath.Moment m) {
		double want = yaw;
		if (middle != null && time() > 4 && path.duration() - time() > 8) {
			want = Math.toDegrees(Math.atan2(-(middle.x() - m.pos().x()), middle.z() - m.pos().z()));
		} else if (Math.hypot(m.vel().x(), m.vel().z()) > 1.5) {
			want = Math.toDegrees(Math.atan2(-m.vel().x(), m.vel().z()));
		}
		yaw += Mth.clamp(Mth.wrapDegrees(want - yaw), -TURN, TURN);
	}

	/** How fast its motors turn: enough to carry it, and more the harder it's pushed. */
	private static float motor(FlightPath.Moment m) {
		double pull = new Vector3d(m.acc()).fma(0.28, m.vel()).add(0, 9.81, 0).length() / 9.81;
		return (float) Mth.clamp(0.36 * Math.sqrt(pull), 0.15, 1);
	}

	private static boolean broken(DroneEntity drone) {
		for (float p : drone.propHealth()) {
			if (p < PROP) return true;
		}
		return false;
	}

	/** Where it has touched somebody on its last step, or null. */
	private static @Nullable Vec3 touched(ServerLevel level, DroneEntity drone, Vector3d at, Vector3d step) {
		Vec3 to = new Vec3(at.x, at.y, at.z);
		Vec3 from = to.subtract(step.x, step.y, step.z);
		Vec3 first = null;
		for (Entity e : level.getEntities(drone, new AABB(from, to).inflate(WIDE), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
			AABB box = e.getBoundingBox().inflate(WIDE);
			Vec3 hit = box.contains(from) ? from : box.clip(from, to).orElse(null);
			if (hit != null && (first == null || hit.distanceToSqr(from) < first.distanceToSqr(from))) first = hit;
		}
		return first;
	}

	private void crash(ServerLevel level, DroneEntity drone, Vector3d at) {
		if (drone.isPayloadArmed()) {
			drone.goOff(level, at.x, at.y, at.z);
			state = State.LOST;
		} else {
			letGo(drone);
		}
	}

	/** Nobody flies it any more: it falls. */
	public void letGo(DroneEntity drone) {
		if (state == State.FLYING) {
			state = State.LOST;
			drone.endNpcFlight();
			PilotSessions.falls(drone);
		}
	}

	/** Where it is and how fast it goes (blocks a second), to fly on from there. */
	static Vector3d position(DroneEntity drone) {
		return new Vector3d(drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ());
	}

	static Vector3d velocity(DroneEntity drone) {
		Vec3 v = drone.getDeltaMovement();
		return new Vector3d(v.x * 20, v.y * 20, v.z * 20);
	}

	/** It takes over from another flight in the air, so that the drone doesn't twitch. */
	NpcFlight after(NpcFlight other) {
		rot.set(other.rot);
		yaw = other.yaw;
		return this;
	}
}
