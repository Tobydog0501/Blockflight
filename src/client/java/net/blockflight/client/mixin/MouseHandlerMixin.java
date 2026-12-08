package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	/** The pilot's head stays still while wearing goggles. */
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void blockflight$noTurn(double mousea, CallbackInfo ci) {
		if (FpvSession.lookingThroughGoggles()) {
			ci.cancel();
		}
	}
}
