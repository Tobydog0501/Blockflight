package net.fpvmod.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fpvmod.client.record.Recorder;
import net.fpvmod.client.session.FpvSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26.1 {
/*import net.fpvmod.client.config.ClientConfig;
import net.fpvmod.client.session.FpvCamera;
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
	//?} else {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	*///?}
	private void fpvmod$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
		FpvSession.get().onFrame();
	}

	//? if <26.1 {
	/*// FPV camera field of view from the drone profile (26.x sets it in CameraMixin).
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void fpvmod$fpvFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		FpvSession session = FpvSession.get();
		if (useFovSetting && session.active() && camera.entity() == session.drone()
			&& ClientConfig.get().cameraView == ClientConfig.CameraView.FPV) {
			cir.setReturnValue(FpvCamera.fpvVerticalFov());
		}
	}

	// While flying, the crosshair must not target blocks/entities around the drone (no remote mining!).
	// On 26.x pick() moved to Minecraft, see MinecraftMixin.
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void fpvmod$noRemotePick(float partialTicks, CallbackInfo ci) {
		if (FpvSession.get().active()) {
			Minecraft mc = Minecraft.getInstance();
			mc.hitResult = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);
			mc.crosshairPickEntity = null;
			ci.cancel();
		}
	}
	*///?}

	/** No first-person hand while looking through the drone. */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void fpvmod$noHand(CallbackInfo ci) {
		if (FpvSession.get().active()) {
			ci.cancel();
		}
	}

	/** DVR, clean picture: the world is finished but the GUI (OSD, HUD, screens) isn't drawn yet. */
	//? if >=26.1 {
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
	//?} else {
	/*@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	*///?}
	private void fpvmod$recordBeforeGui(CallbackInfo ci) {
		Recorder.get().onFrame(fpvmod$mainTarget(), false);
	}

	/** DVR, with OSD: the complete frame as shown on screen. */
	@Inject(method = "render", at = @At("TAIL"))
	private void fpvmod$recordAfterGui(CallbackInfo ci) {
		Recorder.get().onFrame(fpvmod$mainTarget(), true);
	}

	private RenderTarget fpvmod$mainTarget() {
		//? if >=26.1 {
		return ((GameRenderer) (Object) this).mainRenderTarget();
		//?} else {
		/*return Minecraft.getInstance().getMainRenderTarget();
		*///?}
	}
}
