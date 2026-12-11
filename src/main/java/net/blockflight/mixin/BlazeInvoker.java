package net.blockflight.mixin;

import net.minecraft.world.entity.monster.Blaze;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The blaze's flames while it gets ready to shoot (at a drone). */
@Mixin(Blaze.class)
public interface BlazeInvoker {
	@Invoker("setCharged")
	void blockflight$setCharged(boolean charged);
}
