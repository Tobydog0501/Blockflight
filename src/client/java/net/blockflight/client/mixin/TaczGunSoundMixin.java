package net.blockflight.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.blockflight.client.session.FpvSession;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * TaCZ fades a gunshot by how far the shooter is from the player's body (its only Math.sqrt in the sound's
 * constructor). With "Hear from: Drone" the ears are at the drone, so it uses the distance from there instead. Only
 * applies when TaCZ is installed, and a change in TaCZ just turns it off.
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.sound.GunSoundInstance", remap = false)
public abstract class TaczGunSoundMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Math;sqrt(D)D"), require = 0)
	private double blockflight$distanceFromDrone(double original, @Local(argsOnly = true) Entity shooter) {
		Vec3 ears = FpvSession.droneEars();
		return ears != null ? ears.distanceTo(shooter.position()) : original;
	}
}
