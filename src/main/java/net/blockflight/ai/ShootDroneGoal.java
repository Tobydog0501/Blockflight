package net.blockflight.ai;

import java.util.EnumSet;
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
			if (dist <= bestDist && mob.getSensing().hasLineOfSight(d)) {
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
			return false;
		}
		double keep = range(a) * KEEP_RANGE;
		return mob.distanceToSqr(d) <= keep * keep && unseenTicks < FORGET_TICKS;
	}

	@Override
	public void start() {
		unseenTicks = 0;
		((DroneShooterMob) mob).blockflight$setEngagedDrone(drone);
		mob.setAggressive(true);
		if (attack != null) {
			attack.start();
		}
	}

	@Override
	public void stop() {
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
}
