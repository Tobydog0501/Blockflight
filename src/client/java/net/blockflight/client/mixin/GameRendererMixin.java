package net.blockflight.client.mixin;

//? if >=1.21.11 {
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
//?}
import com.mojang.blaze3d.pipeline.RenderTarget;
//? if >=1.21.11 {
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.1 {
import java.lang.reflect.Field;
//?}
import net.blockflight.client.BlockflightClient;
//? if <26.1 {
/*import net.blockflight.client.config.ClientConfig;
*///?}
//? if >=26.1 {
import net.blockflight.client.record.ExtraSections;
//?}
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.record.SectionLists;
import net.blockflight.client.record.WorldDrawer;
//? if <26.1 {
/*import net.blockflight.client.session.FpvCamera;
*///?}
import net.blockflight.client.session.FpvSession;
//? if <26.1 {
/*import net.blockflight.client.session.VideoReceiver;
*///?}
import net.minecraft.client.Camera;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
//?}
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.Gui;
//?} elif >=1.21.11 {
/*import net.minecraft.client.TextureFilteringMethod;
*///?}
//? if <1.21.11 {
/*import net.minecraft.client.renderer.FogRenderer;
*///?}
import net.minecraft.client.renderer.GameRenderer;
//? if >=1.21.11 {
import net.minecraft.client.renderer.GlobalSettingsUniform;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
*///?}
//? if >=1.21.11 {
import net.minecraft.client.renderer.fog.FogRenderer;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.profiling.Profiler;
//?} else {
/*import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
*///?}
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26.1 {
/*import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin implements WorldDrawer {
	@Shadow
	@Final
	private Minecraft minecraft;
	//? if >=1.21.11 {
	@Shadow
	@Final
	private CrossFrameResourcePool resourcePool;
	@Shadow
	@Final
	private FogRenderer fogRenderer;
	@Shadow
	@Final
	private GlobalSettingsUniform globalSettingsUniform;
	//?}
	//? if >=26.1 {
	@Shadow
	@Final
	private GameRenderState gameRenderState;
	@Shadow
	@Final
	private RenderTarget mainRenderTarget;
	@Shadow
	@Final
	private RenderBuffers renderBuffers;
	@Shadow
	@Final
	private Lightmap lightmap;
	//?} elif >=1.21.11 {
	/*@Shadow
	@Final
	private SubmitNodeStorage submitNodeStorage;
	@Shadow
	@Final
	private FeatureRenderDispatcher featureRenderDispatcher;
	*///?}

	// Per-frame hook: poll the radio and step the physics right before the camera is placed.
	//? if >=26.1 {
	@Inject(method = "update", at = @At("HEAD"))
	private void blockflight$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
	//?} elif >=1.21.11 {
	/*@Inject(method = "updateCamera", at = @At("HEAD"))
	private void blockflight$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
	*///?} elif >=1.21 {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	private void blockflight$beforeCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
	*///?} else {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	private void blockflight$beforeCamera(float partialTick, long nanoTime, com.mojang.blaze3d.vertex.PoseStack poseStack, CallbackInfo ci) {
	*///?}
		// (For an extra picture the recorder has done it already.)
		if (!ExtraViews.drawing()) BlockflightClient.onFrame();
	}

	// ------------------------------------------------------------------ extra pictures of a recording

	// One frame of the game, as far as the world is concerned, in the order in which Minecraft does it itself.
	//? if >=26.1 {
	@Override
	public void blockflight$drawWorld(Runnable finished) {
		GameRenderer self = (GameRenderer) (Object) this;
		SectionLists sections = (SectionLists) minecraft.levelRenderer;
		DeltaTracker delta = minecraft.getDeltaTracker();
		try {
			try (var ignored = minecraft.levelExtractor.collectPerFrameMainThreadGizmos()) {
				self.update(delta);
				sections.blockflight$beginExtra(self.mainCamera());
				self.extract(delta, true);
			}
			WindowRenderState window = gameRenderState.windowRenderState;
			if (window.width != mainRenderTarget.width || window.height != mainRenderTarget.height) self.resize(window.width, window.height);
			OptionsRenderState options = gameRenderState.optionsRenderState;
			LevelRenderState level = gameRenderState.levelRenderState;
			// Otherwise Minecraft would work out anew, for this camera, what the screen's one can see. (Sodium does it for every picture.)
			if (!ExtraSections.OTHER_RENDERER) level.cameraRenderState.isFrustumCaptured = true;
			try (var ignored = minecraft.levelRenderer.collectPerFrameRenderThreadGizmos()) {
				globalSettingsUniform.update(window.width, window.height, options.glintStrength, level.gameTime, level.worldPartialTicks,
					options.menuBackgroundBlurriness, level.cameraRenderState.pos, options.textureFiltering == TextureFilteringMethod.RGSS);
				lightmap.render(gameRenderState.lightmapRenderState);
				self.renderLevel();
				minecraft.levelRenderer.blitEntityOutline();
			}
		} finally {
			sections.blockflight$endExtra();
		}
		finished.run();
		blockflight$endPicture();
	}

	private void blockflight$endPicture() {
		fogRenderer.endFrame();
		renderBuffers.endFrame();
		resourcePool.endFrame();
		// Off to the graphics card with it: the game only waits for work it has sent off, and the next picture writes to the same buffers.
		RenderSystem.getDevice().createCommandEncoder().submit();
		RenderSystem.getDynamicUniforms().reset();
		minecraft.levelRenderer.endFrame();
	}
	//?} elif >=1.21.11 {
	/*@Override
	public void blockflight$drawWorld(Runnable finished) {
		GameRenderer self = (GameRenderer) (Object) this;
		SectionLists sections = (SectionLists) minecraft.levelRenderer;
		DeltaTracker delta = minecraft.getDeltaTracker();
		sections.blockflight$beginExtra();
		try {
			self.updateCamera(delta);
			globalSettingsUniform.update(minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), minecraft.options.glintStrength().get(),
				minecraft.level.getGameTime(), delta, minecraft.options.getMenuBackgroundBlurriness(), self.getMainCamera(),
				minecraft.options.textureFiltering().get() == TextureFilteringMethod.RGSS);
			self.renderLevel(delta);
			minecraft.levelRenderer.doEntityOutline();
		} finally {
			sections.blockflight$endExtra();
		}
		finished.run();
		blockflight$endPicture();
	}

	private void blockflight$endPicture() {
		fogRenderer.endFrame();
		submitNodeStorage.endFrame();
		featureRenderDispatcher.endFrame();
		resourcePool.endFrame();
		minecraft.levelRenderer.endFrame();
		// Off to the graphics card with it. Otherwise that only happens once per screen frame, and with a few pictures in between, the game would wait
		// for one it hasn't sent off yet, forever.
		org.lwjgl.opengl.GL11C.glFlush();
	}
	*///?} elif >=1.21 {
	/*@Override
	public void blockflight$drawWorld(Runnable finished) {
		SectionLists sections = (SectionLists) minecraft.levelRenderer;
		blockflight$freshFrame();
		sections.blockflight$beginExtra();
		try {
			((GameRenderer) (Object) this).renderLevel(minecraft.getTimer());
			minecraft.levelRenderer.doEntityOutline();
		} finally {
			sections.blockflight$endExtra();
		}
		finished.run();
		blockflight$freshFrame();
	}
	*///?} else {
	/*@Override
	public void blockflight$drawWorld(Runnable finished) {
		SectionLists sections = (SectionLists) minecraft.levelRenderer;
		blockflight$freshFrame();
		sections.blockflight$beginExtra();
		try {
			((GameRenderer) (Object) this).renderLevel(minecraft.getPartialTick(), net.minecraft.Util.getNanos(), new com.mojang.blaze3d.vertex.PoseStack());
			minecraft.levelRenderer.doEntityOutline();
		} finally {
			sections.blockflight$endExtra();
		}
		finished.run();
		blockflight$freshFrame();
	}
	*///?}

	@Override
	public void blockflight$brokeOff() {
		//? if >=1.20.5 {
		RenderSystem.getModelViewStack().clear();
		//?} else {
		/*while (!RenderSystem.getModelViewStack().clear()) RenderSystem.getModelViewStack().popPose();
		*///?}
		//? if >=26.1 {
		RenderSystem.isRenderingLevel = false;
		blockflight$closeFeatures();
		blockflight$endPicture();
		//?} elif >=1.21.11 {
		/*RenderSystem.outputColorTextureOverride = null;
		RenderSystem.outputDepthTextureOverride = null;
		submitNodeStorage.clear();
		minecraft.renderBuffers().bufferSource().endBatch();
		blockflight$endPicture();
		*///?} else {
		/*RenderSystem.applyModelViewMatrix();
		minecraft.renderBuffers().bufferSource().endBatch();
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShaderColor(1, 1, 1, 1);
		blockflight$freshFrame();
		*///?}
	}

	//? if >=26.1 {
	/** What a picture shows besides the ground is prepared first, and that has to be closed before the next one can be begun. */
	private void blockflight$closeFeatures() {
		try {
			Field open = FeatureRenderDispatcher.class.getDeclaredField("preparedFrame");
			open.setAccessible(true);
			((FeatureRenderDispatcher.PreparedFrame) open.get(((GameRenderer) (Object) this).featureRenderDispatcher())).close();
		} catch (NullPointerException e) {
			// It didn't get that far: none is open.
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** An extra picture has no HUD. */
	@WrapWithCondition(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
	private boolean blockflight$noHud(Gui gui, DeltaTracker deltaTracker, boolean level, boolean resourcesLoaded) {
		return !ExtraViews.drawing();
	}

	/** Nor a hand, or fire and water in front of the pilot's eyes. */
	@Inject(method = "render3dHud", at = @At("HEAD"), cancellable = true)
	private void blockflight$onlyTheWorld(CameraRenderState camera, PlayerRenderState player, OptionsRenderState options, boolean consistentDepth, CallbackInfo ci) {
		if (ExtraViews.drawing()) {
			Profiler.get().pop();
			RenderSystem.setShaderFog(fogRenderer.getBuffer(FogRenderer.FogMode.NONE));
			ci.cancel();
		}
	}
	//?} elif >=1.21.11 {
	/*// An extra picture has no fire and water in front of the pilot's eyes.
	@WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderScreenEffect(ZFLnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
	private boolean blockflight$onlyTheWorld(ScreenEffectRenderer effects, boolean sleeping, float partialTicks, SubmitNodeCollector collector) {
		return !ExtraViews.drawing();
	}
	*///?} else {
	/*// The state in which Minecraft starts to draw a frame.
	private void blockflight$freshFrame() {
		RenderTarget main = minecraft.getMainRenderTarget();
		main.bindWrite(true);
		RenderSystem.clear(16640, Minecraft.ON_OSX);
		FogRenderer.setupNoFog();
		RenderSystem.enableCull();
		RenderSystem.viewport(0, 0, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
	}
	*///?}

	// ------------------------------------------------------------------ the goggles

	//? if >=26.1 {
	//?} elif >=1.21.11 {
	/*// FPV camera field of view from the drone profile (26.x sets it in CameraMixin).
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void blockflight$fpvFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		Float fov = blockflight$droneFov(camera.entity(), cir.getReturnValueF(), useFovSetting);
		if (fov != null) cir.setReturnValue(fov);
	}
	*///?} else {
	/*@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void blockflight$fpvFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
		Float fov = blockflight$droneFov(camera.getEntity(), cir.getReturnValue().floatValue(), useFovSetting);
		if (fov != null) cir.setReturnValue((double) fov);
	}
	*///?}

	//? if <26.1 {
	/*private static @org.jspecify.annotations.Nullable Float blockflight$droneFov(net.minecraft.world.entity.Entity cameraEntity, float usual, boolean useFovSetting) {
		if (!useFovSetting) return null;
		if (ExtraViews.drawing()) return ExtraViews.fov(usual);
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
	// On 26.x pick() moved to Minecraft, see MinecraftMixin. (What the pilot aims at doesn't depend on an extra picture's camera.)
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void blockflight$noRemotePick(float partialTicks, CallbackInfo ci) {
		if (ExtraViews.drawing()) {
			ci.cancel();
		} else if (FpvSession.lookingThroughGoggles()) {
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
		if (FpvSession.lookingThroughGoggles() || ExtraViews.drawing()) {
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
