package net.blockflight.npc;

import java.util.EnumSet;
import net.blockflight.entity.DroneEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/** A pillager that's a drone pilot stands where it is, its goggles on its eyes, and does nothing else ({@link DronePilots}). */
public final class PilotGoal extends Goal {
	private final Mob mob;

	public PilotGoal(Mob mob) {
		this.mob = mob;
		setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		return DronePilots.isPilot(mob);
	}

	@Override
	public void start() {
		mob.getNavigation().stop();
		mob.setAggressive(false);
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		mob.getNavigation().stop();
		mob.setTarget(null);
		DronePilots.present(mob);
		DroneEntity drone = DronePilots.drone(mob);
		if (drone != null) mob.getLookControl().setLookAt(drone, 10, 30);
	}
}
