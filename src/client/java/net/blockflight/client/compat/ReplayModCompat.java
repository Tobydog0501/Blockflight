package net.blockflight.client.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.blockflight.Blockflight;
import net.blockflight.rc.ReplaySpeed;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * Talks to Replay Mod (if installed) by reflection, so the mod has no build dependency on it and a changed Replay Mod
 * API only turns these features off. Inside a replay you can fly Freecam, and the radio can pause the replay and set
 * its speed. Replay Mod's HUD is hidden in the goggles by two optional mixins, {@code ReplayOverlayMixin} and
 * {@code RecordingIndicatorMixin}.
 */
public final class ReplayModCompat {
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("replaymod");
	private static boolean failed;
	private static boolean resolved;
	private static boolean warnedThrow;

	private static @Nullable Field instance;
	private static @Nullable Method getReplayHandler;
	private static @Nullable Method getReplaySender;
	private static @Nullable Method getOverlay;
	private static @Nullable Method paused;
	private static @Nullable Method setReplaySpeed;
	private static @Nullable Method getSpeedSliderValue;
	private static @Nullable Field speedSlider;

	private ReplayModCompat() {
	}

	/** Whether a Replay Mod replay is open (the world on screen is a recording). */
	public static boolean inReplay() {
		return replayHandler() != null;
	}

	/** Whether the open replay is paused. False when no replay is open. */
	public static boolean paused() {
		try {
			Object sender = sender();
			return sender != null && (boolean) paused.invoke(sender);
		} catch (Throwable t) {
			fail(t);
			return false;
		}
	}

	/** Pauses the open replay, or plays it at the speed on Replay Mod's slider (what its play button does). */
	public static void setPaused(boolean pause) {
		try {
			Object handler = replayHandler();
			if (handler == null) {
				return;
			}
			Object sender = getReplaySender.invoke(handler);
			double speed = pause ? 0 : (double) getSpeedSliderValue.invoke(getOverlay.invoke(handler));
			setReplaySpeed.invoke(sender, speed);
		} catch (Throwable t) {
			fail(t);
		}
	}

	/**
	 * Moves Replay Mod's speed slider to a step (0..36, see {@link ReplaySpeed}). The slider applies
	 * it itself unless the replay is paused, and playing again resumes at it.
	 */
	public static void setSpeedStep(int step) {
		try {
			Object handler = replayHandler();
			if (handler == null) {
				return;
			}
			Object slider = speedSlider.get(getOverlay.invoke(handler));
			slider.getClass().getMethod("setValue", int.class).invoke(slider, step);
		} catch (Throwable t) {
			fail(t);
		}
	}

	/** The step Replay Mod's speed slider is on (0..36, 9 = 1x), or 1x when no replay is open. */
	public static int speedStep() {
		try {
			Object handler = replayHandler();
			if (handler == null) {
				return ReplaySpeed.NORMAL_STEP;
			}
			Object slider = speedSlider.get(getOverlay.invoke(handler));
			return (int) slider.getClass().getMethod("getValue").invoke(slider);
		} catch (Throwable t) {
			fail(t);
			return ReplaySpeed.NORMAL_STEP;
		}
	}

	private static @Nullable Object replayHandler() {
		if (!LOADED || failed) {
			return null;
		}
		try {
			resolve();
			Object mod = instance.get(null);
			return mod == null ? null : getReplayHandler.invoke(mod);
		} catch (Throwable t) {
			fail(t);
			return null;
		}
	}

	private static @Nullable Object sender() throws ReflectiveOperationException {
		Object handler = replayHandler();
		return handler == null ? null : getReplaySender.invoke(handler);
	}

	private static void resolve() throws ReflectiveOperationException {
		if (resolved) {
			return;
		}
		ClassLoader cl = ReplayModCompat.class.getClassLoader();
		Class<?> mod = Class.forName("com.replaymod.replay.ReplayModReplay", false, cl);
		Class<?> handler = Class.forName("com.replaymod.replay.ReplayHandler", false, cl);
		Class<?> sender = Class.forName("com.replaymod.replay.ReplaySender", false, cl);
		Class<?> overlay = Class.forName("com.replaymod.replay.gui.overlay.GuiReplayOverlay", false, cl);
		instance = mod.getField("instance");
		getReplayHandler = mod.getMethod("getReplayHandler");
		getReplaySender = handler.getMethod("getReplaySender");
		getOverlay = handler.getMethod("getOverlay");
		paused = sender.getMethod("paused");
		setReplaySpeed = sender.getMethod("setReplaySpeed", double.class);
		getSpeedSliderValue = overlay.getMethod("getSpeedSliderValue");
		speedSlider = overlay.getField("speedSlider");
		resolved = true;
	}

	/**
	 * A missing or changed Replay Mod API turns the support off for good. An exception thrown inside Replay Mod (e.g.
	 * while a replay is still loading) only fails this one call.
	 */
	private static void fail(Throwable t) {
		if (t instanceof InvocationTargetException) {
			if (!warnedThrow) {
				warnedThrow = true;
				Blockflight.LOGGER.warn("Replay Mod call failed", t.getCause());
			}
			return;
		}
		if (!failed) {
			failed = true;
			Blockflight.LOGGER.warn("Replay Mod support is off: its API wasn't what Blockflight expected", t);
		}
	}
}
