package net.blockflight.mixin;

import net.blockflight.server.PilotSessions;
import net.blockflight.server.TrackedByPilots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Entities are sent to the players near them. A pilot is near what's around their drone, too: see {@link PilotSessions#viewpoint}.
 * Plain Mixin, no MixinExtras (see {@link ServerLevelMixin}). Not required: if another mod has rewritten this part of the game, pilots see as far as other players.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin implements TrackedByPilots {
	@Shadow
	@Final
	private Entity entity;

	@Shadow
	public abstract void updatePlayer(ServerPlayer player);

	@Redirect(method = "updatePlayer", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"), require = 0)
	private Vec3 blockflight$fromTheDrone(ServerPlayer player) {
		return PilotSessions.viewpoint(player, entity);
	}

	@Override
	public void blockflight$look(ServerPlayer player) {
		updatePlayer(player);
	}
}
