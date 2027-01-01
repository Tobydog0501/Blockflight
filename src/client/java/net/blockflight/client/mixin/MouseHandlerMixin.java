package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;
	@Shadow
	private double accumulatedDY;

	/** The pilot's head stays still while wearing goggles. Without a radio, it's the drone that the mouse turns and tilts. */
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	//? if >=1.20.5 {
	private void blockflight$noTurn(double mousea, CallbackInfo ci) {
	//?} else {
	/*private void blockflight$noTurn(CallbackInfo ci) {
	*///?}
		if (FpvSession.lookingThroughGoggles()) {
			FpvSession.get().mouseMoved(accumulatedDX, accumulatedDY);
			// (1.20.1 does this in here. What was left would turn the player's view all at once when the goggles come off.)
			accumulatedDX = 0;
			accumulatedDY = 0;
			ci.cancel();
		}
	}
}
