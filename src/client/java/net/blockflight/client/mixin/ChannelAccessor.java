package net.blockflight.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Channel.class)
public interface ChannelAccessor {
	/** OpenAL's number for it. */
	@Accessor("source")
	int blockflight$source();
}
