package net.blockflight.client.sound;

import java.util.Locale;
import net.blockflight.Blockflight;
import net.blockflight.physics.Frame;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * One of the loops that make up a drone's motor sound (tools/gen_sounds.py computes them, a set for each frame): for low or for high revs, heard from outside or
 * with the drone's own microphone. {@link Motors} says how loud and how high each is.
 * <p>
 * Minecraft fixes a sound's range when it starts (start volume, at least 1, times the sound's attenuation distance)
 * and fades it linearly to silence there. This starts at a volume under 1, so the range is exactly the
 * {@code attenuation_distance} of the frame's event in assets/blockflight/sounds.json. On the way there it gets quieter faster than that: {@link net.blockflight.audio.Outdoors}.
 */
final class MotorSound extends AbstractTickableSoundInstance {
	/** Where a drone is heard from: from outside, wherever that is, or in its own FPV picture, where the frame's hum is loudest. */
	enum Place {
		OUTSIDE, ONBOARD;

		private final String id = name().toLowerCase(Locale.ROOT);
	}

	private final Motors motors;
	private final boolean high;
	final Place place;
	private float treble = 1;

	MotorSound(Motors motors, boolean high, Place place) {
		super(event(motors.drone().frame(), high, place), SoundSource.NEUTRAL, RandomSource.create());
		this.motors = motors;
		this.high = high;
		this.place = place;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.01F;
		if (place == Place.ONBOARD) {
			// In the middle of the head, not a hand's breadth beside it.
			this.relative = true;
			this.attenuation = SoundInstance.Attenuation.NONE;
		}
		follow();
	}

	private void follow() {
		if (!relative) {
			x = motors.drone().getX();
			y = motors.drone().getY();
			z = motors.drone().getZ();
		}
		pitch = motors.pitch(high);
	}

	@Override
	public void tick() {
		if (motors.over(this)) {
			stop();
			return;
		}
		follow();
		volume = motors.volume(high, place);
		float now = motors.treble(place);
		if (Math.abs(now - treble) > 0.004F) {
			treble = now;
			SoundFilter.set(this, now);
		}
	}

	@Override
	public String toString() {
		return String.format(Locale.ROOT, "%s %s %.3f %.3f %.3f", high ? "high" : "low", place.id, volume, pitch, treble);
	}

	/** A client-only event (in sounds.json, not the registry). */
	static SoundEvent event(Frame frame, boolean high, Place place) {
		return SoundEvent.createVariableRangeEvent(id(frame, high, place));
	}

	static Identifier id(Frame frame, boolean high, Place place) {
		return Blockflight.id("motor." + frame.id + (high ? ".high." : ".low.") + place.id);
	}

	/** How far the motors are heard, in blocks. Must match the {@code attenuation_distance} in assets/blockflight/sounds.json. */
	static int range(Frame frame) {
		return switch (frame) {
			case THREE -> 40;
			case FIVE -> 64;
			case SEVEN -> 80;
			case TEN -> 112;
		};
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
