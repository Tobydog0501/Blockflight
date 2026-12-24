package net.blockflight.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.blockflight.client.BlockflightClient;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.session.FpvSession;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26.1 {
/*import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.VideoReceiver;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	// Per-frame hook: poll the radio and step the physics right before the camera is placed.
	//? if >=26.1 {
	@Inject(method = "update", at = @At("HEAD"))
	private void blockflight$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
	//?} elif >=1.21 {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	private void blockflight$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
	*///?} else {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	private void blockflight$beforeCamera(float partialTick, long nanoTime, com.mojang.blaze3d.vertex.PoseStack poseStack, CallbackInfo ci) {
	*///?}
		BlockflightClient.onFrame();
	}

	//? if >=26.1 {
	//?} elif >=1.21.11 {
	/*// FPV camera field of view from the drone profile (26.x sets it in CameraMixin).
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void blockflight$fpvFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		Float fov = blockflight$droneFov(camera.entity(), useFovSetting);
		if (fov != null) cir.setReturnValue(fov);
	}
	*///?} else {
	/*@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void blockflight$fpvFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
		Float fov = blockflight$droneFov(camera.getEntity(), useFovSetting);
		if (fov != null) cir.setReturnValue((double) fov);
	}
	*///?}

	//? if <26.1 {
	/*private static @org.jspecify.annotations.Nullable Float blockflight$droneFov(net.minecraft.world.entity.Entity cameraEntity, boolean useFovSetting) {
		if (!useFovSetting) return null;
		FpvSession session = FpvSession.get();
		if (session.active() && cameraEntity == session.drone() && ClientConfig.get().cameraView == ClientConfig.CameraView.FPV) {
			return FpvCamera.fpvVerticalFov();
		}
		VideoReceiver watch = VideoReceiver.get();
		if (watch.watching() && cameraEntity == watch.drone()) {
			return FpvCamera.verticalFov(watch.drone().cameraFov());
		}
		return null;
	}

	// While flying, the crosshair must not target blocks/entities around the drone (no remote mining!).
	// On 26.x pick() moved to Minecraft, see MinecraftMixin.
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void blockflight$noRemotePick(float partialTicks, CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			Minecraft mc = Minecraft.getInstance();
			mc.hitResult = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);
			mc.crosshairPickEntity = null;
			ci.cancel();
		}
	}
	*///?}

	/** No first-person hand while looking through the drone. */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void blockflight$noHand(CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			ci.cancel();
		}
	}

	/** DVR, clean picture: the world is finished but the GUI (OSD, HUD, screens) isn't drawn yet. */
	//? if >=26.1 {
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
	//?} elif >=1.21.11 {
	/*@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	*///?} elif >=1.21 {
	/*@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
	*///?} else {
	/*@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;F)V"))
	*///?}
	private void blockflight$recordBeforeGui(CallbackInfo ci) {
		Recorder.get().onFrame(blockflight$mainTarget(), false);
	}

	/** DVR, with OSD: the complete frame as shown on screen. */
	@Inject(method = "render", at = @At("TAIL"))
	private void blockflight$recordAfterGui(CallbackInfo ci) {
		Recorder.get().onFrame(blockflight$mainTarget(), true);
	}

	private RenderTarget blockflight$mainTarget() {
		//? if >=26.1 {
		return ((GameRenderer) (Object) this).mainRenderTarget();
		//?} else {
		/*return Minecraft.getInstance().getMainRenderTarget();
		*///?}
	}
}
