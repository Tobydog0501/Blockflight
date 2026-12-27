package net.blockflight.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.util.concurrent.CompletableFuture;
import net.blockflight.client.sound.SoundTap;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which file each of the game's sounds is from, so that a recording can read it again and nobody has to keep its samples until then. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
	@Inject(method = "getCompleteBuffer", at = @At("RETURN"))
	private void blockflight$file(Identifier file, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
		cir.getReturnValue().thenAccept(buffer -> SoundTap.comesFrom(buffer, file));
	}
}
