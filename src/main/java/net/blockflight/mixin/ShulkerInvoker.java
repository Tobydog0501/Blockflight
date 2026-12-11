package net.blockflight.mixin;

import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Opens the shulker's shell while it shoots (at a drone). */
@Mixin(Shulker.class)
public interface ShulkerInvoker {
	@Invoker("setRawPeekAmount")
	void blockflight$setRawPeekAmount(int amount);
}
