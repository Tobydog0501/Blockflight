package net.blockflight.mixin;

import net.blockflight.entity.DroneEntity;
import net.minecraft.server.level.ServerLevel;
//? if >=1.21.11 {
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
//?} else {
/*import net.minecraft.world.entity.projectile.ThrownPotion;
*///?}
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A splash (or lingering) potion that bursts on or next to a drone breaks it, like a shot. Vanilla potions only
 * splash living things and never hurt what they hit, so a witch's potion would leave a drone alone.
 */
//? if >=1.21.11 {
@Mixin(AbstractThrownPotion.class)
//?} else {
/*@Mixin(ThrownPotion.class)
*///?}
public abstract class ThrownPotionMixin {
	/** How close (blocks) to the burst a drone gets soaked; living things are splashed up to 4 blocks away. */
	private static final double SPLASH_REACH = 1.5;

	@Inject(method = "onHit", at = @At("HEAD"))
	private void blockflight$splashDrones(HitResult hit, CallbackInfo ci) {
		//? if >=1.21.11 {
		AbstractThrownPotion self = (AbstractThrownPotion) (Object) this;
		//?} else {
		/*ThrownPotion self = (ThrownPotion) (Object) this;
		*///?}
		if (!(self.level() instanceof ServerLevel level)) {
			return;
		}
		for (DroneEntity drone : level.getEntitiesOfClass(DroneEntity.class, self.getBoundingBox().inflate(SPLASH_REACH))) {
			drone.hurtServer(level, self.damageSources().thrown(self, self.getOwner()), 1F);
		}
	}
}
