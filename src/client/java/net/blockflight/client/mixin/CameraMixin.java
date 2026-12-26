package net.blockflight.client.mixin;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.VideoReceiver;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
//? if >=26.1 {
//?} elif >=1.21.11 {
/*import net.minecraft.world.level.Level;
*///?} else {
/*import net.minecraft.world.level.BlockGetter;
*///?}
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
//? if >=26.1 {
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
//?}
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

/** Puts the camera on the drone with its full 3D orientation (including roll), plus chase / line-of-sight views. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	//? if >=26.1 {
	@Shadow @Final private static Vector3fc FORWARDS;
	@Shadow @Final private static Vector3fc UP;
	@Shadow @Final private static Vector3fc LEFT;
	//?} elif >=1.20.5 {
	/*@Shadow @Final private static Vector3f FORWARDS;
	@Shadow @Final private static Vector3f UP;
	@Shadow @Final private static Vector3f LEFT;
	*///?} else {
	/*// This old camera looks along +Z. The later ones, and ours, look along -Z.
	@Unique private static final Vector3f FORWARDS = new Vector3f(0, 0, 1);
	@Unique private static final Vector3f UP = new Vector3f(0, 1, 0);
	@Unique private static final Vector3f LEFT = new Vector3f(1, 0, 0);
	*///?}
	@Shadow @Final private Quaternionf rotation;
	@Shadow @Final private Vector3f forwards;
	@Shadow @Final private Vector3f up;
	@Shadow @Final private Vector3f left;
	@Shadow private float xRot;
	@Shadow private float yRot;
	@Shadow private boolean detached;
	//? if >=26.1 {
	@Shadow private int matrixPropertiesDirty;
	@Shadow private @Nullable Entity entity;
	//?} else {
	/*@Shadow private Entity entity;
	*///?}

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Unique
	private final FpvCamera blockflight$camera = new FpvCamera();

	//? if >=26.1 {
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void blockflight$alignWithDrone(float partialTicks, CallbackInfo ci) {
	//?} elif >=1.21.11 {
	/*@Inject(method = "setup", at = @At("TAIL"))
	private void blockflight$alignWithDrone(Level level, Entity cameraEntity, boolean thirdPerson, boolean mirrored, float partialTicks, CallbackInfo ci) {
	*///?} else {
	/*@Inject(method = "setup", at = @At("TAIL"))
	private void blockflight$alignWithDrone(BlockGetter level, Entity cameraEntity, boolean thirdPerson, boolean mirrored, float partialTicks, CallbackInfo ci) {
	*///?}
		//? if <1.20.5 {
		/*FpvCamera.viewRoll = 0;
		*///?}
		FpvSession session = FpvSession.get();
		VideoReceiver watch = VideoReceiver.get();
		FpvCamera cam = blockflight$camera;
		if (ExtraViews.drawing()) {
			cam = ExtraViews.place(partialTicks);
			if (cam == null) {
				return;
			}
		} else if (session.active() && entity == session.drone()) {
			if (!cam.compute(session, ClientConfig.get().cameraView, partialTicks)) {
				return;
			}
			FpvCamera.screen = cam;
		} else if (watch.watching() && entity == watch.drone()) {
			cam.computeWatched(watch.drone(), partialTicks);
		} else {
			return;
		}
		if (cam.fullRotation) {
			rotation.set(cam.rotation);
			//? if <1.20.5 {
			/*rotation.rotateY((float) Math.PI);
			*///?}
			FORWARDS.rotate(rotation, forwards);
			UP.rotate(rotation, up);
			LEFT.rotate(rotation, left);
			yRot = (float) Math.toDegrees(Math.atan2(-forwards.x(), forwards.z()));
			xRot = (float) -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, forwards.y()))));
			//? if <1.20.5 {
			/*FpvCamera.viewRoll = FpvCamera.rollOf(cam.rotation, yRot, xRot);
			*///?}
			//? if >=26.1 {
			matrixPropertiesDirty |= 3;
			//?}
		} else {
			setRotation(cam.yRot, cam.xRot);
		}
		setPosition(cam.position);
		detached = cam.detached;
	}

	//? if >=26.1 {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void blockflight$fpvFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
		if (ExtraViews.drawing()) {
			cir.setReturnValue(ExtraViews.fov(cir.getReturnValueF()));
			return;
		}
		FpvSession session = FpvSession.get();
		if (session.active() && entity == session.drone() && ClientConfig.get().cameraView == ClientConfig.CameraView.FPV) {
			cir.setReturnValue(FpvCamera.fpvVerticalFov());
		}
		VideoReceiver watch = VideoReceiver.get();
		if (watch.watching() && entity == watch.drone()) {
			cir.setReturnValue(FpvCamera.verticalFov(watch.drone().cameraFov()));
		}
	}
	//?}
}
