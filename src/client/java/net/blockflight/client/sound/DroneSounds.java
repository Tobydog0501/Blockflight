package net.blockflight.client.sound;

import java.util.HashMap;
import java.util.Map;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3d;

/** Starts and stops motor sounds for drones near the listener. */
public final class DroneSounds {
	private static final Map<Integer, MotorSound> PLAYING = new HashMap<>();
	/** How often (ticks) sounds that the sound engine dropped, or couldn't start, are tried again. */
	private static final int RETRY_TICKS = 20;
	private static int retryIn;

	private DroneSounds() {
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			PLAYING.clear();
			return;
		}
		// Drones of another level aren't marked removed when we leave it.
		PLAYING.values().removeIf(s -> s.isStopped() || s.drone().isRemoved() || s.drone().level() != mc.level);
		// The engine forgets every sound when it restarts (another audio device, F3+T) without telling them.
		if (--retryIn <= 0 && PLAYING.values().removeIf(s -> !mc.getSoundManager().isActive(s))) {
			retryIn = RETRY_TICKS;
		}
		FpvSession session = FpvSession.get();
		for (var entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof DroneEntity drone)) continue;
			boolean local = session.active() && session.drone() == drone;
			float motor = local ? (float) session.state().motor : drone.getMotor();
			if (motor > 0.01F && !PLAYING.containsKey(drone.getId())) {
				MotorSound sound = new MotorSound(drone);
				PLAYING.put(drone.getId(), sound);
				mc.getSoundManager().play(sound);
			}
		}
	}

	/** The frame's motor sound event and how far it carries, in blocks (for the game test). */
	public static SoundEvent motorEvent(Frame frame) {
		return MotorSound.event(frame);
	}

	public static int motorRange(Frame frame) {
		return MotorSound.range(frame);
	}

	public static void playLocal(SoundEvent sound, Vector3d pos, float volume, float pitch) {
		Minecraft mc = Minecraft.getInstance();
		mc.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.NEUTRAL, volume, pitch,
			net.minecraft.util.RandomSource.create(), pos.x, pos.y, pos.z));
	}
}
