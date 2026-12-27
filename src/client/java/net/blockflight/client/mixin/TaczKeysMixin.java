package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A pilot in the goggles has the radio in their hands, not a gun: all of TaCZ's keys and mouse buttons ask this first, so none of them does anything until the
 * goggles are off. Only applies when TaCZ is installed, and a change in TaCZ just turns it off.
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.InputExtraCheck", remap = false)
public abstract class TaczKeysMixin {
	@Inject(method = "isInGame", at = @At("HEAD"), cancellable = true, require = 0)
	private static void blockflight$notInTheGoggles(CallbackInfoReturnable<Boolean> cir) {
		if (FpvSession.lookingThroughGoggles()) {
			cir.setReturnValue(false);
		}
	}
}
