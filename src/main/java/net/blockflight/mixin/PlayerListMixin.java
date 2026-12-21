package net.blockflight.mixin;

import net.blockflight.server.PilotSessions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sounds, level events (a ghast's shot, a door, block-break particles) and block events go only to players near them;
 * this also sends them to pilots whose drone is near them, so "Hear from: Drone" hears the world around the drone.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
	@Inject(method = "broadcast", at = @At("TAIL"))
	private void blockflight$alsoToPilots(@Nullable Player except, double x, double y, double z, double range, ResourceKey<Level> dimension,
		Packet<?> packet, CallbackInfo ci) {
		PilotSessions.forwardToPilots((PlayerList) (Object) this, except, x, y, z, range, dimension, packet);
	}
}
