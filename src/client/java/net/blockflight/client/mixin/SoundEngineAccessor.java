package net.blockflight.client.mixin;

import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
	/** The sounds that are decoded as a whole. */
	@Accessor("soundBuffers")
	SoundBufferLibrary blockflight$buffers();
}
