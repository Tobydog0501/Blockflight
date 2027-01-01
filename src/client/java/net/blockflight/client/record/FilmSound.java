package net.blockflight.client.record;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.blockflight.audio.Ears;
import net.blockflight.audio.Pcm;
import net.blockflight.audio.SoundMixer.Hearing;
import net.blockflight.audio.SoundTrack;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.client.sound.SoundTap;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The sound of a recording: what each of its views hears from its own camera, or what the player hears for a video of the screen. The game's sounds are mixed anew
 * for that ({@link SoundTrack}), as loud as the player has them set but for the master volume: a quiet game doesn't make a quiet video.
 */
public final class FilmSound {
	private static final Hearing NOTHING = new Hearing(new Ears(0, 0, 0, 1, 0, 0), List.of());

	private final List<Recording> views;
	private final SoundTrack track;
	/** The drones' motor sounds: each view hears its own. */
	private final Set<Pcm> motors = ConcurrentHashMap.newKeySet();
	private List<Ears> ears = List.of();

	FilmSound(List<Recording> views, List<SoundTrack.Sink> sinks) {
		this.views = List.copyOf(views);
		SoundTap.hold();
		track = new SoundTrack(SoundTap.playing(), motors, sinks, SoundTap::release);
	}

	/** Where the views' ears are now, in their order. */
	public List<Ears> ears() {
		return ears;
	}

	/** Every screen frame. film: seconds since the videos began. */
	void frame(long now, double film) {
		Minecraft mc = Minecraft.getInstance();
		DroneSounds.motorSamples(motors);
		float master = mc.options.getSoundSourceVolume(SoundSource.MASTER);
		boolean on = master > 0.001F; // (else the game doesn't start any sounds)
		float own = on ? mc.options.getSoundSourceVolume(SoundSource.NEUTRAL) : 0;
		//? if >=1.21.11 {
		float loudness = on ? 1 / master : 0; // it's part of every sound's volume
		//?} else {
		/*float loudness = 1; // (it's up to OpenAL's listener)
		*///?}
		List<Ears> at = new ArrayList<>(views.size());
		List<Hearing> hearings = new ArrayList<>(views.size());
		for (int i = 0; i < views.size(); i++) {
			Recording r = views.get(i);
			Ears e = r.ended ? NOTHING.ears() : ears(r);
			at.add(e);
			hearings.add(r.ended ? NOTHING : new Hearing(e, DroneSounds.motorSolos(i, r.view, own)));
		}
		ears = at;
		track.moment(now, film, loudness, hearings);
	}

	/** The ears of a view: at its camera, facing the way it does. */
	private static Ears ears(Recording r) {
		// Its own camera, or the screen's while that shows the same view. Without a flight it films the screen: then it's the player who hears.
		FpvCamera camera = r.extra == null ? null : r.needsDrawing() ? r.extra.camera() : FpvSession.get().active() ? FpvCamera.screen : null;
		if (camera == null) {
			return DroneSounds.ears();
		}
		Vec3 at = camera.position;
		if (!camera.fullRotation) {
			Vec3 ahead = Vec3.directionFromRotation(camera.xRot, camera.yRot);
			return new Ears(at.x, at.y, at.z, -Math.cos(Math.toRadians(camera.yRot)), 0, -Math.sin(Math.toRadians(camera.yRot)), ahead.x, ahead.y, ahead.z);
		}
		Vector3f right = camera.rotation.transform(new Vector3f(1, 0, 0));
		Vector3f ahead = camera.rotation.transform(new Vector3f(0, 0, -1));
		return new Ears(at.x, at.y, at.z, right.x, right.y, right.z, ahead.x, ahead.y, ahead.z);
	}

	/** This view's video is so long (seconds). */
	void end(Recording r, double film) {
		track.end(views.indexOf(r), film);
	}

	/** All views have ended. */
	void close() {
		track.close();
	}

	/** Waits until the sound of a view that has ended is complete. What went wrong, or null. */
	@Nullable IOException await(Recording r, long timeoutMs) {
		return track.await(views.indexOf(r), timeoutMs);
	}

	/** Whether this view hears a drone with the microphone on board. screen: whether the player does, whose screen it films without a flight. flown: we fly it. */
	public static boolean onboard(ClientConfig.@Nullable CameraView view, boolean screen, boolean flown) {
		return view == null || !FpvSession.get().active() ? screen : view == ClientConfig.CameraView.FPV && flown;
	}
}
