package net.blockflight.client.sound;

import net.blockflight.Blockflight;
import net.blockflight.client.radar.FinderReading;
import net.blockflight.client.session.FpvSession;
import net.blockflight.physics.DirectionFinding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * The beeps of the Direction Finder in the player's hand, which nobody else hears. It's a loop (tools/gen_sounds.py) that's played faster, and so higher too, the
 * louder the radio is: an octave for half of the meter. It's silent while the finder hears nothing.
 */
public final class FinderSound extends AbstractTickableSoundInstance {
	private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(Blockflight.id("finder"));
	/** The volume for a radio that it can just hear, and for one right in front of it. */
	private static final float QUIET = 0.22F;
	private static final float LOUD = 0.5F;
	/** How much the volume changes in a tick when it starts or stops. */
	private static final float FADE = 0.15F;
	/** How often (ticks) a sound that the sound engine dropped, or couldn't start, is tried again. */
	private static final int RETRY_TICKS = 20;
	private static @Nullable FinderSound playing;
	private static int retryIn;

	private FinderSound() {
		super(EVENT, SoundSource.PLAYERS, RandomSource.create());
		looping = true;
		delay = 0;
		relative = true;
		attenuation = SoundInstance.Attenuation.NONE;
		volume = 0.01F;
		pitch = pitch(FinderReading.db(1));
	}

	/** Once a tick: starts it when there's something to hear. It stops by itself. */
	public static void update() {
		SoundManager sounds = Minecraft.getInstance().getSoundManager();
		if (retryIn > 0) retryIn--;
		if (playing != null && (playing.isStopped() || retryIn == 0 && !sounds.isActive(playing))) {
			playing = null;
		}
		if (playing == null && audible()) {
			playing = new FinderSound();
			retryIn = RETRY_TICKS;
			sounds.play(playing);
		}
	}

	/** While the player looks through the goggles, they hear what the drone hears. */
	private static boolean audible() {
		return FinderReading.hears() && !FpvSession.lookingThroughGoggles();
	}

	private static float pitch(double db) {
		return (float) Math.pow(2, Mth.clamp(2 * db / DirectionFinding.FULL, 0, 2) - 1);
	}

	@Override
	public void tick() {
		double db = FinderReading.db(1);
		if (audible()) {
			float want = Mth.lerp((float) Mth.clamp(db / DirectionFinding.FULL, 0, 1), QUIET, LOUD);
			volume = Math.min(want, volume + FADE);
			pitch = pitch(db);
			return;
		}
		// (It keeps its pitch while it fades: the meter falls to 0.)
		volume -= FADE;
		if (volume <= 0 || Minecraft.getInstance().level == null) stop();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	/** The pitch that it beeps at now, or 0 (for the game test). */
	public static float beeping() {
		FinderSound s = playing;
		return s == null || s.isStopped() || !Minecraft.getInstance().getSoundManager().isActive(s) ? 0 : s.pitch;
	}
}
