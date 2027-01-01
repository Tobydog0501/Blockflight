package net.blockflight.mixin.compat;

import java.util.List;
import net.blockflight.compat.TaczCompat;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TaCZ looks for what a bullet hits only among what's near its path now. A fast drone was there when the shooter saw it, and is a few blocks further on by now ({@link TaczHitboxMixin}). */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
public abstract class TaczPathMixin {
	@Inject(method = "findEntityOnPath", at = @At("RETURN"), cancellable = true, require = 0)
	private static void blockflight$drone(Projectile bullet, Vec3 from, Vec3 to, CallbackInfoReturnable<Object> cir) {
		Object found = cir.getReturnValue();
		Object nearer = TaczCompat.droneBefore(bullet, from, to, found);
		if (nearer != found) cir.setReturnValue(nearer);
	}

	@Inject(method = "findEntitiesOnPath", at = @At("RETURN"), cancellable = true, require = 0)
	private static void blockflight$drones(Projectile bullet, Vec3 from, Vec3 to, CallbackInfoReturnable<List<Object>> cir) {
		List<Object> found = cir.getReturnValue();
		List<Object> all = TaczCompat.withDrones(bullet, from, to, found);
		if (all != found) cir.setReturnValue(all);
	}
}
