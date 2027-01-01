package net.blockflight.client.sound;

import com.mojang.blaze3d.audio.Channel;
import net.blockflight.Blockflight;
import net.blockflight.client.mixin.ChannelAccessor;
import net.blockflight.client.mixin.SoundEngineAccessor;
import net.blockflight.client.mixin.SoundManagerAccessor;
import net.blockflight.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALCapabilities;
import org.lwjgl.openal.EXTEfx;

/** Makes a sound that plays duller, with OpenAL's own low-pass filter. */
final class SoundFilter {
	/** Sound Physics Remastered sets the filter of every sound by the walls around it, and the last one to set it wins. */
	private static final boolean TAKEN = Platform.isModLoaded("sound_physics_remastered");
	/** On the sound engine's thread only. One filter will do: a source takes its numbers and not the filter itself. */
	private static int filter;
	private static boolean missing;
	/** What the sources were last told, for the game test: the filter itself can't be asked for a source's numbers. */
	private static final java.util.Map<SoundInstance, Float> TOLD = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	private SoundFilter() {
	}

	/** treble: what's left of its high tones, 0..1. */
	static void set(SoundInstance sound, float treble) {
		if (TAKEN) return;
		ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).blockflight$engine())
			.blockflight$channels().get(sound);
		if (handle != null) handle.execute(channel -> {
			if (set(channel, treble)) TOLD.put(sound, treble);
		});
	}

	static double read(SoundInstance sound) {
		return TOLD.getOrDefault(sound, 1F);
	}

	/** False if it couldn't be done. */
	private static boolean set(Channel channel, float treble) {
		if (missing) return false;
		ALCapabilities can = AL.getCapabilities();
		if (can.alGenFilters == 0 || can.alFilteri == 0 || can.alFilterf == 0 || can.alIsFilter == 0) {
			missing = true;
			Blockflight.LOGGER.info("This sound driver has no filters: drones aren't duller from behind and behind walls");
			return false;
		}
		// The engine starts again with another audio device, which doesn't know the filter.
		if (filter == 0 || !EXTEfx.alIsFilter(filter)) {
			filter = EXTEfx.alGenFilters();
			EXTEfx.alFilteri(filter, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
			EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, 1);
		}
		EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, Math.max(0, Math.min(1, treble)));
		AL10.alSourcei(((ChannelAccessor) channel).blockflight$source(), EXTEfx.AL_DIRECT_FILTER, filter);
		return AL10.alGetError() == AL10.AL_NO_ERROR; // (and Minecraft doesn't take it for one of its own)
	}
}
