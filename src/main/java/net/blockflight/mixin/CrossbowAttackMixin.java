package net.blockflight.mixin;

import net.blockflight.ai.DroneShooterMob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.CrossbowAttack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A piglin shooting at a drone doesn't also use its crossbow on its target (a brain behavior, not a goal). */
@Mixin(CrossbowAttack.class)
public abstract class CrossbowAttackMixin {
	// canStillUse checks this too.
	@Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)Z",
		at = @At("HEAD"), cancellable = true)
	private void blockflight$holdFireForDrone(ServerLevel level, Mob mob, CallbackInfoReturnable<Boolean> cir) {
		if (DroneShooterMob.engaged(mob)) {
			cir.setReturnValue(false);
		}
	}
}
