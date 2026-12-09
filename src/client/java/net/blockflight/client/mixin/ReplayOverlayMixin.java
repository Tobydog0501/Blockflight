package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replay Mod's replay HUD (timeline, play/pause, speed slider, path keyframes) isn't drawn while looking through the
 * goggles. Skipping its draw is what Replay Mod's own F1 hide does, so its layout, input and the replay speed are
 * untouched. Only applies when Replay Mod is installed, and a renamed method just turns it off.
 */
@Pseudo
@Mixin(targets = "com.replaymod.replay.gui.overlay.GuiReplayOverlay", remap = false)
public abstract class ReplayOverlayMixin {
	@Inject(method = "draw", at = @At("HEAD"), cancellable = true, require = 0)
	private void blockflight$hideInGoggles(CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			ci.cancel();
		}
	}
}
