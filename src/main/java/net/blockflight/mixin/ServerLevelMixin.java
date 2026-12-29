package net.blockflight.mixin;

import net.blockflight.server.Fibers;
import net.blockflight.server.PilotSessions;
//? if >=1.21 {
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
//?}
//? if >=1.21.11 {
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.util.random.WeightedList;
//?} else {
/*import net.minecraft.world.level.Explosion;
*///?}
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21 {
import net.minecraft.sounds.SoundEvent;
//?}
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
//? if >=1.21.11 {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?}
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Explosions (sound, particles) and particles go only to players near them; a pilot also gets the ones near their
 * drone, since that's where they're looking and listening. The pilot isn't in the explosion's hit list, so no knockback.
 * Before anything explodes, drones' flashlights near it are taken out of the world, and it tears the fibers close by.
 * Plain Mixin, no MixinExtras: on Forge 1.20.1 MixinExtras comes from a jar-in-jar, which may not be ready this early.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	//? if >=1.21.11 {
	@Inject(method = "explode", at = @At("HEAD"))
	private void blockflight$beforeExplosion(Entity source, DamageSource damage, ExplosionDamageCalculator calculator, double x, double y, double z,
		float radius, boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
		WeightedList<ExplosionParticleInfo> blockParticles, Holder<SoundEvent> sound, CallbackInfo ci) {
		PilotSessions.beforeExplosion((ServerLevel) (Object) this, x, y, z, radius);
		if (interaction != Level.ExplosionInteraction.TRIGGER) Fibers.blast((ServerLevel) (Object) this, new Vec3(x, y, z), radius); // (wind doesn't tear them)
	}
	//?} elif >=1.21 {
	/*@Inject(method = "explode", at = @At("HEAD"))
	private void blockflight$beforeExplosion(Entity source, DamageSource damage, ExplosionDamageCalculator calculator, double x, double y, double z,
		float radius, boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large, Holder<SoundEvent> sound,
		CallbackInfoReturnable<Explosion> cir) {
		PilotSessions.beforeExplosion((ServerLevel) (Object) this, x, y, z, radius);
		if (interaction != Level.ExplosionInteraction.TRIGGER) Fibers.blast((ServerLevel) (Object) this, new Vec3(x, y, z), radius); // (wind doesn't tear them)
	}
	*///?} else {
	/*@Inject(method = "explode", at = @At("HEAD"))
	private void blockflight$beforeExplosion(Entity source, DamageSource damage, ExplosionDamageCalculator calculator, double x, double y, double z,
		float radius, boolean fire, Level.ExplosionInteraction interaction, CallbackInfoReturnable<Explosion> cir) {
		PilotSessions.beforeExplosion((ServerLevel) (Object) this, x, y, z, radius);
		Fibers.blast((ServerLevel) (Object) this, new Vec3(x, y, z), radius);
	}
	*///?}

	//? if >=1.21.11 {
	@Redirect(method = "explode", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
	private double blockflight$explosionNearDrone(ServerPlayer player, Vec3 center) {
		return Math.min(player.distanceToSqr(center), PilotSessions.droneDistanceSqr(player, center.x, center.y, center.z));
	}
	//?} else {
	/*@Redirect(method = "explode", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(DDD)D"))
	private double blockflight$explosionNearDrone(ServerPlayer player, double x, double y, double z) {
		return Math.min(player.distanceToSqr(x, y, z), PilotSessions.droneDistanceSqr(player, x, y, z));
	}
	*///?}

	/** Vanilla sends a particle packet to a player within 32 blocks (512 if forced); a pilot also within that of their drone. */
	@Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
		at = @At("HEAD"), cancellable = true)
	private void blockflight$particlesNearDrone(ServerPlayer player, boolean force, double x, double y, double z, Packet<?> packet,
		CallbackInfoReturnable<Boolean> cir) {
		if (player.level() != (Object) this) {
			return;
		}
		double range = force ? 512 : 32;
		if (!player.blockPosition().closerToCenterThan(new Vec3(x, y, z), range)
			&& PilotSessions.droneDistanceSqr(player, x, y, z) < range * range) {
			player.connection.send(packet);
			cir.setReturnValue(true);
		}
	}
}
