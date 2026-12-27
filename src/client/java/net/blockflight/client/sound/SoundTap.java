package net.blockflight.client.sound;

//? if <1.20.5 {
/*import com.mojang.blaze3d.audio.OggAudioStream;
*///?}
import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.blockflight.audio.Pcm;
import net.blockflight.audio.Voice;
import net.blockflight.client.mixin.SoundEngineAccessor;
import net.blockflight.client.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
//? if >=1.20.5 {
import net.minecraft.client.sounds.JOrbisAudioStream;
//?}
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/** All sounds that Minecraft plays, as its OpenAL sources are told (ChannelMixin), so that a recording can mix them for each of its views. */
public final class SoundTap {
	private static final Set<Voice> PLAYING = ConcurrentHashMap.newKeySet();
	private static final RandomSource RANDOM = RandomSource.create();

	/** The sounds whose files have been read again for the recordings that run, and how many those are. */
	private static final Set<Pcm> READ = ConcurrentHashMap.newKeySet();
	private static int recordings;

	/** A sound that we know the samples of (SoundBufferMixin). */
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

	/** The game has this sound from this file (SoundBufferLibraryMixin): its samples are only read again if a recording needs them. */
	public static void comesFrom(SoundBuffer buffer, Identifier file) {
		Pcm pcm = pcm(buffer);
		if (pcm == null || pcm.hasFile()) return;
		pcm.from(() -> {
			READ.add(pcm);
			return read(file);
		});
	}

	/** Decodes a file as the game does. On a recording's thread. */
	private static @Nullable Pcm read(Identifier file) throws IOException {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(file);
			//? if >=1.20.5 {
			JOrbisAudioStream audio = new JOrbisAudioStream(in)) {
			//?} else {
			/*OggAudioStream audio = new OggAudioStream(in)) {
			*///?}
			return Pcm.of(audio.readAll(), audio.getFormat());
		}
	}

	/** A recording starts. Call {@link #release} when it doesn't need any samples any more. */
	public static synchronized void hold() {
		recordings++;
	}

	public static synchronized void release() {
		if (--recordings > 0) return;
		READ.forEach(Pcm::letGo);
		READ.clear();
	}

	/** How many sounds have been read for recordings and are still in memory. */
	public static int inMemory() {
		return READ.size();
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
