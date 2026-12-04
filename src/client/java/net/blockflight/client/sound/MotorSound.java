package net.blockflight.client.sound;

import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Looping motor buzz that follows a drone, pitched by motor output. */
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
		volume = smoothed < 0.005F ? 0 : 0.25F + smoothed * 0.75F;
		pitch = 0.55F + smoothed * 1.45F;
		if (smoothed < 0.002F && m <= 0) {
			stop();
		}
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
