package net.blockflight.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.session.FpvSession;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The player's body while they look through the goggles: it stands there, but it's still a body. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Unique
	private static boolean blockflight$gogglesOn() {
		return FpvSession.lookingThroughGoggles() && !ReplayModCompat.inReplay();
	}

	/**
	 * Minecraft doesn't tell the server where the player is while the camera is somewhere else. For a pilot that went wrong: with the goggles put on in mid-jump, the
	 * server saw them hang in the air and kicked them for flying; and a hit moved them only in their own game, until the goggles came off.
	 */
	@ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isControlledCamera()Z"))
	private boolean blockflight$bodyStaysThere(boolean own) {
		return own || blockflight$gogglesOn();
	}

	/** Their hands are on the radio. (Minecraft only stops looking at the keys then: whoever was running or jumping would go on with it.) */
	@Inject(method = "aiStep", at = @At("HEAD"))
	private void blockflight$standsStill(CallbackInfo ci) {
		if (blockflight$gogglesOn()) {
			LocalPlayer body = (LocalPlayer) (Object) this;
			body.xxa = 0;
			body.zza = 0;
			body.setJumping(false);
		}
	}
}
