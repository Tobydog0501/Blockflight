package net.blockflight.client.mixin;

import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
	/** The sounds that are decoded as a whole. */
	@Accessor("soundBuffers")
	SoundBufferLibrary blockflight$buffers();

	/** What each sound is played by. */
	@Accessor("instanceToChannel")
	Map<SoundInstance, ChannelAccess.ChannelHandle> blockflight$channels();
}
