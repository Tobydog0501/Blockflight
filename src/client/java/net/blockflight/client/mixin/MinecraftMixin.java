package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	// While flying, the crosshair must not target blocks/entities around the drone (no remote mining!).
	// Before 26.1 pick() lives in GameRenderer, so GameRendererMixin does this there and this mixin is empty.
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
