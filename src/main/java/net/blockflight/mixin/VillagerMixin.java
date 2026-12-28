package net.blockflight.mixin;

import net.blockflight.npc.DronePilots;
import net.blockflight.npc.VillagerPilots;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A villager with goggles and a radio is a drone pilot ({@link VillagerPilots}): he stays where he is instead of going about his day, and doesn't trade. */
@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
	private void blockflight$fly(CallbackInfo ci) {
		Villager self = (Villager) (Object) this;
		if (DronePilots.isPilot(self)) {
			self.getNavigation().stop();
			DronePilots.present(self);
			ci.cancel();
		}
	}

	@Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
	private void blockflight$equip(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		InteractionResult result = VillagerPilots.interact((Villager) (Object) this, player, hand);
		if (result != null) cir.setReturnValue(result);
	}
}
