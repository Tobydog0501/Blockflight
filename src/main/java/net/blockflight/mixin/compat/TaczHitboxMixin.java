package net.blockflight.mixin.compat;

import net.blockflight.entity.DroneEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TaCZ puts the box of what's shot at back to where the shooter saw it, going by how far it moves in its own tick. A drone that a player flies doesn't move in that tick but
 * between two, when its pilot's game says where it is, so TaCZ takes it for one that stands still and a shot right at it goes past behind it. The drone knows better where it was.
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.HitboxHelper", remap = false)
public abstract class TaczHitboxMixin {
	@Inject(method = "getFixedBoundingBox", at = @At("HEAD"), cancellable = true, require = 0)
	private static void blockflight$whereItWasSeen(Entity target, Entity shooter, CallbackInfoReturnable<AABB> cir) {
		if (target instanceof DroneEntity drone && shooter instanceof ServerPlayer player) {
			cir.setReturnValue(drone.seenBy(player));
		}
	}
}
