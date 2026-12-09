package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replay Mod's RECORDING indicator (top left, while it records a live game) isn't drawn while looking through the
 * goggles. Only the draw is skipped: unregistering the indicator would break Replay Mod's own cleanup when the
 * recording ends. Only applies when Replay Mod is installed, and a renamed method just turns it off.
 */
@Pseudo
@Mixin(targets = "com.replaymod.recording.gui.GuiRecordingOverlay", remap = false)
public abstract class RecordingIndicatorMixin {
	@Inject(method = "renderRecordingIndicator", at = @At("HEAD"), cancellable = true, require = 0)
	private void blockflight$hideInGoggles(CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			ci.cancel();
		}
	}
}
