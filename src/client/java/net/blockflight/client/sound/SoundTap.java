package net.blockflight.client.sound;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.blockflight.audio.Pcm;
import net.blockflight.audio.Voice;
import net.blockflight.client.mixin.SoundEngineAccessor;
import net.blockflight.client.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/** All sounds that Minecraft plays, as its OpenAL sources are told (ChannelMixin), so that a recording can mix them for each of its views. */
public final class SoundTap {
	private static final Set<Voice> PLAYING = ConcurrentHashMap.newKeySet();
	private static final RandomSource RANDOM = RandomSource.create();

	/** A sound whose samples have been kept (SoundBufferMixin). */
	public interface Decoded {
		@Nullable Pcm blockflight$pcm();
	}

	private SoundTap() {
	}

	/** Everything that plays now. It changes while one looks at it. */
	public static Set<Voice> playing() {
		return Collections.unmodifiableSet(PLAYING);
	}

	public static void play(Voice voice) {
		voice.play(System.nanoTime());
		PLAYING.add(voice);
	}

	public static void end(Voice voice) {
		voice.stop(System.nanoTime());
		PLAYING.remove(voice);
	}

	public static @Nullable Pcm pcm(SoundBuffer buffer) {
		return ((Decoded) (Object) buffer).blockflight$pcm();
	}

	/** The samples of a sound from sounds.json, the very ones that are played for it. Null while it's still being decoded, or if there's none. */
	static @Nullable Pcm load(Identifier event) {
		SoundManager sounds = Minecraft.getInstance().getSoundManager();
		WeighedSoundEvents found = sounds.getSoundEvent(event);
		if (found == null) return null;
		CompletableFuture<SoundBuffer> buffer = ((SoundEngineAccessor) ((SoundManagerAccessor) sounds).blockflight$engine()).blockflight$buffers()
			.getCompleteBuffer(found.getSound(RANDOM).getPath());
		return buffer.isDone() && !buffer.isCompletedExceptionally() ? pcm(buffer.join()) : null;
	}
}
