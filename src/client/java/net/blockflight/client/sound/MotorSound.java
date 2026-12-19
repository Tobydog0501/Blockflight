package net.blockflight.client.sound;

import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Looping motor buzz that follows a drone, pitched by motor output. The frame sets how loud it is and its pitch: a 3"
 * whines high and quiet, a 10" hums low and carries far (a volume over 1 is heard further: 16 blocks per 1).
 */
final class MotorSound extends AbstractTickableSoundInstance {
	private final DroneEntity drone;
	private float smoothed;

	MotorSound(DroneEntity drone) {
		super(SoundEvents.BEE_LOOP, SoundSource.NEUTRAL, RandomSource.create());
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
		if (smoothed < 0.002F && m <= 0) {
			stop();
		}
	}

	/** Volume multiplier by frame size. */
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
