package net.blockflight.mixin.compat;

import net.blockflight.server.PilotSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TaCZ sends a gunshot only to players within the gun's sound distance of the shooter. This lets a pilot whose drone
 * is that close hear it too. The target is the distance filter lambda in {@code SoundManager.sendSoundToNearby} (the
 * same name in the 1.20.1 Forge and 1.21.1 NeoForge jars); if TaCZ renames it, this just stops applying.
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.sound.SoundManager", remap = false)
public abstract class TaczSoundMixin {
	@Inject(method = "lambda$sendSoundToNearby$0", at = @At("HEAD"), cancellable = true, require = 0)
	private static void blockflight$droneHearsIt(BlockPos pos, int distance, ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
		if (PilotSessions.droneDistanceSqr(player, pos.getX(), pos.getY(), pos.getZ()) < (double) distance * distance) {
			cir.setReturnValue(true);
		}
	}
}
