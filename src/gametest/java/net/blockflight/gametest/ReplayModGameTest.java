package net.blockflight.gametest;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.blockflight.Blockflight;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.ReplaySpeed;
import net.blockflight.rc.SwitchBinding;
import net.blockflight.rc.SwitchMode;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Replay Mod: records a short drone flight, opens the replay, and checks that the recorded flight doesn't take over,
 * that Freecam flies inside the replay (also while it is paused), that recordings can film its other views there, and that the radio pauses it and sets its
 * speed.
 * Only runs when Replay Mod is loaded; then the main test is skipped:
 * SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest -Preplaymod
 *
 * <p>The test thread only wakes up on game ticks, and a paused replay has none (nor does one that reached its end), so
 * everything that happens while the replay is paused runs as a {@link FrameScript} on the client, once per frame.
 */
public class ReplayModGameTest implements FabricClientGameTest {
	// The keyboard radio's axes: roll, pitch, throttle, yaw, then a pause switch, the speed pot and an arm switch.
	private static final int PAUSE_AXIS = 4;
	private static final int POT_AXIS = 5;
	private static final int ARM_AXIS = 6;
	private static final float[] AXES = {0, 0, -1, 0, -1, 0, -1};
	private static final int THROTTLE_AXIS = 2;

	/** The script run on every rendered frame, if any. */
	private static volatile @Nullable FrameScript script;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (!FabricLoader.getInstance().isModLoaded("replaymod")) {
			return;
		}
		ctx.runOnClient(mc -> HudElementRegistry.addLast(Blockflight.id("test_frame_script"), (graphics, delta) -> {
			FrameScript s = script;
			if (s != null) s.frame(Minecraft.getInstance());
		}));
		ctx.runOnClient(mc -> {
			JoystickManager js = JoystickManager.get();
			js.poll();
			js.select(js.keyboardDevice());
			js.setTestAxes(AXES.clone());
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().wind.enabled = false;
			ClientConfig.get().updateNotice = false;
			ControllerProfile p = js.profile();
			p.bindings.put(Action.ARM.name(), SwitchBinding.axis(ARM_AXIS, 0.33, 1.01));
			p.bindings.put(Action.REPLAY_PAUSE.name(), SwitchBinding.axis(PAUSE_AXIS, 0.33, 1.01));
			Bindings.setRadioMode(Action.ARM, SwitchMode.HOLD);
			Bindings.setRadioMode(Action.REPLAY_PAUSE, SwitchMode.HOLD);
			p.replaySpeedAxis = POT_AXIS;
			p.replaySpeedReversed = false;
		});
		// No "Saving Replay File..." name prompt: the recording is saved as soon as the world closes.
		ctx.runOnClient(mc -> {
			try {
				Class<?> rm = Class.forName("com.replaymod.core.ReplayMod");
				Object registry = rm.getMethod("getSettingsRegistry").invoke(rm.getField("instance").get(null));
				Object key = Class.forName("com.replaymod.recording.Setting").getField("RENAME_DIALOG").get(null);
				Class<?> keyClass = Class.forName("com.replaymod.core.SettingsRegistry$SettingKey");
				registry.getClass().getMethod("set", keyClass, Object.class).invoke(registry, key, false);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		Path folder = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("replay_recordings"));
		Set<Path> before = replays(folder);

		// A short flight of a real drone entity, recorded by Replay Mod (it records singleplayer by default).
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getServer().runOnServer(FpvClientGameTest::noFairPlay);
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("time set day");
			ctx.waitTicks(40);
			ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
			ctx.waitFor(mc -> FpvSession.get().active(), 200);
			assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind()) == FpvSession.Kind.ENTITY, "recorded flight is an entity drone");
			// Long enough that the replay (slowed down below) can't reach its end, where Replay Mod pauses it.
			waitMillis(ctx, 12000);
			// No RECORDING indicator in the goggles; it's back once they're off.
			ctx.takeScreenshot("replay-00-recording-flying");
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 100);
			waitMillis(ctx, 1000);
			ctx.takeScreenshot("replay-00-recording-back");
		}
		Path replay = waitForNewReplay(ctx, folder, before);
		System.out.println("[blockflight-test] replay: " + replay);
		ctx.takeScreenshot("replay-00-saved");

		ctx.runOnClient(mc -> {
			try {
				Class<?> mod = Class.forName("com.replaymod.replay.ReplayModReplay");
				Object instance = mod.getField("instance").get(null);
				mod.getMethod("startReplay", File.class).invoke(instance, replay.toFile());
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		ctx.waitFor(mc -> ReplayModCompat.inReplay() && mc.level != null && mc.player != null, 1200);
		System.out.println("[blockflight-test] replay open, player " + ctx.computeOnClient(mc -> mc.player.getClass().getName()));

		// The recorded SessionStartS2C plays back: it must not start a flight (or move the camera).
		long until = System.nanoTime() + 15_000_000_000L;
		boolean sawPilotedDrone = false;
		while (System.nanoTime() < until && !sawPilotedDrone) {
			ctx.waitTick();
			sawPilotedDrone = ctx.computeOnClient(mc -> anyDrone(mc, DroneEntity::isPiloted));
			assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "a recorded flight must not start a session");
		}
		assertTrue(sawPilotedDrone, "the recorded flight should play back");
		waitMillis(ctx, 500);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "a recorded flight must not start a session");
		assertTrue(ctx.computeOnClient(mc -> mc.getCameraEntity() == mc.player), "the replay camera stays Replay Mod's");
		ctx.takeScreenshot("replay-01-playing");
		// 0.1x from here on, so the replay never reaches its end during the test.
		ctx.runOnClient(mc -> ReplayModCompat.setSpeedStep(0));

		// Freecam inside the replay.
		Vec3 launchEye = ctx.computeOnClient(mc -> mc.player.getEyePosition());
		// H: Replay Mod unbinds the mod's keys that clash with its own in a replay (H is its path preview), so the
		// goggles key is read directly. Held for a moment, as a real key press is.
		tapKey(ctx, Bindings.key(Action.TOGGLE_GOGGLES));
		waitUntil(ctx, mc -> FpvSession.get().active(), 3000, "H should start a flight in the replay");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind()) == FpvSession.Kind.FREECAM, "a replay flight is Freecam");
		assertTrue(ctx.computeOnClient(mc -> mc.getCameraEntity() == FpvSession.get().drone()), "the camera is on the drone");

		// The radio pauses the replay (Hold: switch on = paused). While paused the mod keeps ticking in real time: arm
		// and climb, then play again.
		long[] gameTime = new long[2];
		double[] height = new double[2];
		long[] t0 = new long[1];
		runScript(ctx, new FrameScript()
			.step("pause switch should pause the replay", mc -> axisNow(PAUSE_AXIS, 1), mc -> ReplayModCompat.paused())
			.step("arming must work while the replay is paused", mc -> {
				gameTime[0] = mc.level.getGameTime();
				axisNow(ARM_AXIS, 1);
			}, mc -> FpvSession.get().state().armed)
			.step("climb while paused", mc -> {
				height[0] = FpvSession.get().state().pos.y;
				axisNow(THROTTLE_AXIS, 0.3f);
				t0[0] = System.nanoTime();
			}, mc -> System.nanoTime() - t0[0] > 1_500_000_000L)
			.step("pause switch off should play the replay", mc -> {
				height[1] = FpvSession.get().state().pos.y;
				gameTime[1] = mc.level.getGameTime();
				axisNow(THROTTLE_AXIS, 0.1f);
				axisNow(PAUSE_AXIS, -1);
			}, mc -> !ReplayModCompat.paused()));
		System.out.println("[blockflight-test] paused replay climb " + height[0] + " -> " + height[1] + ", game time "
			+ gameTime[0] + " -> " + gameTime[1]);
		assertTrue(gameTime[1] == gameTime[0], "the paused replay should not tick");
		assertTrue(height[1] > height[0] + 0.5, "the drone should fly while the replay is paused");
		// Replay Mod's timeline and buttons are hidden in the goggles (back in replay-05-back).
		ctx.takeScreenshot("replay-02-flying");
		// V is Replay Mod's in a replay: switch the view directly.
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.CHASE);
		waitMillis(ctx, 300);
		ctx.takeScreenshot("replay-03-chase");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.LINE_OF_SIGHT);
		waitMillis(ctx, 300);
		ctx.takeScreenshot("replay-04-line-of-sight");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		filmOtherViews(ctx);

		// The speed pot: center = 1x, lower half slower, top = 7.75x. It takes over when it moves.
		setAxis(ctx, POT_AXIS, -0.5f);
		int slow = ReplaySpeed.step(0.25);
		waitUntil(ctx, mc -> ReplayModCompat.speedStep() == slow, 2000, "pot at 1/4 should slow the replay");
		assertTrue(Math.abs(replaySpeed(ctx) - ReplaySpeed.speed(slow)) < 1e-6, "replay plays at the pot's speed");
		setAxis(ctx, POT_AXIS, 1);
		waitUntil(ctx, mc -> ReplayModCompat.speedStep() == ReplaySpeed.MAX_STEP, 2000, "pot at the top should be 7.75x");
		assertTrue(Math.abs(replaySpeed(ctx) - 7.75) < 1e-6, "replay plays at 7.75x");
		setAxis(ctx, POT_AXIS, 0);
		waitUntil(ctx, mc -> ReplayModCompat.speedStep() == ReplaySpeed.NORMAL_STEP, 2000, "pot at center should be 1x");
		setAxis(ctx, POT_AXIS, -1);
		waitUntil(ctx, mc -> ReplayModCompat.speedStep() == 0, 2000, "pot at the bottom should be 0.1x");

		// Toggle: each press of the button flips the replay.
		boolean[] stillPaused = new boolean[1];
		runScript(ctx, new FrameScript()
			.step("toggle: first press pauses", mc -> {
				Bindings.setRadioMode(Action.REPLAY_PAUSE, SwitchMode.TOGGLE);
				axisNow(PAUSE_AXIS, 1);
			}, mc -> ReplayModCompat.paused())
			.step("toggle: release", mc -> {
				axisNow(PAUSE_AXIS, -1);
				t0[0] = System.nanoTime();
			}, mc -> System.nanoTime() - t0[0] > 300_000_000L)
			.step("toggle: next press plays", mc -> {
				stillPaused[0] = ReplayModCompat.paused();
				axisNow(PAUSE_AXIS, 1);
			}, mc -> !ReplayModCompat.paused())
			.step("toggle: release again", mc -> axisNow(PAUSE_AXIS, -1), mc -> true));
		assertTrue(stillPaused[0], "toggle: releasing keeps it paused");

		// Goggles off: back to where the flight started.
		setAxis(ctx, 2, -1);
		setAxis(ctx, ARM_AXIS, -1);
		waitMillis(ctx, 300);
		tapKey(ctx, Bindings.key(Action.TOGGLE_GOGGLES));
		waitUntil(ctx, mc -> !FpvSession.get().active(), 3000, "goggles off ends the replay flight");
		waitMillis(ctx, 300);
		Vec3 eye = ctx.computeOnClient(mc -> mc.player.getEyePosition());
		System.out.println("[blockflight-test] replay camera " + launchEye + " -> " + eye);
		assertTrue(ctx.computeOnClient(mc -> mc.getCameraEntity() == mc.player), "the replay camera is back");
		assertTrue(eye.distanceTo(launchEye) < 0.25, "the replay camera returns to where the flight started");
		ctx.takeScreenshot("replay-05-back");

		ctx.runOnClient(mc -> {
			try {
				Class<?> mod = Class.forName("com.replaymod.replay.ReplayModReplay");
				Object handler = mod.getMethod("getReplayHandler").invoke(mod.getField("instance").get(null));
				handler.getClass().getMethod("endReplay").invoke(handler);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		ctx.waitFor(mc -> mc.level == null && !ReplayModCompat.inReplay(), 600);
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(null);
			ControllerProfile p = JoystickManager.get().profile();
			p.bindings.remove(Action.ARM.name());
			p.bindings.remove(Action.REPLAY_PAUSE.name());
			p.replaySpeedAxis = -1;
		});
	}

	private static boolean anyDrone(Minecraft mc, Predicate<DroneEntity> test) {
		if (mc.level == null) return false;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof DroneEntity d && test.test(d)) return true;
		}
		return false;
	}

	private static double replaySpeed(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> {
			try {
				Class<?> mod = Class.forName("com.replaymod.replay.ReplayModReplay");
				Object handler = mod.getMethod("getReplayHandler").invoke(mod.getField("instance").get(null));
				Object sender = handler.getClass().getMethod("getReplaySender").invoke(handler);
				return (double) Class.forName("com.replaymod.replay.ReplaySender").getMethod("getReplaySpeed").invoke(sender);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	/** Presses a key for 150 ms, like a person does (pressKey releases it before a frame could see it down). */
	private static void tapKey(ClientGameTestContext ctx, KeyMapping key) {
		ctx.getInput().holdKey(key);
		waitMillis(ctx, 150);
		ctx.getInput().releaseKey(key);
	}

	private static void setAxis(ClientGameTestContext ctx, int axis, float value) {
		ctx.runOnClient(mc -> axisNow(axis, value));
	}

	/** Moves one radio axis. Client thread. */
	private static void axisNow(int axis, float value) {
		float[] a = JoystickManager.get().axes();
		float[] axes = AXES.clone();
		System.arraycopy(a, 0, axes, 0, Math.min(a.length, axes.length));
		axes[axis] = value;
		JoystickManager.get().setTestAxes(axes);
	}

	/** Runs a script on the client's frames and waits (on ticks, so the script must end with the replay playing). */
	private static void runScript(ClientGameTestContext ctx, FrameScript s) {
		ctx.runOnClient(mc -> script = s);
		// If the test thread wakes up the replay is playing, so giving up here can't leave it stuck paused.
		long deadline = System.nanoTime() + 60_000_000_000L;
		while (!s.done) {
			ctx.waitTick();
			if (System.nanoTime() > deadline) {
				ctx.runOnClient(mc -> script = null);
				throw new AssertionError("frame script never finished (is the HUD rendered?)");
			}
		}
		ctx.runOnClient(mc -> script = null);
		if (s.failure != null) {
			ctx.takeScreenshot("replay-failed");
			throw new AssertionError(s.failure);
		}
	}

	/**
	 * Steps run on the client thread, one check per rendered frame, each with a start action and a done condition.
	 * A step that isn't done within 5 s fails the script; whatever happens, the script ends with the replay playing,
	 * or the test thread would never wake up again.
	 */
	private static final class FrameScript {
		private final List<String> names = new ArrayList<>();
		private final List<Consumer<Minecraft>> starts = new ArrayList<>();
		private final List<Predicate<Minecraft>> checks = new ArrayList<>();
		private int index;
		private boolean started;
		private long since;
		volatile boolean done;
		volatile @Nullable String failure;

		FrameScript step(String name, Consumer<Minecraft> start, Predicate<Minecraft> isDone) {
			names.add(name);
			starts.add(start);
			checks.add(isDone);
			return this;
		}

		void frame(Minecraft mc) {
			if (done) return;
			try {
				if (!started) {
					started = true;
					since = System.nanoTime();
					starts.get(index).accept(mc);
				}
				if (checks.get(index).test(mc)) {
					started = false;
					if (++index == names.size()) {
						done = true;
					}
				} else if (System.nanoTime() - since > 5_000_000_000L) {
					fail(names.get(index));
				}
			} catch (RuntimeException e) {
				fail(names.get(index) + ": " + e);
			}
		}

		private void fail(String message) {
			failure = message;
			Bindings.setRadioMode(Action.REPLAY_PAUSE, SwitchMode.HOLD);
			axisNow(PAUSE_AXIS, -1);
			ReplayModCompat.setPaused(false);
			done = true;
		}
	}

	/**
	 * In a replay the mod ticks on real time, not on game ticks (which a paused replay doesn't have), so waits are in
	 * milliseconds.
	 */
	private static void waitMillis(ClientGameTestContext ctx, long ms) {
		long until = System.nanoTime() + ms * 1_000_000L;
		while (System.nanoTime() < until) {
			ctx.waitTick();
		}
	}

	private static void waitUntil(ClientGameTestContext ctx, Predicate<Minecraft> cond, long ms, String msg) {
		long until = System.nanoTime() + ms * 1_000_000L;
		while (!ctx.computeOnClient(cond::test)) {
			if (System.nanoTime() > until) {
				ctx.takeScreenshot("replay-failed");
				throw new AssertionError(msg);
			}
			ctx.waitTick();
		}
	}

	/** Films the drone from outside while its pilot flies FPV through a paused replay, where the game doesn't tick. Recording starts because the drone is armed. */
	private static void filmOtherViews(ClientGameTestContext ctx) {
		Path ffmpeg = FpvClientGameTest.standInFfmpeg(ctx);
		if (ffmpeg == null) {
			return;
		}
		long[] t0 = new long[1];
		runScript(ctx, new FrameScript()
			.step("pause before filming", mc -> axisNow(PAUSE_AXIS, 1), mc -> ReplayModCompat.paused())
			.step("recording should start in a paused replay", mc -> {
				ClientConfig.Recording r = ClientConfig.get().recording;
				r.format = ClientConfig.Recording.Format.MP4_FFMPEG;
				r.ffmpegPath = ffmpeg.toString();
				r.resolution = ClientConfig.Recording.Resolution.WINDOW;
				r.fps = 30;
				r.zoomLineOfSight = false;
				r.views = List.of(ClientConfig.CameraView.values());
				r.autoRecordWhenArmed = true;
				axisNow(THROTTLE_AXIS, 0.2f);
			}, mc -> Recorder.get().isRecording())
			.step("film for a while", mc -> t0[0] = System.nanoTime(), mc -> System.nanoTime() - t0[0] > 1_500_000_000L)
			.step("three files", mc -> ClientConfig.get().recording.autoRecordWhenArmed = false, mc -> Recorder.get().lastFiles().size() == 3)
			.step("play on", mc -> {
				axisNow(THROTTLE_AXIS, 0.1f);
				axisNow(PAUSE_AXIS, -1);
			}, mc -> !ReplayModCompat.paused()));
		List<ViewsTest.Clip> clips = ctx.computeOnClient(mc -> Recorder.get().lastFiles()).stream().map(ViewsTest.Clip::of).toList();
		Path screenshots = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("screenshots"));
		for (ViewsTest.Clip c : clips) {
			String name = "replay-04-video" + c.file().getFileName().toString().replaceAll(".*(_[a-z-]+)\\.mp4", "$1");
			ViewsTest.save(c.frame(c.seconds() / 2), screenshots.resolve(name + ".png"));
			System.out.println("[blockflight-test] filmed in a paused replay: " + name + ", " + c.frames() + " frames");
			assertTrue(c.frames() == clips.get(0).frames() && c.frames() >= 30, "the files should be equally long: " + clips);
		}
		double same = FpvClientGameTest.meanBlockDifference(clips.get(0).frame(1), clips.get(1).frame(1), false);
		assertTrue(same > 3, "FPV and chase should be different pictures: " + same);
		clips.forEach(ViewsTest.Clip::delete);
		ctx.runOnClient(mc -> {
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.AUTO;
			r.ffmpegPath = "";
			r.views = new ArrayList<>();
			r.zoomLineOfSight = true;
		});
	}

	private static Set<Path> replays(Path folder) {
		Set<Path> out = new HashSet<>();
		if (!Files.isDirectory(folder)) return out;
		try (Stream<Path> s = Files.list(folder)) {
			s.filter(p -> p.getFileName().toString().endsWith(".mcpr")).forEach(out::add);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		return out;
	}

	/** Waits for Replay Mod to finish writing the recording: a new .mcpr whose size has stopped changing. */
	private static Path waitForNewReplay(ClientGameTestContext ctx, Path folder, Set<Path> before) {
		long until = System.nanoTime() + 60_000_000_000L;
		Path found = null;
		long size = -1;
		long stableSince = 0;
		while (System.nanoTime() < until) {
			ctx.waitTick();
			for (Path p : replays(folder)) {
				if (!before.contains(p)) found = p;
			}
			if (found == null) continue;
			long now;
			try {
				now = Files.size(found);
			} catch (IOException e) {
				continue;
			}
			if (now != size) {
				size = now;
				stableSince = System.nanoTime();
			} else if (size > 0 && System.nanoTime() - stableSince > 2_000_000_000L) {
				return found;
			}
		}
		ctx.takeScreenshot("replay-failed");
		try (Stream<Path> s = Files.exists(folder) ? Files.walk(folder) : Stream.empty()) {
			s.forEach(p -> System.out.println("[blockflight-test] recordings: " + p));
		} catch (IOException ignored) {
		}
		throw new AssertionError("Replay Mod didn't save a replay in " + folder);
	}

	private static void assertTrue(boolean cond, String msg) {
		if (!cond) throw new AssertionError(msg);
	}
}
