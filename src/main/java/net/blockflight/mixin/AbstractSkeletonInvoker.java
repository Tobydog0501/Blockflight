package net.blockflight.mixin;

import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A skeleton's own arrow (a stray's slowness arrow, a bogged's poison arrow) for shooting at drones. */
@Mixin(AbstractSkeleton.class)
public interface AbstractSkeletonInvoker {
	//? if >=1.21 {
	@Invoker("getArrow")
	AbstractArrow blockflight$getArrow(ItemStack projectile, float power, @Nullable ItemStack weapon);
	//?} else {
	/*@Invoker("getArrow")
	AbstractArrow blockflight$getArrow(ItemStack projectile, float power);
	*///?}
}
