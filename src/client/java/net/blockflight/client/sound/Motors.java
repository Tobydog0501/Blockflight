package net.blockflight.client.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.blockflight.audio.Ears;
import net.blockflight.audio.Pcm;
import net.blockflight.audio.SoundMixer;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.record.FilmSound;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.client.sound.MotorSound.Place;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.Doppler;
import net.blockflight.physics.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The sound of one drone's four motors. How fast they turn sets how high it is, and which of two loops is heard: Minecraft plays a sound at most twice as fast or
 * half as fast, and real motors change more than that between idling and full throttle. The two loops play side by side, and one fades into the other. Somebody
 * who listens with the drone's own microphone hears another pair. Flying past, it drops in pitch ({@link Doppler}).
 */
final class Motors {
	/** How fast the motors turn when they idle, as a part of their full revs. */
	private static final double IDLE = 0.12;
	/** The revs the loops were made at: tools/gen_sounds.py has the same numbers. */
	private static final double LOW = 0.29;
	private static final double HIGH = 0.62;
	/** Up to these revs only the low loop is heard, and from those on only the high one. */
	private static final double FROM = 0.36;
	private static final double TO = 0.54;
	/** Ticks it takes to change from hearing it outside to hearing it on board. */
	private static final float CHANGE_TICKS = 4;
	/** The motors are never quite steady: up to about this much, so that the loops never sound the same twice. */
	private static final double RESTLESS = 0.005;

	private final DroneEntity drone;
	private final List<MotorSound> sounds = new ArrayList<>(4);
	private final Doppler doppler = new Doppler();
	private final RandomSource random = RandomSource.create();
	private float motor;
	private float asked;
	private double revs = IDLE;
	private double drift;
	private double shift = 1;
	/** How much of it is heard on board, 0..1. */
	private float onboard;
	/** The Doppler effect for each view of a recording. */
	private final List<Doppler> filmed = new ArrayList<>();
	private double[] filmShift = {};

	Motors(DroneEntity drone) {
		this.drone = drone;
		this.onboard = heardOnboard() ? 1 : 0;
	}

	DroneEntity drone() {
		return drone;
	}

	/** How hard a drone's motors are driven, 0..1. */
	static float motor(DroneEntity drone) {
		FpvSession s = FpvSession.get();
		return s.active() && s.drone() == drone ? (float) s.state().motor : drone.getMotor();
	}

	/** We see its FPV picture and hear from there: with its own microphone. */
	private boolean heardOnboard() {
		if (FpvSession.droneEars() == null) return false;
		FpvSession s = FpvSession.get();
		return s.active() ? s.drone() == drone && ClientConfig.get().cameraView == ClientConfig.CameraView.FPV : VideoReceiver.get().drone() == drone;
	}

	/** Every client tick: what the motors do now, and the sounds that takes. */
	void tick(SoundManager manager) {
		asked = motor(drone);
		motor += (asked - motor) * 0.5F;
		revs = IDLE + (1 - IDLE) * motor;
		drift += (random.nextGaussian() * RESTLESS - drift) * 0.12;
		onboard = Mth.clamp(onboard + (heardOnboard() ? 1 : -1) / CHANGE_TICKS, 0, 1);
		// Higher coming at you, lower going away. The pilot's own ears usually fly along, so they hear no change.
		Vec3 ears = FpvSession.listener();
		shift = doppler.tick(drone.position().distanceTo(ears));
		sounds.removeIf(MotorSound::isStopped);
		for (Place place : Place.values()) {
			if (share(place) > 0 && sounds.stream().noneMatch(s -> s.place == place)) {
				for (boolean high : new boolean[] {false, true}) {
					MotorSound sound = new MotorSound(this, high, place);
					sounds.add(sound);
					manager.play(sound);
				}
			}
		}
	}

	private float share(Place place) {
		return place == Place.ONBOARD ? onboard : 1 - onboard;
	}

	/** The motors stand still, or the drone is gone or in a world we've left. */
	boolean stopped() {
		return drone.isRemoved() || drone.level() != Minecraft.getInstance().level || motor < 0.002F && asked < 0.002F;
	}

	/** Whether this sound isn't needed any more. */
	boolean over(MotorSound sound) {
		return stopped() || share(sound.place) <= 0;
	}

	/** The engine has dropped its sounds (it restarted) or couldn't start them. */
	boolean lost(SoundManager manager) {
		return sounds.stream().anyMatch(s -> !s.isStopped() && !manager.isActive(s));
	}

	void silence(SoundManager manager) {
		sounds.forEach(manager::stop);
	}

	/** For the game test: see {@link DroneSounds#motorLoops}. */
	List<String> loops() {
		return sounds.stream().filter(s -> !s.isStopped()).map(MotorSound::toString).toList();
	}

	float pitch(boolean high) {
		return pitch(high, shift);
	}

	private float pitch(boolean high, double shift) {
		return (float) Mth.clamp(revs * (1 + drift) / (high ? HIGH : LOW) * shift, 0.5, 2);
	}

	// ------------------------------------------------------------------ in recordings

	/** Adds the samples of its loops, those that are played and those that only a filmed view hears. */
	void samples(Set<Pcm> to) {
		for (Place place : Place.values()) {
			for (int high = 0; high < 2; high++) {
				Pcm sound = SoundTap.load(MotorSound.id(drone.frame(), high == 1, place));
				if (sound != null) to.add(sound);
			}
		}
	}

	/** Every tick of a recording: how its views move against it. */
	void film(List<Ears> views) {
		while (filmed.size() < views.size()) filmed.add(new Doppler());
		filmShift = new double[views.size()];
		for (int i = 0; i < filmShift.length; i++) {
			filmShift[i] = filmed.get(i).tick(drone.position().distanceTo(new Vec3(views.get(i).x(), views.get(i).y(), views.get(i).z())));
		}
	}

	/** What one view of a recording hears of it. volume: how loud the player has such sounds. */
	List<SoundMixer.Solo> solos(int index, ClientConfig.@Nullable CameraView view, float volume) {
		FpvSession s = FpvSession.get();
		boolean flown = drone == (s.active() ? s.drone() : VideoReceiver.get().drone());
		Place place = FilmSound.onboard(view, heardOnboard(), flown) ? Place.ONBOARD : Place.OUTSIDE;
		List<SoundMixer.Solo> out = new ArrayList<>(2);
		for (int high = 0; high < 2; high++) {
			Pcm sound = SoundTap.load(MotorSound.id(drone.frame(), high == 1, place));
			if (sound == null) continue;
			double shift = index < filmShift.length ? filmShift[index] : 1;
			out.add(new SoundMixer.Solo(drone.getId() + (high == 1 ? " high " : " low ") + place, sound, drone.getX(), drone.getY(), drone.getZ(),
				place == Place.ONBOARD ? 0 : MotorSound.range(drone.frame()), (float) loudness(high == 1, place) * volume, pitch(high == 1, shift)));
		}
		return out;
	}

	float volume(boolean high, Place place) {
		return (float) (Math.sqrt(share(place)) * loudness(high, place));
	}

	/** How loud a loop is for somebody who hears it from there. */
	private double loudness(boolean high, Place place) {
		if (motor < 0.005F) return 0;
		double f = Mth.clamp((revs - FROM) / (TO - FROM), 0, 1) * Math.PI / 2; // as loud halfway as at both ends
		double loud = place == Place.ONBOARD ? (0.3 + 0.7 * motor) * ONBOARD_LOUDNESS : (0.2 + 0.8 * motor) * loudness(drone.frame());
		return loud * (high ? Math.sin(f) : Math.cos(f));
	}

	/** How loud it is up close at full throttle, by frame size: a 5" among the loudest things around, but not the only one that's heard. */
	private static double loudness(Frame frame) {
		return switch (frame) {
			case THREE -> 0.24;
			case FIVE -> 0.40;
			case SEVEN -> 0.47;
			case TEN -> 0.55;
		};
	}

	/** The microphone on board hears each size about equally loud. */
	private static final double ONBOARD_LOUDNESS = 0.42;
}
