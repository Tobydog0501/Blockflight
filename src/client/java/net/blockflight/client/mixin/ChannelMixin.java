package net.blockflight.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import java.nio.ByteBuffer;
import net.blockflight.audio.Pcm;
import net.blockflight.audio.Voice;
import net.blockflight.client.sound.SoundTap;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes what an OpenAL source is told, for the sound of recordings ({@link SoundTap}). One of these plays one sound. */
@Mixin(Channel.class)
public abstract class ChannelMixin {
	@Shadow
	private @Nullable AudioStream stream;
	@Unique
	private final Voice blockflight$voice = new Voice();

	@Inject(method = "play", at = @At("HEAD"))
	private void blockflight$play(CallbackInfo ci) {
		SoundTap.play(blockflight$voice);
	}

	@Inject(method = "pause", at = @At("HEAD"))
	private void blockflight$pause(CallbackInfo ci) {
		blockflight$voice.pause(System.nanoTime());
	}

	@Inject(method = "unpause", at = @At("HEAD"))
	private void blockflight$unpause(CallbackInfo ci) {
		blockflight$voice.unpause(System.nanoTime());
	}

	@Inject(method = "stop", at = @At("HEAD"))
	private void blockflight$stop(CallbackInfo ci) {
		blockflight$voice.stop(System.nanoTime());
	}

	@Inject(method = "destroy", at = @At("HEAD"))
	private void blockflight$destroy(CallbackInfo ci) {
		SoundTap.end(blockflight$voice);
	}

	@Inject(method = "setSelfPosition", at = @At("HEAD"))
	private void blockflight$position(Vec3 at, CallbackInfo ci) {
		blockflight$voice.position(at.x, at.y, at.z);
	}

	@Inject(method = "setPitch", at = @At("HEAD"))
	private void blockflight$pitch(float pitch, CallbackInfo ci) {
		blockflight$voice.pitch(pitch, System.nanoTime());
	}

	@Inject(method = "setLooping", at = @At("HEAD"))
	private void blockflight$looping(boolean looping, CallbackInfo ci) {
		blockflight$voice.looping(looping);
	}

	@Inject(method = "setVolume", at = @At("HEAD"))
	private void blockflight$volume(float volume, CallbackInfo ci) {
		blockflight$voice.gain(volume);
	}

	@Inject(method = "disableAttenuation", at = @At("HEAD"))
	private void blockflight$everywhere(CallbackInfo ci) {
		blockflight$voice.range(0);
	}

	@Inject(method = "linearAttenuation", at = @At("HEAD"))
	private void blockflight$range(float blocks, CallbackInfo ci) {
		blockflight$voice.range(blocks);
	}

	@Inject(method = "setRelative", at = @At("HEAD"))
	private void blockflight$relative(boolean relative, CallbackInfo ci) {
		blockflight$voice.relative(relative);
	}

	@Inject(method = "attachStaticBuffer", at = @At("HEAD"))
	private void blockflight$sound(SoundBuffer buffer, CallbackInfo ci) {
		blockflight$voice.attach(SoundTap.pcm(buffer));
	}

	/** The next piece of a sound that's decoded while it plays. */
	@ModifyExpressionValue(method = "pumpBuffers", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/AudioStream;read(I)Ljava/nio/ByteBuffer;"))
	private ByteBuffer blockflight$piece(ByteBuffer piece) {
		if (piece != null && stream != null) {
			blockflight$voice.append(Pcm.of(piece, stream.getFormat()), System.nanoTime());
		}
		return piece;
	}
}
