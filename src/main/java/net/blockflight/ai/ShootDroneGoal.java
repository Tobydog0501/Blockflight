package net.blockflight.ai;

import java.util.EnumSet;
import net.blockflight.Blockflight;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.server.PilotSessions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A hostile ranged mob shoots at a piloted drone it can see, with whatever it shoots (see {@link DroneAttacks}).
 *
 * <p>Drones come first: the goal runs at priority 0 and takes the LOOK flag, which every vanilla ranged attack goal
 * needs too, so the mob's own attack on its target waits while it is busy with a drone (and goes on afterwards). Only
 * LOOK, not MOVE: the mob still flees the sun, floats and wanders while it shoots. Vanilla attacks that don't use the
 * LOOK flag (the ghast's, the piglin's and the breeze's brain behaviors) are held off by mixins that check
 * {@link DroneShooterMob#engaged}.
 */
public final class ShootDroneGoal extends Goal {
	/** canUse is asked every other tick: look for drones about every 10 ticks. */
	private static final int SCAN_EVERY = 5;
	/** Ticks out of sight before the mob gives up on a drone. */
	private static final int FORGET_TICKS = 60;
	/** A drone this much further than the mob's range is given up on. */
	private static final double KEEP_RANGE = 1.25;

	/**
	 * {@code -Dblockflight.debugShootDrone=true} (or the environment variable {@code BLOCKFLIGHT_DEBUG_SHOOT_DRONE=true}):
	 * log what each mob's goal decides, for tracking down AI problems.
	 */
	static final boolean DEBUG = Boolean.getBoolean("blockflight.debugShootDrone") || "true".equals(System.getenv("BLOCKFLIGHT_DEBUG_SHOOT_DRONE"));

	private final Mob mob;
	private DroneAttacks.@Nullable Attack attack;
	private @Nullable DroneEntity drone;
	private int scanDelay;
	private int unseenTicks;

	public ShootDroneGoal(Mob mob) {
		this.mob = mob;
		this.scanDelay = mob.getRandom().nextInt(SCAN_EVERY) + 1;
		setFlags(EnumSet.of(Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (!ServerConfig.get().mobsShootDrones || !PilotSessions.anyoneFlying() || !(mob.level() instanceof ServerLevel level)) {
			return false;
		}
		if (--scanDelay > 0) {
			return false;
		}
		scanDelay = SCAN_EVERY;
		DroneAttacks.Attack a = DroneAttacks.forMob(mob);
		if (a == null) {
			trace(mob, "no attack (main hand {}, off hand {})", mob.getMainHandItem(), mob.getOffhandItem());
			return false;
		}
		DroneEntity d = nearestVisibleDrone(level, range(a));
		if (d == null) {
			return false;
		}
		attack = a;
		drone = d;
		return true;
	}

	private double range(DroneAttacks.Attack a) {
		return Math.min(a.range(), mob.getAttributeValue(Attributes.FOLLOW_RANGE));
	}

	private @Nullable DroneEntity nearestVisibleDrone(ServerLevel level, double range) {
		AABB box = mob.getBoundingBox().inflate(range);
		DroneEntity best = null;
		double bestDist = range * range;
		for (DroneEntity d : level.getEntitiesOfClass(DroneEntity.class, box, d -> d.isPiloted() && d.isAlive())) {
			double dist = mob.distanceToSqr(d);
			boolean inRange = dist <= bestDist;
			boolean seen = inRange && mob.getSensing().hasLineOfSight(d);
			trace(mob, "drone {} at {} blocks: in range {} (max {}), seen {}", d.getId(), String.format("%.1f", Math.sqrt(dist)), inRange,
				String.format("%.1f", range), seen);
			if (seen) {
				best = d;
				bestDist = dist;
			}
		}
		return best;
	}

	@Override
	public boolean canContinueToUse() {
		DroneEntity d = drone;
		DroneAttacks.Attack a = attack;
		if (d == null || a == null || !d.isAlive() || !d.isPiloted() || !ServerConfig.get().mobsShootDrones || !a.usable()) {
			trace(mob, "gives up: drone gone, rule off or weapon lost");
			return false;
		}
		double keep = range(a) * KEEP_RANGE;
		if (mob.distanceToSqr(d) > keep * keep || unseenTicks >= FORGET_TICKS) {
			trace(mob, "gives up: out of range or unseen for {} ticks", unseenTicks);
			return false;
		}
		return true;
	}

	@Override
	public void start() {
		trace(mob, "starts shooting at drone {} with {}", drone == null ? -1 : drone.getId(), attack == null ? null : attack.getClass().getSimpleName());
		unseenTicks = 0;
		((DroneShooterMob) mob).blockflight$setEngagedDrone(drone);
		mob.setAggressive(true);
		if (attack != null) {
			attack.start();
		}
	}

	@Override
	public void stop() {
		trace(mob, "stops");
		if (attack != null) {
			attack.stop();
		}
		((DroneShooterMob) mob).blockflight$setEngagedDrone(null);
		mob.setAggressive(false);
		attack = null;
		drone = null;
		scanDelay = SCAN_EVERY;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		DroneEntity d = drone;
		DroneAttacks.Attack a = attack;
		if (d == null || a == null || !(mob.level() instanceof ServerLevel level)) {
			return;
		}
		boolean seen = mob.getSensing().hasLineOfSight(d);
		unseenTicks = seen ? 0 : unseenTicks + 1;
		Vec3 c = d.getBoundingBox().getCenter();
		mob.getLookControl().setLookAt(c.x, c.y, c.z, 30F, 30F);
		a.tick(level, d, seen);
	}

	static void trace(Mob mob, String message, Object... args) {
		if (DEBUG) {
			Blockflight.LOGGER.info("[shoot-drone] {} #{}: " + message, prepend(mob.getType().toShortString(), mob.getId(), args));
		}
	}

	private static Object[] prepend(Object a, Object b, Object[] rest) {
		Object[] all = new Object[rest.length + 2];
		all[0] = a;
		all[1] = b;
		System.arraycopy(rest, 0, all, 2, rest.length);
		return all;
	}
}
