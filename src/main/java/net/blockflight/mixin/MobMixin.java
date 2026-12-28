package net.blockflight.mixin;

import net.blockflight.ai.DroneAttacks;
import net.blockflight.ai.DroneShooterMob;
import net.blockflight.ai.ShootDroneGoal;
import net.blockflight.entity.DroneEntity;
import net.blockflight.npc.PilotGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hostile ranged mobs shoot at drones: they get {@link ShootDroneGoal}, and remember which drone they're on. Pillagers can fly some ({@link PilotGoal}). */
@Mixin(Mob.class)
public abstract class MobMixin implements DroneShooterMob {
	@Shadow
	@Final
	protected GoalSelector goalSelector;

	@Unique
	private @Nullable DroneEntity blockflight$engagedDrone;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void blockflight$addShootDroneGoal(EntityType<? extends Mob> type, Level level, CallbackInfo ci) {
		Mob self = (Mob) (Object) this;
		if (level != null && !level.isClientSide() && DroneAttacks.canEverShoot(self)) {
			goalSelector.addGoal(0, new ShootDroneGoal(self));
		}
		if (level != null && !level.isClientSide() && self instanceof Pillager) {
			goalSelector.addGoal(0, new PilotGoal(self));
		}
	}

	@Override
	public @Nullable DroneEntity blockflight$engagedDrone() {
		return blockflight$engagedDrone;
	}

	@Override
	public void blockflight$setEngagedDrone(@Nullable DroneEntity drone) {
		blockflight$engagedDrone = drone;
	}
}
