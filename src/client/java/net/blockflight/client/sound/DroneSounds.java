package net.blockflight.client.sound;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.blockflight.block.entity.AlarmBlockEntity;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3d;

/** Starts and stops the motor sounds of the drones near the listener, and the sirens of the Drone Alarms. */
public final class DroneSounds {
	private static final Map<Integer, Motors> MOTORS = new HashMap<>();
	private static final Map<AlarmBlockEntity, AlarmSound> SIRENS = new HashMap<>();
	/** How often (ticks) sounds that the sound engine dropped, or couldn't start, are tried again. */
	private static final int RETRY_TICKS = 20;
	private static int retryIn;

	private DroneSounds() {
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			MOTORS.clear();
			SIRENS.clear();
			return;
		}
		// Drones and alarms of another level aren't marked removed when we leave it.
		MOTORS.values().removeIf(Motors::stopped);
		SIRENS.values().removeIf(s -> s.isStopped() || s.gone());
		// The engine forgets every sound when it restarts (another audio device, F3+T) without telling them.
		SoundManager sounds = mc.getSoundManager();
		if (--retryIn <= 0 && (MOTORS.values().removeIf(m -> dropped(m, sounds)) | SIRENS.values().removeIf(s -> !sounds.isActive(s)))) {
			retryIn = RETRY_TICKS;
		}
		for (var entity : mc.level.entitiesForRendering()) {
			if (entity instanceof DroneEntity drone && Motors.motor(drone) > 0.01F) {
				MOTORS.computeIfAbsent(drone.getId(), id -> new Motors(drone));
			}
		}
		MOTORS.values().forEach(m -> m.tick(sounds));
	}

	private static boolean dropped(Motors motors, SoundManager sounds) {
		boolean lost = motors.lost(sounds);
		if (lost) motors.silence(sounds); // whatever is left of them: they start again together
		return lost;
	}

	/** Called every tick for each Drone Alarm that's on: starts its siren if it isn't wailing yet. It stops by itself. */
	public static void ring(AlarmBlockEntity alarm) {
		if (!SIRENS.containsKey(alarm)) {
			AlarmSound siren = new AlarmSound(alarm);
			SIRENS.put(alarm, siren);
			Minecraft.getInstance().getSoundManager().play(siren);
		}
	}

	/** How many sirens there are right now, their sound event and how far they carry, in blocks (for the game test). */
	public static int sirens() {
		return SIRENS.size();
	}

	public static SoundEvent sirenEvent() {
		return AlarmSound.EVENT;
	}

	public static int sirenRange() {
		return AlarmSound.RANGE;
	}

	/** The frame's motor sound events and how far they carry, in blocks (for the game test). */
	public static SoundEvent motorEvent(Frame frame, boolean high, boolean onboard) {
		return MotorSound.event(frame, high, onboard ? MotorSound.Place.ONBOARD : MotorSound.Place.OUTSIDE);
	}

	/** The loops that play for a drone, each as "low onboard 0.210 1.300": volume and pitch (for the game test). */
	public static List<String> motorLoops(DroneEntity drone) {
		Motors motors = MOTORS.get(drone.getId());
		return motors == null ? List.of() : motors.loops();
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
