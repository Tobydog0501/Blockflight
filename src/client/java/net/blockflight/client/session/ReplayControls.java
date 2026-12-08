package net.blockflight.client.session;

import net.blockflight.Blockflight;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.ReplaySpeed;
import net.blockflight.rc.SwitchMode;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The radio drives a Replay Mod replay: the "Replay: play / pause" switch and a speed pot (S1 on a Pocket). The pot
 * moves Replay Mod's own speed slider, and only when it is turned, so the mouse and P keep working too.
 */
public final class ReplayControls {
	/** How far (0..1 of travel) the pot must move before it counts, so a jittery pot can't flicker between steps. */
	private static final double POT_HYSTERESIS = 0.01;

	private static boolean primed;
	private static boolean pauseWas;
	private static double potWas = Double.NaN;
	private static int stepWas = -1;

	private ReplayControls() {
	}

	/** Called every mod tick while a replay is open, after {@link Bindings#update()}. */
	public static void tick() {
		boolean pause = Bindings.isOn(Action.REPLAY_PAUSE);
		if (primed && pause != pauseWas) {
			// Hold: the switch says what it should be. Toggle: each press flips it, whatever P or the mouse did.
			boolean paused = Bindings.radioMode(Action.REPLAY_PAUSE) == SwitchMode.HOLD ? pause : !ReplayModCompat.paused();
			ReplayModCompat.setPaused(paused);
			say(paused ? Component.translatable("message.blockflight.replay_paused")
				: Component.translatable("message.blockflight.replay_playing", ReplaySpeed.label(ReplayModCompat.speedStep())));
		}
		pauseWas = pause;
		primed = true;

		JoystickManager js = JoystickManager.get();
		ControllerProfile profile = js.profile();
		double pot = profile != null && js.isConnected() ? profile.replaySpeedPot(js.axes()) : Double.NaN;
		if (Double.isNaN(pot)) {
			potWas = Double.NaN;
			stepWas = -1;
			return;
		}
		if (Double.isNaN(potWas)) {
			// Where the pot sits when the replay opens: it takes over once it is turned.
			potWas = pot;
			stepWas = ReplaySpeed.step(pot);
			return;
		}
		if (Math.abs(pot - potWas) < POT_HYSTERESIS) {
			return;
		}
		potWas = pot;
		int step = ReplaySpeed.step(pot);
		if (step != stepWas) {
			stepWas = step;
			ReplayModCompat.setSpeedStep(step);
			say(Component.translatable("message.blockflight.replay_speed", ReplaySpeed.label(step)));
		}
	}

	/** Forgets the switch and pot positions (no replay open), so a new replay doesn't react to them right away. */
	public static void reset() {
		primed = false;
		potWas = Double.NaN;
		stepWas = -1;
	}

	private static void say(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			Blockflight.overlay(mc.player, message);
		}
	}
}
