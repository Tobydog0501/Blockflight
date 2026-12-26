package net.blockflight.client.mixin;

import net.blockflight.client.record.Recorder;
//? if >=26.1 {
import net.blockflight.client.session.FpvSession;
//?}
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Right before the game draws the screen: a recording's pictures of the views that the screen doesn't show. */
	//? if >=26.1 {
	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void blockflight$extraPictures(boolean advanceGameTime, CallbackInfo ci) {
	//?} elif >=1.21 {
	/*@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
	private void blockflight$extraPictures(boolean advanceGameTime, CallbackInfo ci) {
	*///?} else {
	/*@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V"))
	private void blockflight$extraPictures(boolean advanceGameTime, CallbackInfo ci) {
	*///?}
		Minecraft self = (Minecraft) (Object) this;
		if (advanceGameTime && self.level != null && self.player != null) {
			//? if >=26.1 {
			// (The last picture can still be waiting to be shown. Then the game doesn't draw another one.)
			if (self.isGameLoadFinished() && !self.windowSurface().isAcquired()) Recorder.get().beforeScreen(self.gameRenderer.mainRenderTarget());
			//?} elif >=1.21 {
			/*if (self.isGameLoadFinished()) Recorder.get().beforeScreen(self.getMainRenderTarget());
			*///?} else {
			/*Recorder.get().beforeScreen(self.getMainRenderTarget());
			*///?}
		}
	}

	// While flying, the crosshair must not target blocks/entities around the drone (no remote mining!).
	// Before 26.1 pick() lives in GameRenderer, so GameRendererMixin does this there.
	//? if >=26.1 {
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void blockflight$noRemotePick(float partialTicks, CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			Minecraft self = (Minecraft) (Object) this;
			self.hitResult = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);
			self.crosshairPickEntity = null;
			ci.cancel();
		}
	}
	//?}
}
