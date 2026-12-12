package net.blockflight.mixin;

//? if >=1.21 {
import net.blockflight.ai.DroneShooterMob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.breeze.Shoot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// A breeze shooting at a drone doesn't also shoot at its target (a brain behavior, not a goal). No breezes before
// 1.21: the Forge 1.20.1 build leaves this mixin out of blockflight.mixins.json.
@Mixin(Shoot.class)
public abstract class BreezeShootMixin {
	@Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/monster/breeze/Breeze;)Z",
		at = @At("HEAD"), cancellable = true)
	private void blockflight$holdFire(ServerLevel level, Breeze breeze, CallbackInfoReturnable<Boolean> cir) {
		if (DroneShooterMob.engaged(breeze)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "canStillUse(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/monster/breeze/Breeze;J)Z",
		at = @At("HEAD"), cancellable = true)
	private void blockflight$stopFiring(ServerLevel level, Breeze breeze, long time, CallbackInfoReturnable<Boolean> cir) {
		if (DroneShooterMob.engaged(breeze)) {
			cir.setReturnValue(false);
		}
	}
}
//?}
