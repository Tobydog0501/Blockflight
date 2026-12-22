package net.blockflight.client.sound;

import java.util.EnumMap;
import java.util.Map;
import net.blockflight.Blockflight;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Doppler;
import net.blockflight.physics.Frame;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Looping motor buzz that follows a drone, pitched by motor output. The frame sets its pitch, how loud it is up close
 * and how far it carries: a 3" whines high and quiet, a 10" hums low and carries far. Flying past, it drops in pitch
 * ({@link Doppler}).
 * <p>
 * Minecraft fixes a sound's range when it starts (start volume, at least 1, times the sound's attenuation distance)
 * and fades it linearly to silence there. This starts at a volume under 1, so the range is exactly the
 * {@code attenuation_distance} of the frame's event in assets/blockflight/sounds.json (the bee loop's own is 6).
 */
final class MotorSound extends AbstractTickableSoundInstance {
	private static final Map<Frame, SoundEvent> EVENTS = new EnumMap<>(Frame.class);

	private final DroneEntity drone;
	private float smoothed;
	private final Doppler doppler = new Doppler();

	MotorSound(DroneEntity drone) {
		super(event(drone.frame()), SoundSource.NEUTRAL, RandomSource.create());
		this.drone = drone;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.01F;
		this.x = drone.getX();
		this.y = drone.getY();
		this.z = drone.getZ();
	}

	DroneEntity drone() {
		return drone;
	}

	private float motor() {
		FpvSession s = FpvSession.get();
		if (s.active() && s.drone() == drone) {
			return (float) s.state().motor;
		}
		return drone.getMotor();
	}

	@Override
	public void tick() {
		if (drone.isRemoved()) {
			stop();
			return;
		}
		float m = motor();
		smoothed += (m - smoothed) * 0.5F;
		x = drone.getX();
		y = drone.getY();
		z = drone.getZ();
		Frame frame = drone.frame();
		volume = smoothed < 0.005F ? 0 : (0.25F + smoothed * 0.75F) * loudness(frame);
		float low = idlePitch(frame);
		pitch = low + smoothed * (fullPitch(frame) - low);
		// Higher coming at you, lower going away. The pilot's own ears usually fly along, so they hear no change.
		Vec3 ears = FpvSession.listener();
		pitch *= (float) doppler.tick(Math.sqrt((x - ears.x) * (x - ears.x) + (y - ears.y) * (y - ears.y) + (z - ears.z) * (z - ears.z)));
		if (smoothed < 0.002F && m <= 0) {
			stop();
		}
	}

	/** The frame's motor sound: a client-only event (in sounds.json, not the registry). */
	static SoundEvent event(Frame frame) {
		return EVENTS.computeIfAbsent(frame, f -> SoundEvent.createVariableRangeEvent(Blockflight.id("motor." + f.id)));
	}

	/**
	 * How far the motors are heard, in blocks: the volume fades linearly to silence there, so a 3" is still at half
	 * volume 20 blocks away. Must match the {@code attenuation_distance} in assets/blockflight/sounds.json.
	 */
	static int range(Frame frame) {
		return switch (frame) {
			case THREE -> 40;
			case FIVE -> 64;
			case SEVEN -> 80;
			case TEN -> 112;
		};
	}

	/** Volume multiplier by frame size (how loud it is up close; capped at 1 by Minecraft). */
	static float loudness(Frame frame) {
		return switch (frame) {
			case THREE -> 0.5F;
			case FIVE -> 1.0F;
			case SEVEN -> 1.5F;
			case TEN -> 2.2F;
		};
	}

	/** Pitch at idle by frame size (Minecraft plays 0.5..2). */
	static float idlePitch(Frame frame) {
		return switch (frame) {
			case THREE -> 0.9F;
			case FIVE -> 0.55F;
			case SEVEN, TEN -> 0.5F;
		};
	}

	/** Pitch at full throttle by frame size. */
	static float fullPitch(Frame frame) {
		return switch (frame) {
			case THREE, FIVE -> 2.0F;
			case SEVEN -> 1.55F;
			case TEN -> 1.2F;
		};
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
