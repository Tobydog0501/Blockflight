package net.blockflight.mixin;

import net.blockflight.ai.DroneShooterMob;
import net.minecraft.world.entity.monster.Ghast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A ghast shooting at a drone doesn't also shoot at its target (its fireball goal takes no flags to block it with). */
@Mixin(targets = "net.minecraft.world.entity.monster.Ghast$GhastShootFireballGoal")
public abstract class GhastShootFireballGoalMixin {
	@Shadow
	@Final
	private Ghast ghast;

	@Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
	private void blockflight$holdFireForDrone(CallbackInfoReturnable<Boolean> cir) {
		if (DroneShooterMob.engaged(ghast)) {
			cir.setReturnValue(false);
		}
	}
}
