package net.blockflight.client.record;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.blockflight.Blockflight;
import net.blockflight.client.compat.IrisCompat;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * The pictures of a recording that the screen doesn't show, e.g. the drone from behind while its pilot looks through the goggles.
 *
 * <p>Right before the game draws the screen, the world is drawn once more for each of them, into the very picture that the screen is drawn in a moment
 * later, and copied out of it. So for the game, its shaders and other mods it's a frame like any other, only that the camera is somewhere else. The mixins
 * that put the camera in place ask here which view is being drawn.
 */
public final class ExtraViews {
	/** How long the outside cameras stay where the drone was lost, to have the explosion in the video. */
	private static final long STAY_NANOS = TimeUnit.SECONDS.toNanos(3);

	/** The view that's being drawn, or null: the screen. */
	private static @Nullable ExtraView drawing;
	/** The drone that was lost last, and when (System.nanoTime). */
	private static @Nullable DroneEntity lost;
	private static long lostNanos;
	/** The views whose shaders have been loaded for this flight: the ones before {@link #nextToLoad} on this list from the settings. */
	private static @Nullable List<ClientConfig.CameraView> loadedOf;
	private static int nextToLoad;
	/** The view that the screen has shown last in this flight. */
	private static ClientConfig.@Nullable CameraView screenView;

	private ExtraViews() {
	}

	/** An extra picture is being drawn, not the screen. */
	public static boolean drawing() {
		return drawing != null;
	}

	/** The camera view of what's being drawn: the screen's, or an extra picture's. */
	public static ClientConfig.CameraView view() {
		ExtraView v = drawing;
		return v != null ? v.view : ClientConfig.get().cameraView;
	}

	/** Where the camera of the extra picture that's being drawn has to be. Null: leave it as the game has it. */
	public static @Nullable FpvCamera place(float partialTicks) {
		return drawing == null ? null : drawing.place(FpvSession.get(), partialTicks);
	}

	/** The vertical field of view (degrees) of the extra picture that's being drawn, where the game would take {@code usual}. */
	public static float fov(float usual) {
		return drawing == null ? usual : drawing.fov(usual);
	}

	/**
	 * The drone we flew is gone: blown up, shot down. The cameras outside stay and film that for a moment. There can be more than one sign of it: we set it off,
	 * it isn't in the world any more, the server says so. The first one counts for how long they stay, the last one for where.
	 */
	public static void droneLost(DroneEntity drone) {
		if (!staying() || lost != drone) {
			lost = drone;
			lostNanos = System.nanoTime();
		}
		Recorder.get().droneLost();
	}

	/** A new flight begins: the cameras go with that drone. */
	public static void flightStarted() {
		lost = null;
		loadedOf = null;
		screenView = null;
	}

	/**
	 * With a shader pack, each view that's filmed besides the screen has its own copy of it, which takes seconds to load. So that's done when a flight begins, while
	 * the drone still stands on the ground, or when the views are chosen in the settings: one per screen frame, by drawing a picture that nobody gets.
	 */
	static void loadShaders() {
		if (!FpvSession.get().active()) {
			return;
		}
		ClientConfig.CameraView onScreen = ClientConfig.get().cameraView;
		List<ClientConfig.CameraView> views = ClientConfig.get().recording.views;
		if (screenView != onScreen || loadedOf != views) {
			// What's loaded already goes to the views that need it now, e.g. when the screen changes from one filmed view to another in the air.
			Map<Boolean, List<String>> own = Stream.of(ClientConfig.CameraView.values())
				.collect(Collectors.partitioningBy(ExtraViews::hasOwnPicture, Collectors.mapping(Enum::name, Collectors.toList())));
			IrisCompat.shareOut(screenView == null ? null : screenView.name(), own.get(true), own.get(false));
			screenView = onScreen;
		}
		if (loadedOf != views) {
			loadedOf = views;
			nextToLoad = 0;
		}
		while (nextToLoad < views.size()) {
			ClientConfig.CameraView view = views.get(nextToLoad++);
			if (hasOwnPicture(view) && IrisCompat.hasToLoad(view.name())) {
				try {
					draw(new ExtraView(view), () -> {
					});
				} catch (RuntimeException | LinkageError e) {
					Blockflight.LOGGER.error("FPV recorder: could not draw the {} view", view, e);
				}
				return;
			}
		}
	}

	/** Whether a recording draws this view for itself in flight, because the screen doesn't have the same picture. */
	private static boolean hasOwnPicture(ClientConfig.CameraView view) {
		return ClientConfig.get().recording.views.contains(view) && (view != ClientConfig.get().cameraView || new ExtraView(view).zooms());
	}

	/** The outside cameras are (still) where the drone was lost. */
	public static boolean staying() {
		if (lost != null && (System.nanoTime() - lostNanos > STAY_NANOS || lost.level() != Minecraft.getInstance().level)) {
			lost = null;
		}
		return lost != null;
	}

	/** Draws one picture of this view, and calls {@code finished} when it's there. */
	static void draw(ExtraView view, Runnable finished) {
		Minecraft mc = Minecraft.getInstance();
		FpvSession session = FpvSession.get();
		// Everything takes the drone for what the camera belongs to, as in flight: it isn't drawn in its own FPV view, and the hand isn't there.
		DroneEntity drone = session.active() ? session.drone() : lost;
		Entity before = mc.getCameraEntity();
		boolean whole = false;
		drawing = view;
		try {
			if (before != drone) mc.setCameraEntity(drone);
			IrisCompat.begin(view.view.name());
			((WorldDrawer) mc.gameRenderer).blockflight$drawWorld(finished);
			whole = true;
		} finally {
			try {
				if (!whole) ((WorldDrawer) mc.gameRenderer).blockflight$brokeOff();
			} finally {
				IrisCompat.end();
				drawing = null;
				if (before != drone && before != null) mc.setCameraEntity(before);
			}
		}
	}
}
