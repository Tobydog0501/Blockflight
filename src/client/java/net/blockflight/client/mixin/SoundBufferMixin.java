package net.blockflight.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import net.blockflight.audio.Pcm;
import net.blockflight.client.sound.SoundTap;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers what a sound is like, since recordings mix it themselves: its length and rate, and which file it's from ({@link SoundBufferLibraryMixin}). Only a sound
 * that isn't from one of the game's files (TaCZ's guns, which TaCZ keeps in memory anyway) keeps its samples.
 */
@Mixin(SoundBuffer.class)
public abstract class SoundBufferMixin implements SoundTap.Decoded {
	@Unique
	private @Nullable Pcm blockflight$pcm;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void blockflight$keep(ByteBuffer data, AudioFormat format, CallbackInfo ci) {
		blockflight$pcm = Pcm.of(data, format);
	}

	@Override
	public @Nullable Pcm blockflight$pcm() {
		return blockflight$pcm;
	}
}
