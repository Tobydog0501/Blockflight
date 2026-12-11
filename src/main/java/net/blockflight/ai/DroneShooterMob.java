package net.blockflight.ai;

import net.blockflight.entity.DroneEntity;
import org.jspecify.annotations.Nullable;

/** Added to every {@code Mob} (MobMixin): the drone it is shooting at, if any. */
public interface DroneShooterMob {
	@Nullable DroneEntity blockflight$engagedDrone();

	void blockflight$setEngagedDrone(@Nullable DroneEntity drone);

	/** Whether this mob is busy shooting at a drone (so its own attack on its target holds fire). */
	static boolean engaged(Object mob) {
		return mob instanceof DroneShooterMob m && m.blockflight$engagedDrone() != null;
	}
}
