package net.blockflight.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvSession;
//? if >=26.1 {
import net.minecraft.client.renderer.extract.LevelExtractor;
//?} else {
/*import net.minecraft.client.renderer.LevelRenderer;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the pilot see their own body from the drone (vanilla hides the local player when spectating). */
//? if >=26.1 {
@Mixin(LevelExtractor.class)
//?} else {
/*@Mixin(LevelRenderer.class)
*///?}
public abstract class LevelExtractorMixin {
	@ModifyExpressionValue(
		//? if >=1.21.11 {
		method = "extractVisibleEntities",
		//?} else {
		/*method = "renderLevel",
		*///?}
		at = @At(value = "CONSTANT", args = "classValue=net/minecraft/client/player/LocalPlayer"),
		require = 0
	)
	private boolean blockflight$showPilot(boolean isLocalPlayer) {
		FpvSession s = FpvSession.get();
		// In a replay the local player is Replay Mod's camera, not a pilot's body.
		if (isLocalPlayer && s.active() && ClientConfig.get().cameraView != ClientConfig.CameraView.LINE_OF_SIGHT
			&& !ReplayModCompat.inReplay()) {
			return false;
		}
		return isLocalPlayer;
	}
}
