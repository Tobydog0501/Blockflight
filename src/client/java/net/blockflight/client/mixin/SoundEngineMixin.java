package net.blockflight.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.blockflight.client.session.FpvSession;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
//? if >=1.21.11 {
import org.joml.Vector3fc;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * "Hear from: Pilot": while looking through the goggles the sound listener stays at the pilot's head, facing the way
 * the pilot faces, instead of following the camera (the drone). Vanilla reads the listener's position and orientation
 * off the render camera once per frame in {@code updateSource}; these swap the three values it reads.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	//? if >=1.21.11 {
	@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;position()Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 blockflight$listenerPosition(Vec3 camera) {
		return FpvSession.hearFromPilot() ? FpvSession.get().pilotEye(1F) : camera;
	}

	@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;forwardVector()Lorg/joml/Vector3fc;"))
	private Vector3fc blockflight$listenerForward(Vector3fc camera) {
		return FpvSession.hearFromPilot() ? blockflight$toFloat(FpvSession.get().pilotLook()) : camera;
	}

	@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;upVector()Lorg/joml/Vector3fc;"))
	private Vector3fc blockflight$listenerUp(Vector3fc camera) {
		return FpvSession.hearFromPilot() ? blockflight$toFloat(FpvSession.get().pilotUp()) : camera;
	}
	//?} else {
	/*@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 blockflight$listenerPosition(Vec3 camera) {
		return FpvSession.hearFromPilot() ? FpvSession.get().pilotEye(1F) : camera;
	}

	@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;getLookVector()Lorg/joml/Vector3f;"))
	private Vector3f blockflight$listenerForward(Vector3f camera) {
		return FpvSession.hearFromPilot() ? blockflight$toFloat(FpvSession.get().pilotLook()) : camera;
	}

	@ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;getUpVector()Lorg/joml/Vector3f;"))
	private Vector3f blockflight$listenerUp(Vector3f camera) {
		return FpvSession.hearFromPilot() ? blockflight$toFloat(FpvSession.get().pilotUp()) : camera;
	}
	*///?}

	@Unique
	private static Vector3f blockflight$toFloat(Vec3 v) {
		return new Vector3f((float) v.x, (float) v.y, (float) v.z);
	}
}
