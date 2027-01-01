package net.blockflight.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
//?} else {
/*import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
*///?}
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import com.mojang.blaze3d.platform.InputConstants;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.screen.OsdEditorScreen;
import net.blockflight.client.screen.OsdSettingsScreen;
import net.blockflight.osd.OsdConfig;
import net.blockflight.osd.OsdElement;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.screen.BindingsScreen;
import net.blockflight.client.screen.BlastPowerScreen;
import net.blockflight.client.screen.CalibrationScreen;
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.screen.RatesScreen;
import net.blockflight.client.screen.ServerRulesScreen;
import net.blockflight.client.screen.SettingsScreens;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.session.FpvSession;
import net.blockflight.physics.DroneState;
import net.blockflight.client.session.LostVideo;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.rc.SwitchBinding;
import net.blockflight.rc.SwitchMode;

/**
 * End-to-end smoke test: quick-deploys a drone in a creative world, flies it with simulated sticks,
 * and screenshots the FPV / chase / line-of-sight views and the settings screens.
 * Run with: SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   (26.x, no display needed)
 *  (Replay Mod: add -Preplaymod to run ReplayModGameTest instead)
 *       or: xvfb-run -a ./gradlew :1.21.11:runClientGameTest           (GLFW versions need a virtual X display)
 * Screenshots end up in versions/<mc>/build/run/clientGameTest/screenshots.
 */
public class FpvClientGameTest implements FabricClientGameTest {
	// AETR: roll, pitch, throttle, yaw
	static float[] sticks(float roll, float pitch, float throttle, float yaw) {
		return new float[] {roll, pitch, throttle, yaw};
	}

	private static long latestInputTime(net.minecraft.client.Minecraft mc) {
		try {
			java.lang.reflect.Field f = mc.getFramerateLimitTracker().getClass().getDeclaredField("latestInputTime");
			f.setAccessible(true);
			return f.getLong(mc.getFramerateLimitTracker());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void setLatestInputTime(net.minecraft.client.Minecraft mc, long value) {
		try {
			java.lang.reflect.Field f = mc.getFramerateLimitTracker().getClass().getDeclaredField("latestInputTime");
			f.setAccessible(true);
			f.setLong(mc.getFramerateLimitTracker(), value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		repeatTheSignal();
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("replaymod")) {
			return; // -Preplaymod runs ReplayModGameTest only: Replay Mod would record (and slow down) every world here
		}
		ctx.runOnClient(mc -> {
			JoystickManager js = JoystickManager.get();
			js.poll();
			js.select(js.keyboardDevice());
			js.setTestAxes(sticks(0, 0, -1, 0));
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			OsdStore.get().placement(OsdElement.STICKS).enabled = true;
			OsdStore.get().horizon = OsdConfig.HorizonStyle.DASHED;
			// Calm air keeps the flights (and screenshots) repeatable; wind() turns it on for its own checks.
			ClientConfig.get().wind.enabled = false;
			// This may be an older version than the newest on GitHub: a notice of that would get in the way.
			ClientConfig.get().updateNotice = false;
		});

		if ("update".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY")) || System.getenv("BLOCKFLIGHT_TEST_ONLY") == null) {
			UpdateTest.run(ctx);
			if (System.getenv("BLOCKFLIGHT_TEST_ONLY") != null) return;
		}
		if ("multiplayer".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
			multiplayer(ctx);
			return;
		}
		if ("freecam".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
			try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
				ctx.waitTicks(20);
				FreecamCheckTest.inSingleplayer(ctx, world);
			}
			FreecamCheckTest.onServer(ctx);
			return;
		}

		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("time set day");
			world.getServer().runCommand("gamerule advance_time false");
			world.getServer().runCommand("fill ~3 ~ ~-2 ~6 ~4 ~2 minecraft:stone");
			world.getServer().runOnServer(FpvClientGameTest::noFairPlay);
			ctx.waitTicks(40);
			inWorld = world;
			// BLOCKFLIGHT_TEST_ONLY=mobs / radar / interceptor / views / 0.6 / 0.8 / 0.10 / 0.11 / 0.12 / hitboxes / kamikaze (freecam, update, multiplayer: above): just that part (quicker when working on it).
			// looks: pictures of every drone, item and block, only on request.
			if ("looks".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				Looks.run(ctx, world);
				return;
			}
			if ("kamikaze".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				kamikaze(ctx, world);
				return;
			}
			if ("hitboxes".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				world.getServer().runCommand("give @a blockflight:radio");
				ctx.waitTicks(5);
				hitboxes(ctx, world);
				shootDown(ctx, world);
				return;
			}
			if ("0.6".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				world.getServer().runCommand("give @a blockflight:radio");
				ctx.waitTicks(5);
				zeroSix(ctx, world);
				return;
			}
			if ("0.8".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				zeroEight(ctx, world);
				collider(world);
				return;
			}
			if ("radar".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				radar(ctx, world);
				return;
			}
			if ("views".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				ViewsTest.run(ctx, world);
				return;
			}
			if ("interceptor".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				InterceptorTest.run(ctx, world);
				return;
			}
			if ("0.10".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				zeroTen(ctx, world);
				allRight();
				return;
			}
			if ("0.11".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				zeroEleven(ctx, world);
				allRight();
				return;
			}
			if ("0.12".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				zeroTwelve(ctx, world);
				allRight();
				return;
			}
			if ("mobs".equals(System.getenv("BLOCKFLIGHT_TEST_ONLY"))) {
				world.getServer().runCommand("give @a blockflight:radio");
				ctx.waitTicks(5);
				mobsShootDrones(ctx, world);
				return;
			}

			ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
			//? if >=26.1 {
			ctx.waitFor(mc -> FpvSession.get().active() && mc.gui.screen() == null, 200);
			//?} else {
			/*ctx.waitFor(mc -> FpvSession.get().active() && mc.screen == null, 200);
			*///?}
			ctx.waitTicks(20);
			ctx.takeScreenshot("01-fpv-disarmed");

			// Radio stick movement must count as input, or vanilla's AFK limiter caps the FPS mid-flight.
			ctx.runOnClient(mc -> setLatestInputTime(mc, 0));
			ctx.waitTicks(5);
			assertTrue(ctx.computeOnClient(FpvClientGameTest::latestInputTime) == 0, "resting sticks are not input");
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0.5f, 0, -1, 0)));
			ctx.waitTicks(2);
			assertTrue(ctx.computeOnClient(FpvClientGameTest::latestInputTime) > 0, "moving a stick should count as input");
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
			ctx.waitTicks(2);

			// Arm (keyboard toggle) with throttle low, then climb.
			ctx.getInput().pressKey(Bindings.key(Action.ARM));
			ctx.waitTicks(2);
			assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "drone should arm with throttle low");
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.3f, 0)));
			ctx.waitTicks(30);
			double y0 = ctx.computeOnClient(mc -> FpvSession.get().state().pos.y);
			ctx.waitTicks(20);
			double y1 = ctx.computeOnClient(mc -> FpvSession.get().state().pos.y);
			System.out.println("[blockflight-test] climb " + y0 + " -> " + y1);
			ctx.takeScreenshot("02-fpv-climbing");

			// Roll right briefly: the horizon on screen must tilt.
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0.35f, 0, 0.1f, 0)));
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.1f, 0)));
			double rightY = ctx.computeOnClient(mc -> FpvSession.get().state().rot.transform(new org.joml.Vector3d(1, 0, 0)).y);
			System.out.println("[blockflight-test] right-vector y after roll: " + rightY);
			ctx.takeScreenshot("03-fpv-rolled");

			recording(ctx);

			ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
			ctx.waitTicks(5);
			ctx.takeScreenshot("04-chase-view");
			ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
			ctx.waitTicks(5);
			ctx.takeScreenshot("05-line-of-sight");
			ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));

			// Reset back to the launch point (disarms).
			ctx.getInput().pressKey(Bindings.key(Action.RESET));
			ctx.waitTicks(3);
			DroneState s = ctx.computeOnClient(mc -> FpvSession.get().state());
			assertTrue(!s.armed, "reset must disarm");
			ctx.waitTicks(10);
			recordingNv12(ctx);

			ctx.setScreen(() -> new FpvMenuScreen(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("06-menu");
			ctx.setScreen(() -> new CalibrationScreen(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("07-calibration");
			ctx.setScreen(() -> new BindingsScreen(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("08-bindings");
			ctx.setScreen(() -> new RatesScreen(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("09-rates");
			ctx.setScreen(() -> SettingsScreens.physics(null));
			ctx.waitTicks(3);
			ctx.takeScreenshot("10-physics");
			ctx.setScreen(() -> null);

			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 40);
			ctx.waitTicks(5);
			ctx.takeScreenshot("11-pilot-view-after-exit");

			part(ctx, "freecam", () -> freecam(ctx, world));
			part(ctx, "freecam check", () -> FreecamCheckTest.inSingleplayer(ctx, world));
			part(ctx, "signal settings", () -> signalSettings(ctx));
			part(ctx, "fading OSD", () -> fadingOsd(ctx));
			part(ctx, "OSD editor", () -> osdEditor(ctx));
			part(ctx, "switch modes", () -> switchModes(ctx));
			part(ctx, "vision", () -> vision(ctx, world));
			part(ctx, "kamikaze", () -> kamikaze(ctx, world));
			part(ctx, "creative warhead", () -> creativeWarhead(ctx, world));
			part(ctx, "0.6", () -> zeroSix(ctx, world));
			part(ctx, "crash after goggles off", () -> crashAfterGogglesOff(ctx, world));
			part(ctx, "flipped on the ground", () -> flippedOnTheGround(ctx, world));
			part(ctx, "shoot down", () -> shootDown(ctx, world));
			part(ctx, "mobs", () -> mobsShootDrones(ctx, world));
			part(ctx, "0.4", () -> zeroFour(ctx, world));
			part(ctx, "survival", () -> survival(ctx, world));
			part(ctx, "resting drone falls", () -> restingDroneFalls(ctx, world));
			part(ctx, "0.8", () -> zeroEight(ctx, world));
			part(ctx, "hitboxes", () -> hitboxes(ctx, world));
			part(ctx, "collider", () -> collider(world));
			part(ctx, "views", () -> ViewsTest.run(ctx, world));
			zeroTen(ctx, world);
			zeroEleven(ctx, world);
			zeroTwelve(ctx, world);
		}
		inWorld = null;

		part(ctx, "multiplayer", () -> multiplayer(ctx));
		part(ctx, "freecam check on a server", () -> FreecamCheckTest.onServer(ctx));
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(null));
		allRight();
	}

	/** What was wrong so far, part by part. */
	private final java.util.List<String> wrong = new java.util.ArrayList<>();

	/** Runs one part of the test. If something in it is wrong, the others still run, so that one run shows everything; the whole test then fails at its end. */
	private void part(ClientGameTestContext ctx, String name, Runnable test) {
		for (String skip : System.getenv().getOrDefault("BLOCKFLIGHT_SKIP", "").split(",")) {
			if (name.equals(skip) || name.startsWith(skip + " ") && !skip.isEmpty()) return; // that one runs beside this
		}
		long t0 = System.nanoTime();
		Settings before = Settings.now(ctx);
		try {
			test.run();
			System.out.printf(java.util.Locale.ROOT, "[blockflight-test] part %s: passed in %.0f s%n", name, (System.nanoTime() - t0) / 1e9);
		} catch (RuntimeException | AssertionError e) {
			wrong.add(name + ": " + e.getMessage());
			System.out.println("[blockflight-test] part " + name + ": WRONG: " + e);
			e.printStackTrace();
			// The next one starts as usual: no screen, no goggles, sticks at rest, and nothing of what this one has set.
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
			ctx.setScreen(() -> null);
			if (ctx.computeOnClient(mc -> FpvSession.get().active())) exitGoggles(ctx);
			before.putBack(ctx, inWorld);
		}
	}

	/** The world that the parts of the test run in, while it's open. */
	private @org.jspecify.annotations.Nullable TestSingleplayerContext inWorld;

	/** The player's settings and the server's rules. Each part puts back what it has changed, but only at its end: one that fails would make others fail that have nothing to do with it. */
	private record Settings(String client, String osd, String server) {
		static Settings now(ClientGameTestContext ctx) {
			return ctx.computeOnClient(mc -> {
				ClientConfig.save();
				OsdStore.save();
				try {
					java.nio.file.Path dir = net.blockflight.config.Json.dir();
					return new Settings(java.nio.file.Files.readString(dir.resolve("client.json")), java.nio.file.Files.readString(dir.resolve("osd.json")),
						net.blockflight.config.ServerConfig.get().toJson());
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			});
		}

		void putBack(ClientGameTestContext ctx, @org.jspecify.annotations.Nullable TestSingleplayerContext world) {
			ctx.runOnClient(mc -> {
				try {
					java.nio.file.Path dir = net.blockflight.config.Json.dir();
					java.nio.file.Files.writeString(dir.resolve("client.json"), client);
					java.nio.file.Files.writeString(dir.resolve("osd.json"), osd);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				ClientConfig.load(); // both
			});
			if (world == null) return;
			world.getServer().runOnServer(srv -> {
				net.blockflight.config.ServerConfig.replaceAndSave(server);
				net.blockflight.server.PilotSessions.rulesChanged(srv);
				java.util.List<net.minecraft.world.entity.Mob> mobs = new java.util.ArrayList<>();
				srv.overworld().getAllEntities().forEach(e -> {
					if (e instanceof net.minecraft.world.entity.Mob m) mobs.add(m);
				});
				mobs.forEach(net.minecraft.world.entity.Entity::discard);
			});
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("time set day");
			ctx.waitTicks(5);
		}
	}

	private void allRight() {
		assertTrue(wrong.isEmpty(), wrong.size() + " parts of the test failed: " + String.join(" | ", wrong));
	}

	/** The pilots' own settings count (the rule is on by default): most of the test is about those, and flies in calm air. */
	static void noFairPlay(net.minecraft.server.MinecraftServer srv) {
		net.blockflight.config.ServerConfig.get().fairPlay = false;
		net.blockflight.server.PilotSessions.rulesChanged(srv);
	}

	/** What's new in 0.10.0. BLOCKFLIGHT_PARTS=fixes,nets picks some of it. */
	private void zeroTen(ClientGameTestContext ctx, TestSingleplayerContext world) {
		java.util.Map<String, Runnable> parts = new java.util.LinkedHashMap<>();
		parts.put("fixes", () -> FixesTest.run(ctx, world));
		parts.put("pilot", () -> PilotTest.run(ctx, world));
		parts.put("motors", () -> MotorTest.run(ctx, world));
		parts.put("nets", () -> NetTest.run(ctx, world));
		parts.put("fiber", () -> FiberTest.run(ctx, world));
		parts.put("film", () -> FilmSoundTest.run(ctx, world));
		chosen(ctx, "0.10", parts);
	}

	/** What's new in 0.11.0. BLOCKFLIGHT_PARTS=import picks some of it. */
	private void zeroEleven(ClientGameTestContext ctx, TestSingleplayerContext world) {
		java.util.Map<String, Runnable> parts = new java.util.LinkedHashMap<>();
		parts.put("import", () -> ImportTest.run(ctx, world));
		parts.put("finder", () -> FinderTest.run(ctx, world));
		parts.put("fiber", () -> FiberLineTest.run(ctx, world));
		parts.put("crews", () -> CrewTest.run(ctx, world));
		parts.put("villager", () -> VillagerPilotTest.run(ctx, world));
		parts.put("lists", () -> Screens.scrolling(ctx));
		parts.put("far", () -> FarFlightTest.run(ctx, world));
		parts.put("parked", () -> ParkedTest.run(ctx, world));
		parts.put("mouse", () -> MouseTest.run(ctx, world));
		chosen(ctx, "0.11", parts);
	}

	/** What's new in 0.12.0. BLOCKFLIGHT_PARTS=round picks some of it. */
	private void zeroTwelve(ClientGameTestContext ctx, TestSingleplayerContext world) {
		java.util.Map<String, Runnable> parts = new java.util.LinkedHashMap<>();
		parts.put("round", () -> RoundTest.run(ctx, world));
		parts.put("scout", () -> ScoutTest.run(ctx, world));
		chosen(ctx, "0.12", parts);
	}

	private void chosen(ClientGameTestContext ctx, String version, java.util.Map<String, Runnable> parts) {
		String chosen = System.getenv("BLOCKFLIGHT_PARTS");
		parts.forEach((name, test) -> {
			if (chosen == null || java.util.List.of(chosen.split(",")).contains(name)) part(ctx, version + " " + name, test);
		});
	}

	/** Hold / Toggle for a radio binding. A 5th axis on the keyboard radio stands in for a 2-position switch. */
	private void switchModes(ClientGameTestContext ctx) {
		ctx.setScreen(() -> null);
		ctx.runOnClient(mc -> {
			JoystickManager.get().profile().bindings.put(Action.ANGLE_MODE.name(), SwitchBinding.axis(4, 0.33, 1.01));
			Bindings.setRadioMode(Action.ANGLE_MODE, SwitchMode.TOGGLE);
		});
		flipSwitch(ctx, -1);
		assertTrue(!angleOn(ctx), "toggle: starts off");
		flipSwitch(ctx, 1);
		assertTrue(angleOn(ctx), "toggle: first flip turns it on");
		flipSwitch(ctx, -1);
		assertTrue(angleOn(ctx), "toggle: switching back must not turn it off");

		ctx.setScreen(() -> new BindingsScreen(null));
		ctx.waitTicks(2);
		flipSwitch(ctx, 1);
		ctx.takeScreenshot("08b-bindings-modes");
		flipSwitch(ctx, -1);
		ctx.setScreen(() -> null);
		ctx.waitTicks(2);
		assertTrue(angleOn(ctx), "toggle: flips while a screen is open are ignored");

		flipSwitch(ctx, 1);
		assertTrue(!angleOn(ctx), "toggle: second flip turns it off");
		flipSwitch(ctx, -1);
		assertTrue(!angleOn(ctx), "toggle: stays off");

		ctx.runOnClient(mc -> Bindings.setRadioMode(Action.ANGLE_MODE, SwitchMode.HOLD));
		flipSwitch(ctx, 1);
		assertTrue(angleOn(ctx), "hold: on while the switch is in position");
		flipSwitch(ctx, -1);
		assertTrue(!angleOn(ctx), "hold: off when switched back");

		ctx.runOnClient(mc -> {
			JoystickManager.get().profile().bindings.remove(Action.ANGLE_MODE.name());
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		assertTrue(ctx.computeOnClient(mc -> ClientConfig.get().radioModes.isEmpty()), "default modes are not stored");
		ctx.waitTicks(2);
	}

	private static void flipSwitch(ClientGameTestContext ctx, float value) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(new float[] {0, 0, -1, 0, value}));
		ctx.waitTicks(3);
	}

	private static boolean angleOn(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> Bindings.isOn(Action.ANGLE_MODE));
	}

	/**
	 * DVR: records ~3 s clean and ~2 s with OSD while flying (no ffmpeg on the test machine, so AUTO falls
	 * back to the built-in MOV), checks the files and saves a frame of each as a JPEG next to the screenshots.
	 */
	private void recording(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.AUTO;
			r.resolution = ClientConfig.Recording.Resolution.P720;
			r.fps = 30;
			r.recordOsd = false;
			r.autoRecordWhenArmed = false;
		});
		java.nio.file.Path clean = recordFor(ctx, 60);
		checkVideo(ctx, clean, "17-dvr-clean-frame.jpg");

		ctx.runOnClient(mc -> ClientConfig.get().recording.recordOsd = true);
		java.nio.file.Path osd = recordFor(ctx, 40);
		checkVideo(ctx, osd, "18-dvr-osd-frame.jpg");
		ctx.runOnClient(mc -> ClientConfig.get().recording.recordOsd = false);

		ctx.setScreen(() -> SettingsScreens.recording(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("19-recording-settings");
		ctx.setScreen(() -> null);
	}

	private java.nio.file.Path recordFor(ClientGameTestContext ctx, int ticks) {
		java.nio.file.Path before = ctx.computeOnClient(mc -> Recorder.get().lastSaved());
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> Recorder.get().isRecording(), 40);
		ctx.waitTicks(ticks / 2);
		ctx.takeScreenshot("dvr-recording-" + ticks);
		ctx.waitTicks(ticks - ticks / 2);
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> {
			java.nio.file.Path p = Recorder.get().lastSaved();
			return p != null && !p.equals(before);
		}, 400);
		return ctx.computeOnClient(mc -> Recorder.get().lastSaved());
	}

	/** The stand-in "ffmpeg": saves the pictures it's given, and its arguments beside them. Null without a POSIX shell. */
	static java.nio.file.@org.jspecify.annotations.Nullable Path standInFfmpeg(ClientGameTestContext ctx) {
		if (java.io.File.separatorChar != '/') {
			System.out.println("[blockflight-test] skipping the checks of recorded pictures (no /bin/sh)");
			return null;
		}
		java.nio.file.Path script = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("fake-ffmpeg.sh"));
		try {
			java.nio.file.Files.writeString(script, String.join("\n",
				"#!/bin/sh",
				"for a in \"$@\"; do last=\"$a\"; done",
				"case \"$*\" in",
				"  *-version*) echo 'ffmpeg version 0.0-blockflight-test'; exit 0 ;;",
				"  *-encoders*) exit 0 ;;",
				"  *'-c:v copy'*) [ -f \"$(dirname \"$last\")/no_joining\" ] && exit 1; cp \"$7\" \"$5.joined.wav\"; mv \"$5\" \"$last\"; exit 0 ;;", // the sound goes in (these raw pictures are up to half a gigabyte: copying them has taken 22 seconds)
				"esac",
				"printf '%s\\n' \"$@\" > \"$last.args\"",
				"[ -f \"$(dirname \"$last\")/slow_${last##*_}\" ] && sleep 4", // an encoder that falls behind, e.g. slow_chase.mp4
				"exec cat > \"$last\"",
				""));
			java.nio.file.Files.setPosixFilePermissions(script, java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		return script;
	}

	/**
	 * MP4 path with frames converted to NV12 on the GPU. A stand-in "ffmpeg" (a shell script) answers the version
	 * probe and saves the piped frames, which are decoded here and compared with a screenshot of the same (still) view:
	 * catches a flipped picture, swapped U/V or a wrong color matrix. Needs a POSIX shell.
	 */
	private void recordingNv12(ClientGameTestContext ctx) {
		java.nio.file.Path script = standInFfmpeg(ctx);
		if (script == null) {
			return;
		}
		ctx.runOnClient(mc -> {
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.MP4_FFMPEG;
			r.ffmpegPath = script.toString();
			r.resolution = ClientConfig.Recording.Resolution.P720;
			r.fps = 30;
			r.recordOsd = true; // like the screenshot
			r.autoRecordWhenArmed = false;
		});
		java.nio.file.Path before = ctx.computeOnClient(mc -> Recorder.get().lastSaved());
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> Recorder.get().isRecording(), 200);
		ctx.waitTicks(20);
		java.nio.file.Path reference = ctx.takeScreenshot("12-nv12-reference");
		ctx.waitTicks(20);
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> {
			java.nio.file.Path p = Recorder.get().lastSaved();
			return p != null && !p.equals(before);
		}, 400);
		java.nio.file.Path file = ctx.computeOnClient(mc -> Recorder.get().lastSaved());
		ctx.runOnClient(mc -> {
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.AUTO;
			r.ffmpegPath = "";
			r.recordOsd = false;
		});
		try {
			java.util.List<String> args = java.nio.file.Files.readAllLines(java.nio.file.Path.of(file + ".args"));
			System.out.println("[blockflight-test] ffmpeg args: " + String.join(" ", args));
			assertTrue(args.get(args.indexOf("-pix_fmt") + 1).equals("nv12"), "ffmpeg should get NV12: " + args);
			assertTrue(args.contains("bt709"), "NV12 input should be tagged BT.709: " + args);
			String[] size = args.get(args.indexOf("-video_size") + 1).split("x");
			int w = Integer.parseInt(size[0]);
			int h = Integer.parseInt(size[1]);
			assertTrue(h == 720 && w % 8 == 0, "unexpected video size " + w + "x" + h);
			byte[] raw = java.nio.file.Files.readAllBytes(file);
			int frameBytes = w * h * 3 / 2;
			int frames = raw.length / frameBytes;
			System.out.println("[blockflight-test] NV12 stream: " + raw.length + " bytes = " + frames + " frames of " + w + "x" + h);
			assertTrue(raw.length % frameBytes == 0 && frames >= 20, "expected whole NV12 frames, got " + raw.length + " bytes");

			java.awt.image.BufferedImage frame = decodeNv12(raw, (frames / 2) * frameBytes, w, h);
			java.nio.file.Path out = reference.resolveSibling("12b-dvr-nv12-frame.png");
			javax.imageio.ImageIO.write(frame, "png", out.toFile());
			java.awt.image.BufferedImage ref = javax.imageio.ImageIO.read(reference.toFile());
			double diff = meanBlockDifference(frame, ref, false);
			double flipped = meanBlockDifference(frame, ref, true);
			System.out.printf(java.util.Locale.ROOT, "[blockflight-test] NV12 frame vs screenshot: %.1f (upside down: %.1f)%n", diff, flipped);
			assertTrue(diff < 12, "the recorded frame should look like the screenshot, mean difference " + diff);
			assertTrue(flipped > diff * 2, "the frame should be the right way up");
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/** NV12, BT.709 limited range -> RGB. */
	static java.awt.image.BufferedImage decodeNv12(byte[] b, int offset, int w, int h) {
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
		int uv = offset + w * h;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				double luma = ((b[offset + y * w + x] & 0xFF) - 16) / 219.0;
				int c = uv + (y / 2) * w + (x & ~1);
				double cb = ((b[c] & 0xFF) - 128) / 224.0;
				double cr = ((b[c + 1] & 0xFF) - 128) / 224.0;
				int r = clamp255(luma + 1.5748 * cr);
				int g = clamp255(luma - 0.18732 * cb - 0.46812 * cr);
				int bl = clamp255(luma + 1.8556 * cb);
				img.setRGB(x, y, (r << 16) | (g << 8) | bl);
			}
		}
		return img;
	}

	private static int clamp255(double v) {
		return (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
	}

	/** Mean absolute difference (0..255) of the two pictures' 16x9 block averages, optionally with b upside down. */
	static double meanBlockDifference(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b, boolean flipB) {
		double[] ma = blockMeans(a, false);
		double[] mb = blockMeans(b, flipB);
		double sum = 0;
		for (int i = 0; i < ma.length; i++) sum += Math.abs(ma[i] - mb[i]);
		return sum / ma.length;
	}

	private static double[] blockMeans(java.awt.image.BufferedImage img, boolean flip) {
		int bw = 16;
		int bh = 9;
		double[] out = new double[bw * bh * 3];
		int[] count = new int[bw * bh];
		for (int y = 0; y < img.getHeight(); y++) {
			int by = Math.min(bh - 1, (flip ? img.getHeight() - 1 - y : y) * bh / img.getHeight());
			for (int x = 0; x < img.getWidth(); x++) {
				int bx = Math.min(bw - 1, x * bw / img.getWidth());
				int rgb = img.getRGB(x, y);
				int i = by * bw + bx;
				out[i * 3] += (rgb >> 16) & 0xFF;
				out[i * 3 + 1] += (rgb >> 8) & 0xFF;
				out[i * 3 + 2] += rgb & 0xFF;
				count[i]++;
			}
		}
		for (int i = 0; i < count.length; i++) {
			for (int c = 0; c < 3; c++) out[i * 3 + c] /= Math.max(1, count[i]);
		}
		return out;
	}

	/** Parses the .mov index (just enough to find the samples) and saves the middle frame. */
	private static void checkVideo(ClientGameTestContext ctx, java.nio.file.Path file, String frameName) {
		try {
			byte[] b = java.nio.file.Files.readAllBytes(file);
			java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(b);
			int p = 0;
			int moov = -1;
			while (p + 8 <= b.length) {
				long size = Integer.toUnsignedLong(bb.getInt(p));
				String type = new String(b, p + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
				if (size == 1) size = bb.getLong(p + 8);
				if (type.equals("moov")) moov = p;
				p += (int) size;
			}
			assertTrue(moov > 0 && p == b.length, "video must end with a complete moov box: " + file);
			String tail = new String(b, moov, b.length - moov, java.nio.charset.StandardCharsets.ISO_8859_1);
			int stsz = moov + tail.indexOf("stsz") + 4;
			int co64 = moov + tail.indexOf("co64") + 4;
			int mdhd = moov + tail.indexOf("mdhd") + 4;
			int count = bb.getInt(stsz + 8);
			int timescale = bb.getInt(mdhd + 12);
			long duration = Integer.toUnsignedLong(bb.getInt(mdhd + 16));
			System.out.println("[blockflight-test] video " + file.getFileName() + ": " + b.length + " bytes, " + count + " frames, "
				+ duration + "/" + timescale + " s");
			assertTrue(count >= 5, "video should have frames, got " + count);
			assertTrue(timescale == 30 && duration >= 30, "video should be ~2 s at 30 fps, got " + duration + "/" + timescale);
			int mid = count / 2;
			int size = bb.getInt(stsz + 12 + mid * 4);
			long offset = bb.getLong(co64 + 8 + mid * 8);
			java.nio.file.Path out = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("screenshots").resolve(frameName));
			java.nio.file.Files.createDirectories(out.getParent());
			java.nio.file.Files.write(out, java.util.Arrays.copyOfRange(b, (int) offset, (int) offset + size));
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/** Freecam: a client-only rig, nothing on the server; collide vs ghost. */
	private void freecam(ClientGameTestContext ctx, TestSingleplayerContext world) {
		int serverDronesBefore = world.getServer().computeOnServer(FpvClientGameTest::droneCount);
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM;
			ClientConfig.get().freecamGhost = false;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 40);
		int rigId = ctx.computeOnClient(mc -> FpvSession.get().drone().getId());
		assertTrue(rigId < 0, "freecam rig must be client-only (negative id), got " + rigId);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind() == FpvSession.Kind.FREECAM), "kind should be FREECAM");
		ctx.waitTicks(40);
		int serverDrones = world.getServer().computeOnServer(FpvClientGameTest::droneCount);
		assertTrue(serverDrones == serverDronesBefore, "freecam must not create a server entity");
		double restY = ctx.computeOnClient(mc -> FpvSession.get().state().pos.y);
		System.out.println("[blockflight-test] freecam (collide) rests at y=" + restY);
		assertTrue(restY > -60.5, "colliding freecam should land on the ground");

		// Custom-looking OSD for the screenshot.
		ctx.runOnClient(mc -> {
			OsdConfig o = OsdStore.get();
			o.color = OsdConfig.ColorPreset.GREEN.rgb;
			o.textStyle = OsdConfig.TextStyle.OUTLINE;
			o.horizon = OsdConfig.HorizonStyle.LADDER;
			o.horizonSidebars = true;
			o.crosshair = OsdConfig.CrosshairStyle.CIRCLE;
			o.placement(OsdElement.VERTICAL_SPEED).enabled = true;
		});
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, -0.15f, 0.1f, 0.2f)));
		ctx.waitTicks(30);
		ctx.takeScreenshot("14-freecam-custom-osd");

		// Ghost: disarm and park, then arm at idle and sink through the ground.
		ctx.runOnClient(mc -> {
			ClientConfig.get().freecamGhost = true;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.ARM)); // off
		ctx.waitTicks(2);
		ctx.getInput().pressKey(Bindings.key(Action.ARM)); // on, throttle idle
		ctx.waitTicks(60);
		double ghostY = ctx.computeOnClient(mc -> FpvSession.get().state().pos.y);
		System.out.println("[blockflight-test] freecam (ghost) after sinking y=" + ghostY);
		assertTrue(ghostY < -62, "ghost freecam should pass through the ground");

		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		assertTrue(ctx.computeOnClient(mc -> mc.level.getEntity(rigId) == null), "rig must be removed on exit");
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().freecamGhost = false;
			OsdStore.get().placement(OsdElement.VERTICAL_SPEED).enabled = false;
		});
	}

	/**
	 * Freecam + "stop at edge": flying past the range limit keeps the drone armed, inside range, LQ 100, even with
	 * signal loss at 100% (Freecam has no static). Switched to "failsafe", crossing the limit still cuts the link.
	 */
	private void signalSettings(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM;
			ClientConfig.get().signalLoss = 1;
			ClientConfig.get().rangeEdge = ClientConfig.RangeEdge.WALL;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 40);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		// Acro: a short pitch input tilts the nose ~40 degrees, then centered sticks hold that attitude.
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0.6f, 0.4f, 0)));
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.5f, 0)));
		ctx.waitTicks(200);
		double[] r = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().signal().distance(), FpvSession.get().signal().range(),
			FpvSession.get().signal().signal(), FpvSession.get().state().armed ? 1 : 0});
		System.out.println("[blockflight-test] wall: distance " + r[0] + " / range " + r[1] + ", signal " + r[2] + ", armed " + r[3]);
		assertTrue(r[0] <= r[1], "stop-at-edge must keep the drone inside range");
		assertTrue(r[0] > r[1] - 6, "the drone should have reached the edge");
		assertTrue(r[2] > 0.99, "Freecam should keep a perfect link at the edge");
		assertTrue(r[3] == 1, "no failsafe with stop-at-edge");
		// Still pushing outward: with "failsafe" the rig crosses the limit and the link is cut.
		ctx.runOnClient(mc -> ClientConfig.get().rangeEdge = ClientConfig.RangeEdge.FAILSAFE);
		ctx.waitFor(mc -> FpvSession.get().linkLost(), 100);
		System.out.println("[blockflight-test] freecam past the edge with failsafe: link lost");
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().signalLoss = 1;
			ClientConfig.get().rangeEdge = ClientConfig.RangeEdge.FAILSAFE;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
	}

	/** The video fading with distance: the snow covers the OSD too, more and more (screenshots at half and at 90 % static). */
	private void fadingOsd(ClientGameTestContext ctx) {
		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitFor(mc -> FpvSession.get().active() && FpvSession.get().kind() == FpvSession.Kind.ENTITY, 100);
		for (int percent : new int[] {50, 90}) {
			for (int i = 0; i < 25; i++) {
				ctx.runOnClient(mc -> {
					FpvSession fpv = FpvSession.get();
					var vtx = fpv.drone().effectiveVtx();
					int range = fpv.signal().range();
					double distance = 0;
					while (distance < range && vtx.edgeLoss(distance, range) < percent / 100.0) distance += 0.1;
					// High enough for a clear line to the pilot, looking back at them.
					fpv.state().resetAt(mc.player.getX(), mc.player.getEyeY() + 15, mc.player.getZ() + distance, 180);
				});
				ctx.waitTick();
			}
			double level = ctx.computeOnClient(mc -> FpvSession.get().signal().staticLevel());
			System.out.println("[blockflight-test] fading OSD: wanted " + percent + " % static, got " + level);
			assertTrue(Math.abs(level - percent / 100.0) < 0.1 && !ctx.computeOnClient(mc -> FpvSession.get().linkLost()), "static level " + level);
			ctx.takeScreenshot("05c-osd-static-" + percent);
		}
		// Back to the launch point, so the next quick deploy recalls it from nearby.
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(20);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
	}

	/** Drags the timer in the layout editor and checks the saved placement moved. */
	private void osdEditor(ClientGameTestContext ctx) {
		ctx.setScreen(() -> new OsdEditorScreen(null));
		ctx.waitTicks(3);
		double beforeX = ctx.computeOnClient(mc -> OsdStore.get().placement(OsdElement.TIMER).x);
		double beforeY = ctx.computeOnClient(mc -> OsdStore.get().placement(OsdElement.TIMER).y);
		double[] center = ctx.computeOnClient(mc -> {
			//? if >=26.1 {
			OsdEditorScreen screen = (OsdEditorScreen) mc.gui.screen();
			//?} else {
			/*OsdEditorScreen screen = (OsdEditorScreen) mc.screen;
			*///?}
			var b = screen.boxOf(OsdElement.TIMER);
			double scale = mc.getWindow().getGuiScale();
			return new double[] {(b.x0() + b.x1()) / 2.0 * scale, (b.y0() + b.y1()) / 2.0 * scale};
		});
		ctx.getInput().setCursorPos(center[0], center[1]);
		ctx.waitTick();
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTick();
		for (int i = 0; i < 10; i++) {
			ctx.getInput().moveCursor(-30, -20);
			ctx.waitTick();
		}
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTick();
		double afterX = ctx.computeOnClient(mc -> OsdStore.get().placement(OsdElement.TIMER).x);
		double afterY = ctx.computeOnClient(mc -> OsdStore.get().placement(OsdElement.TIMER).y);
		System.out.println("[blockflight-test] editor drag TIMER (" + beforeX + "," + beforeY + ") -> (" + afterX + "," + afterY + ")");
		assertTrue(afterX < beforeX - 0.1 && afterY < beforeY - 0.05, "dragging should move the element");
		ctx.takeScreenshot("15-osd-editor");
		ctx.setScreen(() -> new OsdSettingsScreen(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("16-osd-settings");
		ctx.setScreen(() -> null);
		ctx.runOnClient(mc -> {
			OsdStore.get().resetLayout();
			OsdStore.save();
		});
	}

	private static int droneCount(net.minecraft.server.MinecraftServer s) {
		int n = 0;
		for (var level : s.getAllLevels()) {
			for (var e : level.getAllEntities()) {
				if (e instanceof net.blockflight.entity.DroneEntity) n++;
			}
		}
		return n;
	}

	/**
	 * Vision. Full bright (client-only gamma 100) lights up a pitch-dark room on screen. The flashlight (server) puts light
	 * blocks where the camera looks: they follow it round and down, one at a time, get out of the way of explosions, and go
	 * away when it's switched off or the pilot leaves. Freecam never gets one.
	 */
	private void vision(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		// A closed stone room around the pilot, at midnight: pitch dark inside.
		world.getServer().runCommand("time set midnight");
		world.getServer().runCommand(fill(base.offset(-4, -1, -4), base.offset(4, 4, 4), "minecraft:stone hollow"));
		ctx.runOnClient(mc -> {
			ClientConfig.get().vision = ClientConfig.Vision.NORMAL;
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		ctx.waitTicks(10);
		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitFor(mc -> FpvSession.get().active(), 100);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind() == FpvSession.Kind.ENTITY), "vision test flies the drone entity");
		ctx.waitTicks(20);
		java.nio.file.Path dark = ctx.takeScreenshot("28-vision-normal-dark");

		// Full bright.
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.FULL_BRIGHT);
		ctx.waitTicks(5);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().fullBright()), "full bright should be on in FPV");
		java.nio.file.Path bright = ctx.takeScreenshot("29-vision-full-bright");
		double darkLuma = meanLuma(dark);
		double brightLuma = meanLuma(bright);
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] vision luma: normal %.1f, full bright %.1f%n", darkLuma, brightLuma);
		assertTrue(brightLuma > darkLuma + 40, "full bright should light up the dark room: " + darkLuma + " -> " + brightLuma);
		assertTrue(world.getServer().computeOnServer(srv -> countLights(srv, base)) == 0, "full bright must not place light blocks");
		// Line of sight is the pilot's own eyes: not the drone's vision.
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.LINE_OF_SIGHT);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().fullBright()), "full bright is for the drone's camera, not line of sight");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);

		// Flashlight: the spot on whatever the camera looks at, no light at the drone itself.
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.DRONE_LIGHT);
		waitForServer(ctx, world, srv -> lightOf(srv, id) != null, 40, "the flashlight should come on");
		ctx.waitTicks(10);
		String problem = world.getServer().computeOnServer(srv -> checkBeam(srv, id, base));
		assertTrue(problem == null, String.valueOf(problem));
		double litLuma = meanLuma(ctx.takeScreenshot("30-vision-flashlight"));
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] vision luma: flashlight %.1f%n", litLuma);
		assertTrue(litLuma > darkLuma + 20, "the flashlight should light up what's ahead: " + darkLuma + " -> " + litLuma);

		// Turn round: the spot goes to the other side.
		double[] before = spotFromDrone(world, id);
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.resetAt(st.pos.x, st.pos.y, st.pos.z, st.yawDegrees() + 180);
		});
		ctx.waitTicks(10);
		problem = world.getServer().computeOnServer(srv -> checkBeam(srv, id, base));
		assertTrue(problem == null, "after turning round: " + problem);
		double[] after = spotFromDrone(world, id);
		System.out.println("[blockflight-test] flashlight spot from the drone: " + java.util.Arrays.toString(before) + ", turned round "
			+ java.util.Arrays.toString(after));
		assertTrue(before[0] * after[0] + before[2] * after[2] < 0, "the spot should follow the camera to the other side");

		// Something explodes right in the spot: the light block is out of the way (it would smother the blast), and back after.
		int[] smothered = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			net.minecraft.core.BlockPos spot = lightOf(srv, id);
			int stone = countRoom(srv, base);
			level.explode(null, spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5, 2.5F, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
			return new int[] {stone - countRoom(srv, base), countLights(srv, base)};
		});
		System.out.println("[blockflight-test] explosion in the flashlight's spot: " + smothered[0] + " blocks broken, " + smothered[1] + " lights in it");
		assertTrue(smothered[0] > 0, "an explosion in the spot should break blocks");
		waitForServer(ctx, world, srv -> lightOf(srv, id) != null, 10, "the flashlight should come back after an explosion");
		world.getServer().runCommand(fill(base.offset(-4, -1, -4), base.offset(4, 4, 4), "minecraft:stone outline"));
		world.getServer().runCommand("kill @e[type=item]");

		// The down camera takes the light with it: straight down.
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.resetAt(st.pos.x, base.getY() + 3, st.pos.z, st.yawDegrees());
		});
		ctx.waitTicks(20);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().cameraDown()), "the down camera should be on");
		double[] down = spotFromDrone(world, id);
		assertTrue(Math.abs(down[0]) < 1 && Math.abs(down[2]) < 1 && down[1] < 1, "the spot should be under the drone: " + java.util.Arrays.toString(down));
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));

		// Spinning as fast as it goes: never more than one light moved per server tick.
		java.util.Set<net.minecraft.core.BlockPos> last = new java.util.HashSet<>();
		int lastTick = 0;
		int moved = 0;
		int ticks = 0;
		for (int i = 0; i < 60; i++) {
			ctx.runOnClient(mc -> {
				DroneState st = FpvSession.get().state();
				st.resetAt(st.pos.x, base.getY() + 1.5, st.pos.z, st.yawDegrees() + 50);
			});
			ctx.waitTick();
			java.util.List<net.minecraft.core.BlockPos> now = new java.util.ArrayList<>();
			int tick = world.getServer().computeOnServer(srv -> {
				now.addAll(((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).lights());
				return srv.getTickCount();
			});
			int fresh = 0;
			for (net.minecraft.core.BlockPos pos : now) {
				if (!last.contains(pos)) fresh++;
			}
			if (i > 0) {
				assertTrue(fresh <= tick - lastTick, fresh + " lights moved in " + (tick - lastTick) + " ticks");
				moved += fresh;
				ticks += tick - lastTick;
			}
			last = new java.util.HashSet<>(now);
			lastTick = tick;
		}
		System.out.println("[blockflight-test] flashlight while spinning: " + moved + " lights moved in " + ticks + " ticks");
		ctx.waitTicks(40); // falls back down
		problem = world.getServer().computeOnServer(srv -> checkBeam(srv, id, base));
		assertTrue(problem == null, "after landing: " + problem);
		// Sitting still, nothing moves.
		var still = world.getServer().computeOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).lights());
		ctx.waitTicks(20);
		assertTrue(still.equals(world.getServer().computeOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).lights())),
			"a resting drone's lights stay where they are");

		// Switching it off takes the light away; switching it on again brings it back.
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.NORMAL);
		waitForServer(ctx, world, srv -> lightOf(srv, id) == null && countLights(srv, base) == 0, 10, "switching the light off should remove it");
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.DRONE_LIGHT);
		waitForServer(ctx, world, srv -> lightOf(srv, id) != null, 10, "the flashlight should come back");

		// Taking the goggles off takes it away too.
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		waitForServer(ctx, world, srv -> lightOf(srv, id) == null && countLights(srv, base) == 0, 10, "leaving the goggles should remove the light");

		// Freecam never talks to the server: no light, even with the flashlight selected.
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 40);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind() == FpvSession.Kind.FREECAM), "should fly freecam");
		ctx.waitTicks(10);
		assertTrue(world.getServer().computeOnServer(srv -> countLights(srv, base)) == 0, "freecam must not place a light");
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);

		ctx.runOnClient(mc -> {
			ClientConfig.get().vision = ClientConfig.Vision.NORMAL;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
		});
		world.getServer().runCommand(fill(base.offset(-4, 0, -4), base.offset(4, 4, 4), "minecraft:air"));
		world.getServer().runCommand(fill(base.offset(-4, -1, -4), base.offset(4, -1, 4), "minecraft:grass_block"));

		// Outside at midnight, 3 blocks up and level: the ground ahead is lit, not the ground around the drone.
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.DRONE_LIGHT);
		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		for (int i = 0; i < 30; i++) {
			ctx.runOnClient(mc -> {
				DroneState st = FpvSession.get().state();
				st.resetAt(base.getX() + 0.5, base.getY() + 3, base.getZ() + 0.5, 0);
				st.rot.rotateX(Math.toRadians(-FpvSession.get().drone().cameraAngle()));
			});
			ctx.waitTick();
		}
		ctx.takeScreenshot("30b-flashlight-night");
		java.util.UUID night = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		System.out.println("[blockflight-test] flashlight outside, from the drone: spot " + java.util.Arrays.toString(spotFromDrone(world, night)) + ", lights "
			+ world.getServer().computeOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(night)).lights()));
		int ahead = world.getServer().computeOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(night)).lights().size());
		assertTrue(ahead == 3, "in the open near the ground: a trail and a spot, got " + ahead);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.NORMAL);
		world.getServer().runCommand("time set day");
		ctx.waitTicks(5);
	}

	private static String fill(net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to, String block) {
		return String.format("fill %d %d %d %d %d %d %s", from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), block);
	}

	/** Mean brightness (0..255) of a screenshot. */
	private static double meanLuma(java.nio.file.Path png) {
		try {
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
			long sum = 0;
			for (int y = 0; y < img.getHeight(); y++) {
				for (int x = 0; x < img.getWidth(); x++) {
					int rgb = img.getRGB(x, y);
					sum += ((rgb >> 16) & 0xFF) * 299 + ((rgb >> 8) & 0xFF) * 587 + (rgb & 0xFF) * 114;
				}
			}
			return sum / 1000.0 / ((long) img.getWidth() * img.getHeight());
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * The drone's LevelCollider caches block shapes between physics steps; it must still move a box exactly like vanilla
	 * {@code Entity.collideBoundingBox}. Checked on a random block course with single moves and with step sequences on
	 * one collider (so its cache refills), then the cost of both is logged.
	 */
	private void collider(TestSingleplayerContext world) {
		String problem = world.getServer().computeOnServer(FpvClientGameTest::colliderProblem);
		assertTrue(problem == null, "LevelCollider must match vanilla collision: " + problem);
	}

	private static String colliderProblem(net.minecraft.server.MinecraftServer srv) {
		net.minecraft.server.level.ServerLevel level = srv.overworld();
		net.minecraft.core.BlockPos o = srv.getPlayerList().getPlayers().get(0).blockPosition().offset(-14, 0, 12);
		net.minecraft.world.level.block.Block[] palette = {
			net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.STONE_SLAB,
			net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.world.level.block.Blocks.OAK_FENCE,
			net.minecraft.world.level.block.Blocks.COBBLESTONE_WALL, net.minecraft.world.level.block.Blocks.OAK_TRAPDOOR,
			net.minecraft.world.level.block.Blocks.HOPPER, net.minecraft.world.level.block.Blocks.SNOW,
			net.minecraft.world.level.block.Blocks.WATER,
		};
		java.util.Random r = new java.util.Random(7);
		int size = 9;
		int height = 5;
		java.util.List<net.minecraft.core.BlockPos> placed = new java.util.ArrayList<>();
		for (int x = 0; x < size; x++) {
			for (int y = 0; y < height; y++) {
				for (int z = 0; z < size; z++) {
					if (r.nextDouble() < 0.35) {
						net.minecraft.core.BlockPos pos = o.offset(x, y, z);
						level.setBlock(pos, palette[r.nextInt(palette.length)].defaultBlockState(), 2 | 16);
						placed.add(pos);
					}
				}
			}
		}
		try {
			org.joml.Vector3d out = new org.joml.Vector3d();
			double[] hws = {0.125, 0.25, 0.4};
			double[] hhs = {0.05, 0.1, 0.3};
			// Single moves of up to 1.5 blocks per axis, each on a fresh collider.
			for (int i = 0; i < 2000; i++) {
				org.joml.Vector3d c = new org.joml.Vector3d(o.getX() - 1 + r.nextDouble() * (size + 2), o.getY() + r.nextDouble() * (height + 1),
					o.getZ() - 1 + r.nextDouble() * (size + 2));
				org.joml.Vector3d d = new org.joml.Vector3d(r.nextDouble() * 3 - 1.5, r.nextDouble() * 3 - 1.5, r.nextDouble() * 3 - 1.5);
				if (r.nextInt(4) == 0) d.setComponent(r.nextInt(3), 0);
				// The tilted quad's box has three different sizes.
				org.joml.Vector3d half = new org.joml.Vector3d(hws[r.nextInt(3)], hhs[r.nextInt(3)], hws[r.nextInt(3)]);
				new net.blockflight.entity.LevelCollider(level).collide(c, half, d, out);
				String bad = compareCollision(level, c, half, d, out, "move " + i);
				if (bad != null) return bad;
			}
			// Flights: sequences of 120 steps on one collider each, like a frame or tick of physics steps. Through the
			// course, then over open flat ground (the usual case).
			long[] course = new long[3];
			String bad = flights(level, r, o.getX(), o.getY() + height + 0.5, o.getZ(), size, 0, 10, course);
			if (bad != null) return "course " + bad;
			long[] open = new long[3];
			bad = flights(level, r, o.getX() + 20, o.getY() + 0.3, o.getZ() - 20, 20, 4, 15, open);
			if (bad != null) return "open ground " + bad;
			System.out.printf(java.util.Locale.ROOT, "[blockflight-test] collision per physics step: course: vanilla %.2f us, cached %.2f us;"
					+ " open ground: vanilla %.2f us, cached %.2f us%n",
				course[0] / 1000.0 / course[2], course[1] / 1000.0 / course[2], open[0] / 1000.0 / open[2], open[1] / 1000.0 / open[2]);
			return null;
		} finally {
			for (net.minecraft.core.BlockPos pos : placed) {
				level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
			}
		}
	}

	/**
	 * 300 flights of 120 steps from random starts in the given area, each on one collider, compared step by step with
	 * vanilla. Adds the time spent in vanilla and in the collider, and the step count, to nanos[0..2].
	 */
	private static String flights(net.minecraft.server.level.ServerLevel level, java.util.Random r, double x, double y, double z,
		double span, double spanY, double speed, long[] nanos) {
		double[] hws = {0.125, 0.25, 0.4};
		double[] hhs = {0.05, 0.1, 0.3};
		org.joml.Vector3d out = new org.joml.Vector3d();
		for (int seq = 0; seq < 300; seq++) {
			net.blockflight.entity.LevelCollider collider = new net.blockflight.entity.LevelCollider(level);
			org.joml.Vector3d half = new org.joml.Vector3d(hws[r.nextInt(3)], hhs[r.nextInt(3)], hws[r.nextInt(3)]);
			org.joml.Vector3d c = new org.joml.Vector3d(x + r.nextDouble() * span, y + half.y + r.nextDouble() * spanY, z + r.nextDouble() * span);
			org.joml.Vector3d v = new org.joml.Vector3d((r.nextDouble() * 2 - 1) * speed, -r.nextDouble() * speed / 2, (r.nextDouble() * 2 - 1) * speed);
			for (int k = 0; k < 120; k++) {
				v.y -= 9.81 * 0.002;
				v.add(r.nextGaussian() * 0.3, r.nextGaussian() * 0.3, r.nextGaussian() * 0.3);
				org.joml.Vector3d d = new org.joml.Vector3d(v).mul(0.002 * (1 + r.nextInt(5)));
				long t0 = System.nanoTime();
				collider.collide(c, half, d, out);
				long t1 = System.nanoTime();
				net.minecraft.world.phys.Vec3 res = net.minecraft.world.entity.Entity.collideBoundingBox((net.minecraft.world.entity.Entity) null,
					new net.minecraft.world.phys.Vec3(d.x, d.y, d.z), box(c, half), level, java.util.List.of());
				long t2 = System.nanoTime();
				nanos[0] += t2 - t1;
				nanos[1] += t1 - t0;
				nanos[2]++;
				if (Math.abs(res.x - out.x) > 1e-6 || Math.abs(res.y - out.y) > 1e-6 || Math.abs(res.z - out.z) > 1e-6) {
					return "flight " + seq + " step " + k + ": box at " + c + " moving " + d + ": vanilla " + res + ", collider " + out;
				}
				if (Math.abs(res.x - d.x) > 1e-7) v.x = -v.x * 0.3;
				if (Math.abs(res.y - d.y) > 1e-7) v.y = -v.y * 0.3;
				if (Math.abs(res.z - d.z) > 1e-7) v.z = -v.z * 0.3;
				c.add(res.x, res.y, res.z);
			}
		}
		return null;
	}

	private static String compareCollision(net.minecraft.server.level.ServerLevel level, org.joml.Vector3d c, org.joml.Vector3d half,
		org.joml.Vector3d d, org.joml.Vector3d got, String what) {
		net.minecraft.world.phys.Vec3 res = net.minecraft.world.entity.Entity.collideBoundingBox((net.minecraft.world.entity.Entity) null,
			new net.minecraft.world.phys.Vec3(d.x, d.y, d.z), box(c, half), level, java.util.List.of());
		if (Math.abs(res.x - got.x) > 1e-6 || Math.abs(res.y - got.y) > 1e-6 || Math.abs(res.z - got.z) > 1e-6) {
			return what + ": box at " + c + " (half " + half + ") moving " + d + ": vanilla " + res + ", collider " + got;
		}
		return null;
	}

	private static net.minecraft.world.phys.AABB box(org.joml.Vector3d c, org.joml.Vector3d half) {
		return new net.minecraft.world.phys.AABB(c.x - half.x, c.y - half.y, c.z - half.z, c.x + half.x, c.y + half.y, c.z + half.z);
	}

	private static void waitForServer(ClientGameTestContext ctx, TestSingleplayerContext world,
		java.util.function.Predicate<net.minecraft.server.MinecraftServer> condition, int ticks, String message) {
		for (int i = 0; i <= ticks; i++) {
			if (world.getServer().computeOnServer(condition::test)) {
				return;
			}
			ctx.waitTick();
		}
		throw new AssertionError(message);
	}

	private static net.minecraft.core.@org.jspecify.annotations.Nullable BlockPos lightOf(net.minecraft.server.MinecraftServer srv, java.util.UUID id) {
		return srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d ? d.lightPos() : null;
	}

	/** Light blocks around the pilot (the vision room and the kamikaze range). */
	private static int countLights(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(base.offset(-6, -3, -6), base.offset(10, 8, 6))) {
			if (srv.overworld().getBlockState(p).is(net.minecraft.world.level.block.Blocks.LIGHT)) n++;
		}
		return n;
	}

	/** Stone in the vision room's walls. */
	private static int countRoom(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(base.offset(-4, -1, -4), base.offset(4, 4, 4))) {
			if (srv.overworld().getBlockState(p).is(net.minecraft.world.level.block.Blocks.STONE)) n++;
		}
		return n;
	}

	/** The flashlight's spot relative to the drone's centre: x, y, z (blocks). */
	private static double[] spotFromDrone(TestSingleplayerContext world, java.util.UUID id) {
		return world.getServer().computeOnServer(srv -> {
			var d = srv.overworld().getEntity(id);
			net.minecraft.core.BlockPos spot = lightOf(srv, id);
			assertTrue(spot != null, "the flashlight has no spot");
			return new double[] {spot.getX() + 0.5 - d.getX(), spot.getY() + 0.5 - d.getY() - net.blockflight.entity.DroneEntity.CENTER_OFFSET,
				spot.getZ() + 0.5 - d.getZ()};
		});
	}

	/** Null if the drone's lights are where they should be: its own 1 to 3, no others around, the spot by a block ahead; else what's wrong. */
	private static @org.jspecify.annotations.Nullable String checkBeam(net.minecraft.server.MinecraftServer srv, java.util.UUID id, net.minecraft.core.BlockPos base) {
		if (!(srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d) || d.lightPos() == null) {
			return "no spot";
		}
		for (net.minecraft.core.BlockPos pos : d.lights()) {
			if (!srv.overworld().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
				return "expected a light block at " + pos + ", found " + srv.overworld().getBlockState(pos);
			}
		}
		int n = countLights(srv, base);
		if (n != d.lights().size()) {
			return n + " light blocks around, but the flashlight has " + d.lights();
		}
		net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(d.getX(), d.getY() + net.blockflight.entity.DroneEntity.CENTER_OFFSET, d.getZ());
		net.minecraft.world.phys.Vec3 toSpot = net.minecraft.world.phys.Vec3.atCenterOf(d.lightPos()).subtract(eye);
		if (toSpot.length() > 1.5 && toSpot.normalize().dot(d.noseAxis()) < 0.5) {
			return "the spot is not ahead: " + toSpot + ", looking " + d.noseAxis();
		}
		for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
			for (int far = 1; far <= 2; far++) {
				if (srv.overworld().getBlockState(d.lightPos().relative(side, far)).is(net.minecraft.world.level.block.Blocks.STONE)) return null;
			}
		}
		return "no wall by the spot at " + d.lightPos();
	}

	/** Kamikaze drone: always the real entity (even with Freecam selected), payload switch, Detonate, impact fuse. */
	private void kamikaze(ClientGameTestContext ctx, TestSingleplayerContext world) {
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a blockflight:radio");
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM;
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
		});
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		// Clear the way east of the pilot and put up a stone wall 5-6 blocks out.
		world.getServer().runCommand(String.format("fill %d %d %d %d %d %d minecraft:air",
			base.getX() + 1, base.getY(), base.getZ() - 3, base.getX() + 8, base.getY() + 4, base.getZ() + 3));
		world.getServer().runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
			base.getX() + 5, base.getY(), base.getZ() - 2, base.getX() + 6, base.getY() + 3, base.getZ() + 2));

		// Warhead sizes: a casing + 1..8 TNT crafts a warhead of that much TNT, for each type.
		String[] casings = {"minecraft:copper_ingot", "minecraft:redstone", "minecraft:iron_ingot"};
		for (WarheadType type : WarheadType.values()) {
			for (int tnt = 1; tnt <= Warhead.MAX_TNT; tnt++) {
				int n = tnt;
				int crafted = world.getServer().computeOnServer(srv -> craftedWarhead(srv, casings[type.ordinal()], type, n));
				assertTrue(crafted == n, type.id + " casing + " + n + " TNT should craft a " + n + "-TNT warhead, got " + crafted);
			}
		}
		// A 5-TNT warhead on a 7": the pilot's client flies it 1.5 kg heavier, and its warhead is drawn bigger.
		java.util.UUID heavy = world.getServer().computeOnServer(srv -> spawnDrone(srv, base, Frame.SEVEN, Warhead.of(WarheadType.HE, 5), null));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(heavy), "should fly the heavy kamikaze");
		double heavyGrams = ctx.computeOnClient(mc -> FpvSession.get().drone().payloadGrams());
		assertTrue(heavyGrams == 1500, "a 5-TNT payload should weigh 1500 g on the pilot's client, got " + heavyGrams);
		double heavyMass = ctx.computeOnClient(mc -> FpvSession.get().flightProfile().massGrams);
		assertTrue(heavyMass == 1050 + 1500, "a 7\" with 1.5 kg should fly at 2550 g, got " + heavyMass);
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.waitTicks(5);
		ctx.takeScreenshot("20-kamikaze-7in-1500g-chase");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		// Left on the ground with the payload safe: it just sits there.
		ctx.waitTicks(20);
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(heavy) != null),
			"a kamikaze left on the ground with its payload safe must not go off");
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(heavy).discard());
		ctx.waitTicks(2);

		// Detonate button, with the flashlight on: its light blocks must not smother the blast, and must be gone after it.
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.DRONE_LIGHT);
		java.util.UUID first = world.getServer().computeOnServer(srv -> spawnKamikaze(srv, base, 3));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind() == FpvSession.Kind.ENTITY && FpvSession.get().isKamikaze()),
			"a kamikaze drone must fly as the real entity even with Freecam selected");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(first), "should fly the linked kamikaze");
		ctx.waitTicks(10);
		ctx.takeScreenshot("20-kamikaze-fpv-safe");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.waitTicks(5);
		ctx.takeScreenshot("21-kamikaze-chase");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));

		ctx.getInput().pressKey(Bindings.key(Action.DETONATE));
		ctx.waitTicks(5);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().active() && !FpvSession.get().detonationSent()),
			"Detonate must do nothing while the payload is safe");
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().payloadArmed()), "payload should arm");
		ctx.takeScreenshot("22-kamikaze-payload-armed");
		waitForServer(ctx, world, srv -> lightOf(srv, first) != null, 20, "the kamikaze should shine its flashlight");
		var shining = world.getServer().computeOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(first)).lights());
		int groundBefore = world.getServer().computeOnServer(srv -> countGround(srv, base));
		ctx.getInput().pressKey(Bindings.key(Action.DETONATE));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		// The camera went up with it: a second of nothing but static, still in the goggles, then they come off.
		assertTrue(ctx.computeOnClient(mc -> LostVideo.showing() && FpvSession.lookingThroughGoggles()), "a detonation shows the lost-video static");
		ctx.takeScreenshot("22b-video-lost");
		ctx.waitFor(mc -> !LostVideo.showing(), 100);
		assertTrue(ctx.computeOnClient(mc -> !FpvSession.lookingThroughGoggles() && mc.getCameraEntity() == mc.player),
			"after a second the goggles come off by themselves");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(first) == null), "detonated drone must be gone");
		int groundAfter = world.getServer().computeOnServer(srv -> countGround(srv, base));
		System.out.println("[blockflight-test] kamikaze detonate with the flashlight on: ground " + groundBefore + " -> " + groundAfter);
		assertTrue(groundAfter < groundBefore, "the blast should make a crater even with the flashlight on");
		assertTrue(world.getServer().computeOnServer(srv -> countLights(srv, base) == 0 && shining.stream().noneMatch(pos ->
			srv.overworld().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LIGHT))), "no light may be left after the blast");
		assertTrue(world.getServer().computeOnServer(srv -> {
			var radio = net.blockflight.item.RadioItem.activeRadio(srv.getPlayerList().getPlayers().get(0));
			return radio != null && !radio.has(net.blockflight.registry.ModComponents.LINKED_DRONE);
		}), "the radio should forget a detonated drone");

		// Impact fuse: nose-first into the wall at 15 m/s.
		int stoneBefore = world.getServer().computeOnServer(srv -> countStone(srv, base));
		java.util.UUID second = world.getServer().computeOnServer(srv -> spawnKamikaze(srv, base, 3));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(second), "should fly the second kamikaze");
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().payloadArmed()), "payload should arm again");
		// Jammed: Detonate and the payload switch can't reach the drone, but the impact fuse still works.
		String jammer = String.format(java.util.Locale.ROOT, "%d %d %d", base.getX() - 3, base.getY(), base.getZ() - 3);
		String jammerPower = String.format(java.util.Locale.ROOT, "%d %d %d", base.getX() - 3, base.getY() + 1, base.getZ() - 3);
		world.getServer().runCommand("setblock " + jammer + " blockflight:drone_jammer");
		world.getServer().runCommand("setblock " + jammerPower + " minecraft:redstone_block");
		ctx.waitFor(mc -> FpvSession.get().drone().jam() > 0.99, 40);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(Bindings.key(Action.DETONATE));
		ctx.waitTicks(5);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().active() && !FpvSession.get().detonationSent()),
			"Detonate must do nothing while the drone is jammed");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(second) != null), "a jammed kamikaze must not go off by button");
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().payloadArmed()), "the payload switch must do nothing while jammed");
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.resetAt(st.pos.x, base.getY() + 1.5, st.pos.z, -90); // facing east, at the wall
			st.vel.set(15, 0, 0);
		});
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		int stoneAfter = world.getServer().computeOnServer(srv -> countStone(srv, base));
		System.out.println("[blockflight-test] kamikaze impact: stone " + stoneBefore + " -> " + stoneAfter);
		world.getServer().runCommand("setblock " + jammerPower + " minecraft:air");
		world.getServer().runCommand("setblock " + jammer + " minecraft:air");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(second) == null), "impact must detonate the drone, even jammed");
		assertTrue(stoneAfter < stoneBefore, "the blast should break part of the wall");
		assertTrue(world.getServer().computeOnServer(srv -> countLights(srv, base)) == 0, "no light may be left after the impact");
		ctx.waitTicks(5);
		ctx.takeScreenshot("23-kamikaze-crater");

		armedLeftBehind(ctx, world, base);
		armedLeftOnTheGround(ctx, world, base);

		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().vision = ClientConfig.Vision.NORMAL;
		});
	}

	/**
	 * Taking the goggles off doesn't make an armed payload safe: the drone falls onto a 3x3 stone pad and goes off as soon
	 * as it touches it (no item drops).
	 */
	private void armedLeftBehind(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos base) {
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnKamikaze(srv, base, 3));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the kamikaze to leave behind");
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 3, st.pos.z);
		});
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, -90);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		net.minecraft.core.BlockPos pad = net.minecraft.core.BlockPos.containing(hover.x, hover.y - 2, hover.z);
		String padBox = String.format("%d %d %d %d %d %d", pad.getX() - 1, pad.getY(), pad.getZ() - 1, pad.getX() + 1, pad.getY(), pad.getZ() + 1);
		world.getServer().runCommand("fill " + padBox + " minecraft:stone");
		world.getServer().runCommand("kill @e[type=item]");
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		for (int i = 0; i < 20 && !serverPayloadArmed(world, id); i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(serverPayloadArmed(world, id), "the server should learn that the payload is armed");
		pin.run();
		int stoneBefore = world.getServer().computeOnServer(srv -> countStoneAround(srv, pad));
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		waitForServer(ctx, world, srv -> srv.overworld().getEntity(id) == null, 60, "an armed kamikaze left behind should fall and go off");
		int stoneAfter = world.getServer().computeOnServer(srv -> countStoneAround(srv, pad));
		int drops = world.getServer().computeOnServer(srv -> srv.overworld().getEntitiesOfClass(
			net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(hover, hover).inflate(6),
			e -> e.getItem().getItem() instanceof net.blockflight.item.DroneItem).size());
		System.out.println("[blockflight-test] armed kamikaze left behind: stone " + stoneBefore + " -> " + stoneAfter + ", dropped items " + drops);
		assertTrue(stoneAfter < stoneBefore, "the payload should go off where it lands");
		assertTrue(drops == 0, "a kamikaze that went off must not drop as an item");
		world.getServer().runCommand("kill @e[type=item]");
		world.getServer().runCommand("fill " + padBox + " minecraft:air");
	}

	/**
	 * Armed, but left sitting on a block: it doesn't go off by itself (it used to, as soon as the goggles came off). It stays
	 * live, though, until the goggles are back on: with the block gone it falls and goes off where it lands, and so it does if
	 * someone punches it.
	 */
	private void armedLeftOnTheGround(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos base) {
		net.minecraft.core.BlockPos pad = base.offset(-6, 0, 0);
		net.minecraft.core.BlockPos block = pad.above(4);
		world.getServer().runCommand(fill(pad.offset(-1, 0, -1), pad.offset(1, 7, 1), "minecraft:air"));
		world.getServer().runCommand(fill(pad.offset(-1, 0, -1), pad.offset(1, 0, 1), "minecraft:stone"));
		world.getServer().runCommand(fill(block, block, "minecraft:stone"));
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv,
			new net.minecraft.world.phys.Vec3(block.getX() + 0.5, block.getY() + 1, block.getZ() + 0.5), Frame.FIVE, true, Warhead.of(WarheadType.HE, 3), null));
		java.util.function.Predicate<net.minecraft.server.MinecraftServer> sits = srv ->
			srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d && d.isResting();
		waitForServer(ctx, world, sits, 60, "the kamikaze should come to rest on the block");
		for (int flight = 0; flight < 2; flight++) {
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> FpvSession.get().active(), 60);
			assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the kamikaze on the block");
			assertTrue(!serverPayloadArmed(world, id), "with the goggles back on it's safe again");
			ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
			for (int i = 0; i < 20 && !serverPayloadArmed(world, id); i++) {
				ctx.waitTick();
			}
			assertTrue(serverPayloadArmed(world, id), "the server should learn that the payload is armed");
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 40);
			ctx.waitTicks(60);
			boolean sitting = world.getServer().computeOnServer(sits::test);
			boolean live = serverPayloadArmed(world, id);
			System.out.println("[blockflight-test] armed kamikaze left on the ground: after 3 s still there " + sitting + ", armed " + live);
			assertTrue(sitting, "an armed kamikaze left on the ground must not go off by itself");
			assertTrue(live, "it stays armed");
		}
		int stoneBefore = world.getServer().computeOnServer(srv -> countStoneAround(srv, pad));
		world.getServer().runCommand(fill(block, block, "minecraft:air"));
		waitForServer(ctx, world, srv -> srv.overworld().getEntity(id) == null, 60, "once the block is gone it should fall and go off");
		int stoneAfter = world.getServer().computeOnServer(srv -> countStoneAround(srv, pad));
		System.out.println("[blockflight-test] ... and with the block under it gone: stone " + stoneBefore + " -> " + stoneAfter);
		assertTrue(stoneAfter < stoneBefore, "the payload should go off where it lands");
		world.getServer().runCommand(fill(pad.offset(-1, 0, -1), pad.offset(1, 0, 1), "minecraft:stone"));
		int stonePunched = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = srv.overworld();
			var d = (net.blockflight.entity.DroneEntity) level.getEntity(spawnDrone(srv,
				new net.minecraft.world.phys.Vec3(pad.getX() + 0.5, pad.getY() + 1, pad.getZ() + 0.5), Frame.FIVE, true, Warhead.of(WarheadType.HE, 3), null));
			d.setPilot(player.getUUID());
			d.setPayloadArmed(true);
			d.setPilot(null);
			d.hurtServer(level, level.damageSources().playerAttack(player), 1);
			return countStoneAround(srv, pad);
		});
		System.out.println("[blockflight-test] ... and punched: stone 9 -> " + stonePunched);
		assertTrue(stonePunched < 9, "a punch sets off an armed kamikaze on the ground");
		world.getServer().runCommand("kill @e[type=item]");
		world.getServer().runCommand(fill(pad.offset(-1, 0, -1), pad.offset(1, 0, 1), "minecraft:air"));
	}

	/** 0.8.0: the bug fixes, the collision box that tilts, blocks in a jammer's way, and the flight summary. */
	private void zeroEight(ClientGameTestContext ctx, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode creative @a");
		world.getServer().runCommand("time set day");
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
			ClientConfig.get().rangeEdge = ClientConfig.RangeEdge.FAILSAFE;
			ClientConfig.get().failsafe = ClientConfig.FailsafeProcedure.DROP;
		});
		// Only the drones made here, so quick deploy recalls the one we left.
		world.getServer().runOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			net.blockflight.entity.DroneEntity.ownedBy(player.level(), player.getUUID()).forEach(net.minecraft.world.entity.Entity::discard);
		});
		ctx.waitTicks(5);
		profileFiles(ctx);
		quickDeployRecalls(ctx, world);
		flightSummary(ctx);
		lostVideoInLineOfSight(ctx, world);
		jammerBehindBlocks(ctx, world);
		thermobaricChain(ctx, world);
		tippedOver(ctx, world);
	}

	/** Profiles whose names make the same file name (any two in Chinese, or without the inch mark) each keep their own file. */
	private void profileFiles(ClientGameTestContext ctx) {
		String bad = ctx.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			String active = ProfileStore.active().name;
			String[] names = {"競速", "自由式", "5 Freestyle"};
			for (int i = 0; i < names.length; i++) {
				var p = ProfileStore.duplicate(ProfileStore.active());
				ProfileStore.rename(p, names[i]);
				p.massGrams = 401 + i;
				ProfileStore.save(p);
			}
			ProfileStore.load();
			for (int i = 0; i < names.length; i++) {
				String name = names[i];
				var found = ProfileStore.all().stream().filter(p -> p.name.equals(name)).toList();
				if (found.size() != 1 || found.get(0).massGrams != 401 + i) sb.append(name).append(" x").append(found.size()).append("; ");
				found.forEach(p -> ProfileStore.delete(p, true));
			}
			ProfileStore.load();
			for (String name : names) {
				if (ProfileStore.all().stream().anyMatch(p -> p.name.equals(name))) sb.append(name).append(" still there; ");
			}
			if (ProfileStore.all().stream().noneMatch(p -> p.name.equals("5\" Freestyle"))) sb.append("the 5\" preset is gone; ");
			ProfileStore.select(active);
			return sb.toString();
		});
		System.out.println("[blockflight-test] profile files: " + (bad.isEmpty() ? "ok" : bad));
		assertTrue(bad.isEmpty(), "profiles must survive a reload: " + bad);
	}

	/** Quick deploy brings a drone left far away back in front of the pilot, and the flight starts there. */
	private void quickDeployRecalls(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		for (int i = 0; i < 10; i++) {
			ctx.runOnClient(mc -> FpvSession.get().state().resetAt(mc.player.getX() + 45, mc.player.getY() + 2, mc.player.getZ(), 0));
			ctx.waitTick();
		}
		exitGoggles(ctx);
		java.util.function.ToDoubleFunction<net.minecraft.server.MinecraftServer> away = srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			return srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d ? d.distanceTo(player) : -1;
		};
		waitForServer(ctx, world, srv -> away.applyAsDouble(srv) > 40 && ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).isResting(),
			100, "the drone should be left 45 blocks away");
		enterQuickDeploy(ctx);
		boolean same = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id);
		double client = ctx.computeOnClient(mc -> FpvSession.get().state().pos.distance(mc.player.getX(), mc.player.getY(), mc.player.getZ()));
		double server = world.getServer().computeOnServer(away::applyAsDouble);
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] quick deploy from 45 blocks away: same drone %s, now %.1f away (server %.1f)%n",
			same, client, server);
		assertTrue(same, "quick deploy recalls the drone we left");
		assertTrue(client < 4 && server < 4, "and the flight starts in front of the pilot");
		exitGoggles(ctx);
	}

	/** After a flight the OSD sums it up, and not before or during one. */
	private void flightSummary(ClientGameTestContext ctx) {
		enterQuickDeploy(ctx);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().lastFlight() == null), "no summary before the first flight");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		float hover = hoverStick(ctx);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0.05F, hover + 0.1F, 0)));
		ctx.waitTicks(80);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed && FpvSession.get().lastFlight() == null), "none while flying");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(4);
		String lines = ctx.computeOnClient(mc -> {
			var flight = FpvSession.get().lastFlight();
			return flight == null ? "none" : String.join(" | ", flight.lines(true, false));
		});
		System.out.println("[blockflight-test] flight summary: " + lines);
		ctx.takeScreenshot("60-flight-summary");
		assertTrue(lines.startsWith("LAST FLIGHT 00:0") && lines.contains("MAX SPEED") && lines.contains("USED"), "the flight summed up: " + lines);
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(3);
		exitGoggles(ctx);
	}

	/** Losing the video fills the goggles with static, but not the view in line of sight: those are the pilot's own eyes. */
	private void lostVideoInLineOfSight(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		Runnable pastTheEdge = () -> {
			for (int i = 0; i < 12; i++) {
				ctx.runOnClient(mc -> FpvSession.get().state().resetAt(mc.player.getX(), mc.player.getEyeY() + 8,
					mc.player.getZ() + FpvSession.get().signal().range() + 6, 180));
				ctx.waitTick();
			}
		};
		pastTheEdge.run();
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().linkLost()), "past the range limit the link is lost");
		double goggles = meanLuma(ctx.takeScreenshot("61-lost-video"));
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.LINE_OF_SIGHT);
		pastTheEdge.run();
		boolean lost = ctx.computeOnClient(mc -> FpvSession.get().linkLost());
		double eyes = meanLuma(ctx.takeScreenshot("61b-lost-video-line-of-sight"));
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] lost video: brightness %.0f in the goggles, %.0f in line of sight%n", goggles, eyes);
		assertTrue(lost && eyes > goggles + 25, "no static in line of sight");
		// The drone is destroyed: back in the pilot's body at once, no second of static.
		world.getServer().runOnServer(srv -> {
			var d = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
			d.hurtServer(srv.overworld(), srv.overworld().damageSources().explosion(null, null), 10);
		});
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		assertTrue(!ctx.computeOnClient(mc -> LostVideo.showing() || FpvSession.lookingThroughGoggles()), "no lost-video static in line of sight");
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		ctx.waitTicks(3);
	}

	/** A jammer 19 blocks away jams fully in the open, less behind ten blocks of stone, and not at all behind iron. */
	private void jammerBehindBlocks(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos j = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0).blockPosition();
			return new net.minecraft.core.BlockPos(p.getX() + 6, srv.overworld().getMinY() + 9, p.getZ() + 24);
		});
		world.getServer().runCommand(fill(j.offset(-2, -2, -3), j.offset(22, 3, 3), "minecraft:air"));
		world.getServer().runCommand(fill(j, j, "blockflight:drone_jammer"));
		world.getServer().runCommand(fill(j.offset(-1, 0, 0), j.offset(-1, 0, 0), "minecraft:redstone_block"));
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		java.util.function.DoubleSupplier jam = () -> {
			for (int i = 0; i < 20; i++) {
				ctx.runOnClient(mc -> FpvSession.get().state().resetAt(j.getX() + 19.5, j.getY() + 0.5, j.getZ() + 0.5, 0));
				ctx.waitTick();
			}
			return world.getServer().computeOnServer(srv -> (double) ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).jam());
		};
		double open = jam.getAsDouble();
		world.getServer().runCommand(fill(j.offset(4, -1, -1), j.offset(13, 1, 1), "minecraft:stone"));
		double stone = jam.getAsDouble();
		world.getServer().runCommand(fill(j.offset(4, -1, -1), j.offset(13, 1, 1), "minecraft:air"));
		world.getServer().runCommand(fill(j.offset(3, -1, -1), j.offset(3, 1, 1), "minecraft:iron_block"));
		double iron = jam.getAsDouble();
		world.getServer().runCommand(fill(j.offset(3, -1, -1), j.offset(3, 1, 1), "minecraft:air"));
		double again = jam.getAsDouble();
		world.getServer().runCommand(fill(j.offset(-1, 0, 0), j.offset(-1, 0, 0), "minecraft:air"));
		double off = jam.getAsDouble();
		world.getServer().runCommand(fill(j, j, "minecraft:air"));
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] jammer 19 blocks away: open %.2f, 10 stone %.2f, iron %.2f, open again %.2f, off %.2f%n",
			open, stone, iron, again, off);
		assertTrue(open > 0.99 && again > 0.99, "fully jammed with nothing in the way");
		assertTrue(stone > 0.3 && stone < 0.99, "stone shortens its reach");
		assertTrue(iron == 0, "metal stops it");
		assertTrue(off == 0, "a jammer without power does nothing");
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(3);
		exitGoggles(ctx);
	}

	/**
	 * A thermobaric charge lights TNT instead of dropping it, leaves its debris in stacks, and may set off another armed
	 * thermobaric drone (which used to crash the server).
	 */
	private void thermobaricChain(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0).blockPosition();
			return new net.minecraft.core.BlockPos(p.getX() - 20, srv.overworld().getMinY() + 4, p.getZ() + 34);
		});
		world.getServer().runCommand(fill(base.offset(-9, 0, -9), base.offset(9, 6, 9), "minecraft:air"));
		world.getServer().runCommand(fill(base.offset(-9, -3, -9), base.offset(9, -1, 9), "minecraft:dirt"));
		world.getServer().runCommand(fill(base.offset(-3, 0, 0), base.offset(-3, 0, 1), "minecraft:tnt"));
		net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(base).inflate(24);
		java.util.UUID[] ids = world.getServer().computeOnServer(srv -> {
			var a = spawnDrone(srv, new net.minecraft.world.phys.Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5), Frame.FIVE, true,
				Warhead.of(WarheadType.THERMAL, 3), null);
			var b = spawnDrone(srv, new net.minecraft.world.phys.Vec3(base.getX() + 4.5, base.getY() + 1.5, base.getZ() + 0.5), Frame.FIVE, true,
				Warhead.of(WarheadType.THERMAL, 1), null);
			for (java.util.UUID id : new java.util.UUID[] {a, b}) {
				// "Flown" by nobody here, so they hang in the air, armed.
				var d = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
				d.setPilot(java.util.UUID.randomUUID());
				d.setPayloadArmed(true);
			}
			return new java.util.UUID[] {a, b};
		});
		int groundBefore = world.getServer().computeOnServer(srv -> countSolid(srv, base.offset(-9, -3, -9), base.offset(9, -1, 9)));
		world.getServer().runOnServer(srv -> {
			var a = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(ids[0]);
			a.detonate(srv.overworld(), null, a.getX(), a.getY() + 0.06, a.getZ());
		});
		int lit = 0;
		int items = 0;
		int broken = 0;
		for (int i = 0; i < 9; i++) {
			ctx.waitTick();
			lit = Math.max(lit, world.getServer().computeOnServer(srv ->
				srv.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.PrimedTnt.class, area).size()));
			items = Math.max(items, world.getServer().computeOnServer(srv ->
				srv.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area).size()));
			broken = groundBefore - world.getServer().computeOnServer(srv -> countSolid(srv, base.offset(-9, -3, -9), base.offset(9, -1, 9)));
		}
		boolean chained = world.getServer().computeOnServer(srv -> srv.overworld().getEntity(ids[1]) == null);
		System.out.println("[blockflight-test] thermobaric on dirt: " + broken + " blocks broken, " + items + " item entities, " + lit
			+ " TNT lit, second armed drone set off " + chained);
		assertTrue(chained, "the wave sets off the other armed drone");
		assertTrue(lit == 2, "and lights both TNT blocks: " + lit);
		assertTrue(broken > 60 && items > 0 && items * 4 < broken, "the debris is merged into stacks: " + items + " for " + broken + " blocks");
		ctx.waitTicks(40); // the TNT goes off
		world.getServer().runOnServer(srv -> srv.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area)
			.forEach(net.minecraft.world.entity.Entity::discard));
	}

	/** Nobody flies it: dropped on its side, or let go of leaning on its edge, a drone ends up flat on the ground. */
	private void tippedOver(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0).blockPosition();
			return new net.minecraft.core.BlockPos(p.getX() + 12, srv.overworld().getMinY() + 12, p.getZ() - 12);
		});
		world.getServer().runCommand(fill(base.offset(-2, 0, -2), base.offset(2, 4, 2), "minecraft:air"));
		world.getServer().runCommand(fill(base.offset(-2, -1, -2), base.offset(2, -1, 2), "minecraft:stone"));
		for (double[] c : new double[][] {{90, 1.5}, {45, -1}}) {
			java.util.UUID id = world.getServer().computeOnServer(srv -> {
				java.util.UUID made = spawnDrone(srv, new net.minecraft.world.phys.Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5), Frame.FIVE,
					true, null, null);
				var d = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(made);
				var q = new org.joml.Quaterniond().rotateZ(Math.toRadians(c[0]));
				double half = net.blockflight.physics.TiltBox.half(q, Frame.FIVE.hardware(), new org.joml.Vector3d()).y;
				d.applyState(base.getX() + 0.5, base.getY() + (c[1] > 0 ? c[1] : half), base.getZ() + 0.5, 0, 0, 0, q, 0, false);
				return made;
			});
			java.util.function.Function<net.minecraft.server.MinecraftServer, net.blockflight.entity.DroneEntity> drone =
				srv -> (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
			waitForServer(ctx, world, srv -> drone.apply(srv).isResting(), 100, "the drone should come to rest");
			double[] r = world.getServer().computeOnServer(srv -> {
				var q = drone.apply(srv).syncedRotation();
				double up = new org.joml.Quaterniond(q.x(), q.y(), q.z(), q.w()).transform(new org.joml.Vector3d(0, 1, 0)).y;
				double bottom = drone.apply(srv).getY() + net.blockflight.entity.DroneEntity.CENTER_OFFSET - Frame.FIVE.hardware().hitboxHeight() / 2;
				drone.apply(srv).discard();
				return new double[] {up, bottom - base.getY()};
			});
			System.out.printf(java.util.Locale.ROOT, "[blockflight-test] drone tipped %.0f degrees: rests with up.y %.5f, %.5f above the ground%n", c[0], r[0], r[1]);
			assertTrue(Math.abs(r[0]) > 0.9999, "it should lie flat, up.y " + r[0]);
			assertTrue(Math.abs(r[1]) < 1e-3, "right on the ground: " + r[1]);
		}
		world.getServer().runCommand(fill(base.offset(-2, -1, -2), base.offset(2, -1, 2), "minecraft:air"));
	}

	// ------------------------------------------------------------------ 0.8.1: hitboxes

	/**
	 * The five hitboxes: a shot at a prop only takes that prop, the crosshair finds them, and F3+B shows them. (That they fit the
	 * models is up to the unit test ModelFilesTest.) On a clean platform high above everything the other tests did.
	 */
	private void hitboxes(ClientGameTestContext ctx, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode creative @a");
		ctx.runOnClient(mc -> {
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
		});
		net.minecraft.world.phys.Vec3 home = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).position());
		net.minecraft.core.BlockPos stage = net.minecraft.core.BlockPos.containing(home).above(25);
		world.getServer().runCommand(fill(stage.offset(-6, 0, -6), stage.offset(6, 6, 6), "minecraft:air"));
		world.getServer().runCommand(fill(stage.offset(-6, -1, -6), stage.offset(6, -1, 6), "minecraft:smooth_stone"));
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %d.5 %d %d.5 0 0", stage.getX(), stage.getY(), stage.getZ()));
		ctx.waitTicks(10);
		longerLegs(ctx, world, stage);
		crosshairFindsTheParts(ctx, world, stage);
		bulletThatHurtsTwice(ctx, world, stage);
		shotsForTheWholeDrone(ctx, world, stage);
		hitboxesOnScreen(ctx, world, stage);
		shotAtTheProps(ctx, world);
		world.getServer().runCommand("kill @e[type=#minecraft:arrows]");
		world.getServer().runCommand("kill @e[type=blockflight:drone]");
		world.getServer().runCommand(fill(stage.offset(-6, -1, -6), stage.offset(6, -1, 6), "minecraft:air"));
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f 0 0", home.x, home.y, home.z));
		ctx.waitTicks(10);
	}

	/** How a drone stands: its height over {@code ground} by the physics, how much higher it's shown, its feet and its lowest hitbox (cm over the ground). */
	private static double[] stand(net.blockflight.entity.@org.jspecify.annotations.Nullable DroneEntity d, double ground) {
		if (d == null) return new double[] {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
		double middle = d.getY() + net.blockflight.entity.DroneEntity.CENTER_OFFSET - ground;
		double feet = middle + d.lift(1F) - net.blockflight.entity.DroneHitboxes.legs(d.frame()) - d.hitboxes().longerLegs();
		return new double[] {100 * middle, 100 * d.lift(1F), 100 * feet, 100 * (d.getBoundingBox().minY - ground)};
	}

	/**
	 * 0.9.1: a payload too big for a drone's legs used to sink into the ground. Now the legs are longer and it's shown, and can be hit, that much
	 * higher: only on the ground, on whatever it stands, and as long as the payload is on it.
	 */
	private void longerLegs(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos stage) {
		net.minecraft.core.BlockPos slab = stage.offset(-3, 0, 3);
		world.getServer().runCommand(fill(slab.offset(-1, 0, -1), slab.offset(1, 0, 1), "minecraft:smooth_stone_slab"));
		java.util.function.BiFunction<java.util.UUID, Double, double[][]> look = (id, ground) -> new double[][] {
			world.getServer().computeOnServer(srv -> stand((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id), ground)),
			ctx.computeOnClient(mc -> {
				for (var e : mc.level.entitiesForRendering()) {
					if (e.getUUID().equals(id)) return stand((net.blockflight.entity.DroneEntity) e, ground);
				}
				return stand(null, ground);
			})};
		Object[][] cases = {{Frame.FIVE, 3, false}, {Frame.SEVEN, 5, false}, {Frame.TEN, 8, false}, {Frame.TEN, 8, true}};
		for (Object[] c : cases) {
			Frame frame = (Frame) c[0];
			Warhead warhead = Warhead.of(WarheadType.THERMAL, (Integer) c[1]);
			boolean onSlab = (Boolean) c[2];
			double ground = stage.getY() + (onSlab ? 0.5 : 0);
			net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3((onSlab ? slab.getX() : stage.getX()) + 0.5, ground + 1.2, stage.getZ() + 3.5);
			double longer = 100 * net.blockflight.entity.DroneHitboxes.longerLegs(frame, warhead.type(), warhead.grams(), -1);
			double legs = 100 * net.blockflight.entity.DroneHitboxes.legs(frame);
			java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at, frame, true, warhead, null));
			ctx.waitTicks(3);
			String name = frame.label + " with " + c[1] + " TNT" + (onSlab ? " on a slab" : "");
			for (double[] s : look.apply(id, ground)) assertTrue(s[1] == 0, name + " falling: not raised, got " + s[1] + " cm");
			java.util.function.Consumer<String> settle = what -> {
				waitForServer(ctx, world, srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).isResting(), 100, name + what + " should come to rest");
				ctx.waitTicks(5);
			};
			settle.accept("");
			double[][] on = look.apply(id, ground);
			world.getServer().runOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).setWarhead(null));
			ctx.waitTicks(5);
			double[][] off = look.apply(id, ground);
			world.getServer().runOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).setWarhead(warhead));
			ctx.waitTicks(5);
			double[][] again = look.apply(id, ground);
			world.getServer().runOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).applyState(at.x, ground + 0.3, at.z, 0, 0, 0,
				new org.joml.Quaterniond().rotateZ(Math.PI), 0, false));
			ctx.waitTicks(5);
			world.getServer().runOnServer(srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).setWarhead(warhead)); // wakes it up
			settle.accept(" on its back");
			double[][] flipped = look.apply(id, ground);
			for (int side = 0; side < 2; side++) {
				String who = name + (side == 0 ? ", server" : ", client");
				// Minecraft doesn't send a client moves of less than 2.8 mm, except every 3 seconds. So its drone may be that much off.
				double near = side == 0 ? 0.1 : 0.3;
				System.out.printf(java.util.Locale.ROOT, "[blockflight-test] legs, %s: %.2f cm longer; shown %.2f cm higher, feet at %.2f, warhead %.2f cm over the ground%n",
					who, longer, on[side][1], on[side][2], on[side][3]);
				assertTrue(longer > 0.4 && Math.abs(on[side][1] - longer) < near, who + " is shown higher by its longer legs, got " + on[side][1]);
				assertTrue(Math.abs(on[side][0] - legs) < near, who + ": the physics rest it as before, " + on[side][0]);
				assertTrue(Math.abs(on[side][2]) < 0.1, who + " has its feet on the ground: " + on[side][2]);
				assertTrue(on[side][3] > 0.2, who + ": the warhead is clear of the ground: " + on[side][3]);
				assertTrue(off[side][1] == 0 && Math.abs(off[side][2]) < near, who + " without its warhead stands on its normal legs: " + off[side][1]);
				assertTrue(Math.abs(again[side][1] - longer) < near, who + " with a warhead put on where it stands: " + again[side][1]);
				assertTrue(flipped[side][1] == 0, who + " on its back isn't raised: " + flipped[side][1]);
			}
			world.getServer().runCommand("kill @e[type=blockflight:drone]");
			ctx.waitTicks(3);
		}
		world.getServer().runCommand(fill(slab.offset(-1, 0, -1), slab.offset(1, 0, 1), "minecraft:air"));
	}

	/** Looking at a parked drone: the crosshair finds a prop, and a little beside it, but not further off. */
	private void crosshairFindsTheParts(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos stage) {
		// Nose to the east, so its prop tips are 0.148 east of its middle.
		net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(stage.getX() + 0.5, stage.getY(), stage.getZ() + 2.5);
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at, Frame.FIVE, true, null, null));
		waitForServer(ctx, world, srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).isResting(), 100, "it should come to rest");
		ctx.waitTicks(3);
		StringBuilder found = new StringBuilder();
		for (double[] c : new double[][] {{0, 0}, {0.085, 0.085}, {0.148 + 0.07, 0.085}, {0.148 + 0.2, 0.085}}) {
			ctx.runOnClient(mc -> {
				var eye = mc.player.getEyePosition();
				var to = at.add(c[0], net.blockflight.entity.DroneEntity.CENTER_OFFSET + 0.015, c[1]).subtract(eye);
				mc.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
				mc.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
			});
			ctx.waitTicks(2);
			boolean drone = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult e
				&& e.getEntity().getUUID().equals(id));
			found.append(drone ? "drone " : "miss ");
		}
		System.out.println("[blockflight-test] crosshair at the frame, a prop, 7 cm beside it, 20 cm beside it: " + found);
		assertTrue(found.toString().equals("drone drone drone miss "), "what the crosshair finds: " + found);
		world.getServer().runCommand("kill @e[type=blockflight:drone]");
		ctx.waitTicks(3);
	}

	/**
	 * A TaCZ bullet hurts twice, the second time with what goes through armour (maybe nothing). That's one shot at one part:
	 * the damage adds up, and once the prop is gone the rest doesn't go on to the frame.
	 */
	private void bulletThatHurtsTwice(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos stage) {
		net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(stage.getX() + 0.5, stage.getY(), stage.getZ() + 2.5);
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, at, Frame.FIVE, true, null, null));
		waitForServer(ctx, world, srv -> ((net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id)).isResting(), 100, "it should come to rest");
		String left = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			var drone = (net.blockflight.entity.DroneEntity) level.getEntity(id);
			StringBuilder sb = new StringBuilder();
			for (float[] damage : new float[][] {{5, 0}, {5, 2}, {0, 0}, {9, 9}}) {
				drone.setWear(1, new float[] {1, 1, 1, 1}, 25);
				//? if >=26.1 {
				var bullet = net.minecraft.world.entity.EntityTypes.SNOWBALL.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				//?} else {
				/*var bullet = net.minecraft.world.entity.EntityType.SNOWBALL.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				*///?}
				// Straight down at the prop to the south-east (nose to the east: the front right one).
				bullet.setPos(drone.getX() + 0.085, drone.getY() + 1, drone.getZ() + 0.085);
				bullet.setDeltaMovement(0, -3, 0);
				for (float d : damage) {
					drone.hurtServer(level, level.damageSources().thrown(bullet, null), d);
				}
				float[] h = drone.propHealth();
				sb.append(drone.isRemoved() ? "gone" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f %.1f", h[0], h[1], h[2], h[3])).append("; ");
			}
			drone.discard();
			return sb.toString();
		});
		System.out.println("[blockflight-test] bullets that hurt twice (5+0, 5+2, 0+0, 9+9): " + left);
		assertTrue(left.equals("1.0 0.5 1.0 1.0; 1.0 0.3 1.0 1.0; 1.0 0.9 1.0 1.0; 1.0 0.0 1.0 1.0; "), "each is one shot at one prop: " + left);
	}

	/** At a prop, but they take the whole drone down: any shot when the frame's props can't be damaged, and wind charges always. */
	private void shotsForTheWholeDrone(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos stage) {
		String what = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			StringBuilder sb = new StringBuilder();
			for (String shot : new String[] {"snowball", "snowball, props can't be damaged", "snowball, invincible", "wind charge"}) {
				var rules = net.blockflight.physics.FrameSpecs.defaults();
				rules.get(Frame.FIVE.id).propDamage = !shot.contains("can't");
				rules.get(Frame.FIVE.id).invincible = shot.contains("invincible");
				net.blockflight.physics.FrameSpecs.set(rules);
				var at = new net.minecraft.world.phys.Vec3(stage.getX() + 0.5, stage.getY() + 0.01, stage.getZ() + 2.5);
				var drone = (net.blockflight.entity.DroneEntity) level.getEntity(spawnDrone(srv, at, Frame.FIVE, true, null, null));
				//? if >=26.1 {
				var type = shot.startsWith("wind") ? net.minecraft.world.entity.EntityTypes.WIND_CHARGE : net.minecraft.world.entity.EntityTypes.SNOWBALL;
				//?} else {
				/*var type = shot.startsWith("wind") ? net.minecraft.world.entity.EntityType.WIND_CHARGE : net.minecraft.world.entity.EntityType.SNOWBALL;
				*///?}
				net.minecraft.world.entity.Entity thrown = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				thrown.setPos(drone.getX() + 0.085, drone.getY() + 1, drone.getZ() + 0.085);
				thrown.setDeltaMovement(0, -3, 0);
				drone.hurtServer(level, shot.startsWith("wind") ? level.damageSources().windCharge(thrown, null) : level.damageSources().thrown(thrown, null), 1);
				sb.append(shot).append(": ").append(drone.isRemoved() ? "gone" : "still there").append("; ");
				drone.discard();
			}
			net.blockflight.physics.FrameSpecs.set(net.blockflight.config.ServerConfig.get().frames);
			return sb.toString();
		});
		System.out.println("[blockflight-test] at a prop: " + what);
		assertTrue(what.equals("snowball: still there; snowball, props can't be damaged: gone; snowball, invincible: gone; wind charge: gone; "),
			"what takes the whole drone down: " + what);
		ctx.waitTicks(2);
	}

	/** F3+B: a level drone, a tilted one with a prop missing, and a 7" with a warhead (screenshot). */
	private void hitboxesOnScreen(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos stage) {
		java.util.List<java.util.UUID> ids = world.getServer().computeOnServer(srv -> {
			var in = new net.minecraft.world.phys.Vec3(stage.getX() + 0.5, stage.getY() + 1.3, stage.getZ() + 1.7);
			return java.util.List.of(spawnDrone(srv, in.add(0.6, 0, 0), Frame.FIVE, true, null, null), spawnDrone(srv, in, Frame.FIVE, true, null, null),
				spawnDrone(srv, in.add(-0.65, 0, 0), Frame.SEVEN, true, Warhead.of(WarheadType.HE, 5), null));
		});
		var attitudes = new org.joml.Quaterniond[] {new org.joml.Quaterniond().rotateY(Math.PI),
			new org.joml.Quaterniond().rotateY(Math.toRadians(150)).rotateX(Math.toRadians(-35)).rotateZ(Math.toRadians(-30)),
			new org.joml.Quaterniond().rotateY(Math.toRadians(215)).rotateX(Math.toRadians(-40))};
		ctx.runOnClient(mc -> {
			mc.player.setYRot(0);
			mc.player.setXRot(12);
			mc.debugEntries.setStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES,
				net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.ALWAYS_ON);
		});
		// Held in the air from the server, where nobody flies them: they fall a centimetre a tick.
		java.nio.file.Path shot = null;
		for (int i = 0; i < 12; i++) {
			world.getServer().runOnServer(srv -> {
				for (int d = 0; d < 3; d++) {
					var drone = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(ids.get(d));
					if (d == 1) drone.setWear(1, new float[] {1, 0, 1, 1}, 25);
					drone.applyState(stage.getX() + 0.5 + (d == 0 ? 0.6 : d == 1 ? 0 : -0.65), stage.getY() + 1.3, stage.getZ() + 1.7, 0, 0, 0, attitudes[d], 0, false);
				}
			});
			ctx.waitTick();
			if (i == 11) shot = lastFrame(ctx, "62-hitboxes");
		}
		int red = countColor(shot, 0xFF4040);
		int yellow = countColor(shot, 0xFFE040);
		ctx.runOnClient(mc -> mc.debugEntries.setStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES,
			net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.NEVER));
		String client = ctx.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			for (var e : mc.level.entitiesForRendering()) {
				if (e instanceof net.blockflight.entity.DroneEntity d && ids.contains(d.getUUID())) sb.append(d.hitboxes().boxes().size()).append(' ');
			}
			return sb.toString();
		});
		System.out.println("[blockflight-test] F3+B: " + red + " red and " + yellow + " yellow pixels, boxes per drone " + client);
		assertTrue(red > 100 && yellow > 300, "F3+B should show the frame (red) and the props (yellow): " + red + ", " + yellow);
		assertTrue(client.replace("5", "").replace(" ", "").equals("4"), "a missing prop has no hitbox: " + client);
		world.getServer().runCommand("kill @e[type=blockflight:drone]");
		ctx.waitTicks(3);
	}

	/**
	 * Saves the last frame the game drew, like F2. takeScreenshot draws a frame of its own in the middle of a tick, and F3+B's
	 * shapes would be missing in it: Minecraft puts those off to the frames after that tick.
	 */
	static java.nio.file.Path lastFrame(ClientGameTestContext ctx, String name) {
		java.nio.file.Path file = ctx.computeOnClient(mc -> {
			java.nio.file.Path f = mc.gameDirectory.toPath().resolve("screenshots").resolve(name + ".png");
			//? if >=26.1 {
			var target = mc.gameRenderer.mainRenderTarget();
			//?} else {
			/*var target = mc.getMainRenderTarget();
			*///?}
			net.minecraft.client.Screenshot.takeScreenshot(target, image -> {
				try (image) {
					java.nio.file.Files.createDirectories(f.getParent());
					image.writeToFile(f);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			});
			return f;
		});
		for (int i = 0; i < 40 && !java.nio.file.Files.exists(file); i++) {
			ctx.waitTick(); // the picture comes back from the graphics card a frame or two later
		}
		assertTrue(java.nio.file.Files.exists(file), "the last frame should be saved as " + file);
		return file;
	}

	/** Pixels of about this colour in a screenshot. */
	private static int countColor(java.nio.file.Path png, int rgb) {
		try {
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
			int n = 0;
			for (int y = 0; y < img.getHeight(); y++) {
				for (int x = 0; x < img.getWidth(); x++) {
					int c = img.getRGB(x, y);
					int off = Math.abs((c >> 16 & 0xFF) - (rgb >> 16 & 0xFF)) + Math.abs((c >> 8 & 0xFF) - (rgb >> 8 & 0xFF)) + Math.abs((c & 0xFF) - (rgb & 0xFF));
					if (off < 40) n++;
				}
			}
			return n;
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * Shots straight down at a drone hovering in mid-air: an arrow breaks the prop it hits and nothing else, the next one goes
	 * through where that prop was, a snowball chips another. With every prop shot off, nothing turns it when it's armed. An
	 * arrow at the frame brings the drone down.
	 */
	private void shotAtTheProps(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 2, st.pos.z);
		});
		ctx.waitTicks(5);
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 30);
		});
		java.util.function.IntConsumer hold = ticks -> {
			for (int i = 0; i < ticks; i++) {
				pin.run();
				ctx.waitTick();
			}
		};
		hold.accept(10);
		// Its props as the server has them, the pilot's game has them, and how many hitboxes are left on both sides.
		java.util.function.Supplier<String> props = () -> {
			String server = world.getServer().computeOnServer(srv -> {
				if (!(srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d)) return "gone";
				float[] h = d.propHealth();
				return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f %.1f, %d boxes", h[0], h[1], h[2], h[3], d.hitboxes().boxes().size());
			});
			String client = ctx.computeOnClient(mc -> {
				if (!FpvSession.get().active()) return "gone";
				double[] h = FpvSession.get().state().propHealth;
				return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f %.1f, %d boxes", h[0], h[1], h[2], h[3], FpvSession.get().drone().hitboxes().boxes().size());
			});
			return server.equals(client) ? server : "server " + server + " / pilot " + client;
		};
		java.util.function.BiConsumer<String, Integer> shootAt = (what, part) -> {
			net.minecraft.world.phys.Vec3 from = world.getServer().computeOnServer(srv -> {
				var d = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
				var box = net.blockflight.entity.DroneHitboxes.of(Frame.FIVE, null, 0, -1, 0).boxes().get(part + 1);
				var q = d.syncedRotation();
				var v = new org.joml.Quaterniond(q.x(), q.y(), q.z(), q.w()).transform(
					new org.joml.Vector3d((box.x0() + box.x1()) / 2, 0, (box.z0() + box.z1()) / 2));
				return d.position().add(v.x, v.y + 4, v.z);
			});
			world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:%s %.4f %.4f %.4f {Motion:[0.0d,-3.0d,0.0d]}",
				what, from.x, from.y, from.z));
			hold.accept(8);
		};
		StringBuilder log = new StringBuilder(props.get());
		shootAt.accept("arrow", DroneState.FRONT_LEFT);
		String afterArrow = props.get();
		log.append(" -> arrow at the front left prop: ").append(afterArrow);
		ctx.takeScreenshot("63-prop-shot-off");
		shootAt.accept("arrow", DroneState.FRONT_LEFT);
		String through = props.get();
		log.append(" -> again: ").append(through);
		shootAt.accept("snowball", DroneState.REAR_RIGHT);
		String snowball = props.get();
		log.append(" -> snowball at the rear right: ").append(snowball);
		for (int prop : new int[] {DroneState.FRONT_RIGHT, DroneState.REAR_LEFT, DroneState.REAR_RIGHT}) {
			shootAt.accept("arrow", prop);
		}
		String none = props.get();
		log.append(" -> arrows at the other three: ").append(none);
		double[] still = armWithoutProps(ctx);
		hold.accept(10); // back up in the air
		shootAt.accept("arrow", net.blockflight.entity.DroneHitboxes.FRAME);
		String gone = props.get();
		log.append(" -> arrow at the frame: ").append(gone);
		System.out.println("[blockflight-test] props of a flying drone: " + log);
		assertTrue(afterArrow.equals("0.0 1.0 1.0 1.0, 4 boxes"), "an arrow breaks the prop it hits, and only that: " + afterArrow);
		assertTrue(through.equals(afterArrow), "nothing to hit any more where it was: " + through);
		assertTrue(snowball.equals("0.0 1.0 1.0 0.9, 4 boxes"), "a snowball chips a prop: " + snowball);
		assertTrue(none.equals("0.0 0.0 0.0 0.0, 1 boxes"), "every prop shot off: " + none);
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] armed without props, sticks out: turned %.4f degrees, moved %.4f blocks, motors at %.2f%n",
			still[0], still[1], still[2]);
		assertTrue(still[2] > 0.4, "the motors do run without props: " + still[2]);
		assertTrue(still[0] < 0.1 && still[1] < 0.01, "but they don't turn or move the drone: " + still[0] + " degrees, " + still[1] + " blocks");
		assertTrue(gone.equals("gone"), "an arrow at the frame destroys the drone: " + gone);
		assertTrue(droneItemsAround(world, hover) == 0, "and wrecks it");
		ctx.waitTicks(5);
	}

	/**
	 * Lets the drone we fly, which has no props left, fall to the ground, arms it, and holds the sticks out at half throttle for
	 * two seconds. Returns how far that turned it (degrees) and moved it (blocks) at most, and how fast the motors ran (0..1).
	 */
	private static double[] armWithoutProps(ClientGameTestContext ctx) {
		ctx.waitTicks(80); // it bounces, and the spin from that takes a while to die out
		DroneState down = ctx.computeOnClient(mc -> new DroneState().copyFrom(FpvSession.get().state()));
		assertTrue(down.onGround, "it should have fallen to the ground");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "a drone without props still arms");
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(sticks(0.8F, 0.6F, 0, 1));
			ClientConfig.get().cameraView = ClientConfig.CameraView.CHASE;
		});
		double[] most = new double[3];
		for (int i = 0; i < 40; i++) {
			ctx.waitTick();
			double[] now = ctx.computeOnClient(mc -> {
				DroneState st = FpvSession.get().state();
				double turned = 2 * Math.toDegrees(Math.acos(Math.min(1, Math.abs(st.rot.dot(down.rot)))));
				return new double[] {turned, st.pos.distance(down.pos), st.motor};
			});
			for (int k = 0; k < 3; k++) most[k] = Math.max(most[k], now[k]);
		}
		ctx.takeScreenshot("64-armed-without-props");
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0));
			ClientConfig.get().cameraView = ClientConfig.CameraView.FPV;
		});
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		return most;
	}

	/**
	 * Flying fast at a wall and leaving the goggles just before it: the drone flies on by itself, hits the wall, and its
	 * props are chipped as if the pilot had stayed (they used to come out of it like new). Quick deploy then brings back
	 * the same drone with the damage.
	 */
	private void crashAfterGogglesOff(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 3, st.pos.z);
		});
		net.minecraft.core.BlockPos h = net.minecraft.core.BlockPos.containing(hover);
		// Clear air 6 blocks west of the hover point, then a stone wall.
		world.getServer().runCommand(fill(h.offset(-6, -2, -3), h.offset(-1, 3, 3), "minecraft:air"));
		world.getServer().runCommand(fill(h.offset(-7, -3, -3), h.offset(-7, 3, 3), "minecraft:stone"));
		// Flying west at 20 m/s, disarmed (sticks off), straight at the wall.
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) {
				FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 90);
				FpvSession.get().state().vel.set(-20, 0, 0);
			}
		});
		for (int i = 0; i < 5; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		float before = worstServerProp(world, id);
		pin.run();
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		waitForServer(ctx, world, srv -> srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d && d.isResting(), 100,
			"the drone should hit the wall and come to rest");
		float after = worstServerProp(world, id);
		int netId = world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id).getId());
		ctx.waitTicks(3);
		float seen = ctx.computeOnClient(mc -> {
			float worst = 1F;
			if (mc.level.getEntity(netId) instanceof net.blockflight.entity.DroneEntity d) {
				for (int i = 0; i < 4; i++) worst = Math.min(worst, d.syncedPropHealth(i));
			}
			return worst;
		});
		enterQuickDeploy(ctx);
		boolean same = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id);
		double flown = ctx.computeOnClient(mc -> FpvSession.get().state().worstPropHealth());
		System.out.printf(java.util.Locale.ROOT, "[blockflight-test] crash after goggles off: worst prop %.2f -> %.2f (client sees %.2f, next flight %.2f)%n",
			before, after, seen, flown);
		assertTrue(before >= 1F, "the props start out intact");
		assertTrue(after < 0.9F, "hitting the wall at speed after the goggles came off must chip the props, worst " + after);
		assertTrue(Math.abs(seen - after) < 0.01F, "the client sees the damage too: " + seen + " vs " + after);
		assertTrue(same && flown < 0.9, "the next flight starts with the chipped props: " + flown);
		exitGoggles(ctx);
		// A fresh drone for the tests after this one.
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(id).discard());
		world.getServer().runCommand(fill(h.offset(-7, -3, -3), h.offset(-7, 3, 3), "minecraft:air"));
		ctx.waitTicks(3);
	}

	private static float worstServerProp(TestSingleplayerContext world, java.util.UUID id) {
		return world.getServer().computeOnServer(srv -> {
			float worst = 1F;
			if (srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d) {
				for (float h : d.propHealth()) worst = Math.min(worst, h);
			}
			return worst;
		});
	}

	/**
	 * A drone flipped upside down on the ground: the FPV picture must show the ground, not the void behind it. The camera
	 * rides a few centimetres off the frame, so it now keeps its near clipping plane out of the ground.
	 */
	private void flippedOnTheGround(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.vel.set(0, 0, 0);
			st.omega.set(0, 0, 0);
			st.rot.rotateZ(Math.PI);
		});
		ctx.waitTicks(40);
		double up = ctx.computeOnClient(mc -> FpvSession.get().state().up(new org.joml.Vector3d()).y);
		boolean onGround = ctx.computeOnClient(mc -> FpvSession.get().state().onGround);
		// Each corner of the near plane (0.05 in front of the camera) must be out of every block's shape.
		String inside = ctx.computeOnClient(mc -> {
			net.minecraft.world.phys.Vec3 eye = net.blockflight.client.session.FpvCamera.lastPosition;
			org.joml.Quaterniond cam = net.blockflight.client.session.FpvCamera.lastRotation;
			double aspect = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
			double tanV = Math.tan(Math.toRadians(net.blockflight.client.session.FpvCamera.fpvVerticalFov()) / 2);
			double tanH = tanV * aspect;
			org.joml.Vector3d f = cam.transform(new org.joml.Vector3d(0, 0, -1));
			org.joml.Vector3d u = cam.transform(new org.joml.Vector3d(0, 1, 0));
			org.joml.Vector3d r = cam.transform(new org.joml.Vector3d(1, 0, 0));
			StringBuilder bad = new StringBuilder();
			for (int k = 0; k < 4; k++) {
				double sh = (k & 1) == 0 ? tanH : -tanH;
				double sv = (k & 2) == 0 ? tanV : -tanV;
				net.minecraft.world.phys.Vec3 c = eye.add(0.05 * (f.x + r.x * sh + u.x * sv), 0.05 * (f.y + r.y * sh + u.y * sv),
					0.05 * (f.z + r.z * sh + u.z * sv));
				net.minecraft.world.phys.AABB point = new net.minecraft.world.phys.AABB(c, c).inflate(1e-4);
				if (mc.level.getBlockCollisions(null, point).iterator().hasNext()) bad.append(c).append(' ');
			}
			return bad.toString();
		});
		System.out.println("[blockflight-test] flipped on the ground: up.y " + up + ", on ground " + onGround + ", camera "
			+ ctx.computeOnClient(mc -> net.blockflight.client.session.FpvCamera.lastPosition) + ", near-plane corners in blocks: [" + inside + "]");
		ctx.takeScreenshot("30-flipped-on-the-ground");
		assertTrue(up < -0.9 && onGround, "the drone should lie upside down on the ground");
		assertTrue(inside.isEmpty(), "the near plane must stay out of the ground: " + inside);
		exitGoggles(ctx);
	}

	/** A drone resting on a block falls once that block is broken (it used to stay floating where it was). */
	private void restingDroneFalls(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		net.minecraft.core.BlockPos block = base.offset(-10, 2, -10);
		world.getServer().runCommand(fill(block.offset(-1, -1, -1), block.offset(1, 3, 1), "minecraft:air"));
		java.util.UUID id = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			level.setBlock(block, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
			var drone = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			drone.setPos(block.getX() + 0.5, block.getY() + 1.2, block.getZ() + 0.5);
			drone.setInitialYaw(0);
			level.addFreshEntity(drone);
			return drone.getUUID();
		});
		java.util.function.Function<net.minecraft.server.MinecraftServer, net.blockflight.entity.DroneEntity> drone =
			srv -> (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
		waitForServer(ctx, world, srv -> drone.apply(srv).isResting(), 60, "the drone should come to rest on the block");
		double restY = world.getServer().computeOnServer(srv -> drone.apply(srv).getY());
		assertTrue(Math.abs(restY - (block.getY() + 1)) < 0.1, "the drone should rest on top of the block, at " + restY);
		world.getServer().runOnServer(srv -> srv.overworld().setBlock(block, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3));
		waitForServer(ctx, world, srv -> drone.apply(srv).isResting() && drone.apply(srv).getY() < restY - 1.5, 60,
			"the drone should fall once the block under it is broken");
		double groundY = world.getServer().computeOnServer(srv -> drone.apply(srv).getY());
		System.out.println("[blockflight-test] resting drone: on the block at " + restY + ", after breaking it at " + groundY);
		world.getServer().runOnServer(srv -> drone.apply(srv).discard());
	}

	/**
	 * Creative Warhead: any type, blast power 1..500 set from the type button, slider or number box (the server clamps
	 * it and ignores other items); always 1.2 kg, on any drone that carries payloads whatever its limit; the server cap
	 * still applies. No real power-500 blast here.
	 */
	private void creativeWarhead(ClientGameTestContext ctx, TestSingleplayerContext world) {
		assertTrue(Warhead.creative(WarheadType.HE, 999).power() == 500, "a creative warhead goes up to power 500");
		assertTrue(Warhead.creative(WarheadType.HE, 2).grams() == 1200 && Warhead.creative(WarheadType.AP, 500).grams() == 1200,
			"a creative warhead always weighs 1200 g");
		float capped = world.getServer().computeOnServer(srv -> {
			var cfg = net.blockflight.config.ServerConfig.get();
			float saved = cfg.kamikazeMaxExplosionPower;
			cfg.kamikazeMaxExplosionPower = 4;
			float c = net.blockflight.server.WarheadEffects.cappedPower(Warhead.creative(WarheadType.HE, 500));
			cfg.kamikazeMaxExplosionPower = saved;
			return c;
		});
		assertTrue(capped == 4, "the server cap should still apply, got " + capped);

		// The item and its screen.
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("item replace entity @a weapon.mainhand with blockflight:creative_warhead");
		world.getServer().runCommand("give @a blockflight:radio");
		ctx.waitTicks(3);
		BlastPowerScreen[] screen = new BlastPowerScreen[1];
		ctx.setScreen(() -> screen[0] = BlastPowerScreen.forHand(net.minecraft.client.Minecraft.getInstance().player, net.minecraft.world.InteractionHand.MAIN_HAND));
		ctx.waitTicks(2);
		assertTrue(screen[0].power() == Warhead.CREATIVE_DEFAULT_POWER && screen[0].type() == WarheadType.HE,
			"a new Creative Warhead should start as HE, power 10, got " + screen[0].type() + " " + screen[0].power());
		ctx.setScreen(() -> screen[0] = new BlastPowerScreen(net.minecraft.world.InteractionHand.MAIN_HAND, WarheadType.HE, 30));
		ctx.waitTicks(2);
		String boxAt30 = ctx.computeOnClient(mc -> screen[0].powerBox().getValue());
		assertTrue(boxAt30.equals("30"), "the number box should show the power, got " + boxAt30);
		// Typing a power moves the slider.
		ctx.runOnClient(mc -> screen[0].powerBox().setValue("250"));
		ctx.waitTicks(1);
		String sliderAt250 = ctx.computeOnClient(mc -> screen[0].slider().getMessage().getString());
		assertTrue(screen[0].power() == 250 && sliderAt250.equals("Blast power: 250") && screen[0].canApply(),
			"typing 250 should set the power and move the slider, got " + screen[0].power() + " / " + sliderAt250);
		// Out of range: shown in red, Done is off, and the last good power stays.
		ctx.runOnClient(mc -> screen[0].powerBox().setValue("600"));
		ctx.waitTicks(1);
		assertTrue(screen[0].power() == 250 && !screen[0].canApply(), "600 is too much, got " + screen[0].power() + " / Done " + screen[0].canApply());
		ctx.runOnClient(mc -> screen[0].powerBox().setValue(""));
		assertTrue(screen[0].power() == 250 && !screen[0].canApply(), "an empty box can't be applied");
		ctx.runOnClient(mc -> screen[0].powerBox().setValue("120"));
		ctx.runOnClient(mc -> screen[0].cycleType());
		ctx.waitTicks(2);
		assertTrue(screen[0].type() == WarheadType.THERMAL, "the type button goes HE -> thermobaric");
		ctx.takeScreenshot("24-creative-warhead");
		ctx.runOnClient(mc -> screen[0].apply());
		ctx.setScreen(() -> null);
		waitForHeldPower(ctx, world, 120);
		assertTrue(heldPower(world) == 120 && heldType(world) == WarheadType.THERMAL,
			"Done should set a thermobaric warhead of power 120, got " + heldType(world) + " " + heldPower(world));
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetCreativeWarheadC2S(false, WarheadType.AP.ordinal(), 999)));
		waitForHeldPower(ctx, world, 500);
		assertTrue(heldPower(world) == 500 && heldType(world) == WarheadType.AP, "the server should clamp the power to 500, got " + heldPower(world));
		ctx.waitTicks(2);
		int clientSees = ctx.computeOnClient(mc -> net.blockflight.item.CreativeWarheadItem.warhead(mc.player.getMainHandItem()).power());
		assertTrue(clientSees == 500, "the client's stack should update to 500, got " + clientSees);

		// Mounted on a 5" (right-click), it flies with the fixed 1.2 kg, over the 5"'s 900 g limit.
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		java.util.UUID id = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			java.util.UUID u = spawnDrone(srv, base, Frame.FIVE, null, null);
			service((net.blockflight.entity.DroneEntity) player.level().getEntity(u), player);
			return u;
		});
		String mounted = world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d
			? d.warhead() + " " + d.creativeWarhead() : "none");
		assertTrue(mounted.equals(Warhead.creative(WarheadType.AP, 500) + " true"), "right-click should mount the creative warhead, got " + mounted);
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the creative kamikaze");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().isKamikaze()), "a creative warhead makes a kamikaze (payload switch, Detonate)");
		double grams = ctx.computeOnClient(mc -> FpvSession.get().drone().payloadGrams());
		assertTrue(grams == 1200, "the pilot's client should fly a 1200 g payload, got " + grams);
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.waitTicks(5);
		ctx.takeScreenshot("24-creative-kamikaze-chase");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(id).discard());

		// Other items in hand are left alone.
		world.getServer().runCommand("item replace entity @a weapon.mainhand with blockflight:he_warhead[blockflight:tnt=4]");
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetCreativeWarheadC2S(false, 0, 30)));
		ctx.waitTicks(5);
		int tnt = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).getMainHandItem()
			.getOrDefault(net.blockflight.registry.ModComponents.TNT, -1));
		assertTrue(heldPower(world) == -1 && tnt == 4, "an HE warhead must not be changed by the screen, got power " + heldPower(world) + ", TNT " + tnt);
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a blockflight:radio");
	}

	/** The creative power on the warhead in the player's main hand, on the server (-1 if none). */
	private static int heldPower(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(srv -> {
			Warhead w = srv.getPlayerList().getPlayers().get(0).getMainHandItem().get(net.blockflight.registry.ModComponents.WARHEAD);
			return w != null ? w.creativePower() : -1;
		});
	}

	private static WarheadType heldType(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(srv -> {
			Warhead w = srv.getPlayerList().getPlayers().get(0).getMainHandItem().get(net.blockflight.registry.ModComponents.WARHEAD);
			return w != null ? w.type() : null;
		});
	}

	private static void waitForHeldPower(ClientGameTestContext ctx, TestSingleplayerContext world, int power) {
		for (int i = 0; i < 20 && heldPower(world) != power; i++) {
			ctx.waitTicks(1);
		}
	}

	/**
	 * An arrow shot at a piloted drone hovering in mid-air destroys it and sends the pilot back to their body. The drone
	 * is pinned in place from the client every tick (as if hovering) so the arrow can be aimed at it.
	 */
	private void shootDown(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(5);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 3, st.pos.z);
		});
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 0);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		net.minecraft.world.phys.Vec3 seen = world.getServer().computeOnServer(srv -> {
			var d = srv.overworld().getEntity(id);
			return d == null ? null : d.position();
		});
		assertTrue(seen != null && Math.abs(seen.y + net.blockflight.entity.DroneEntity.CENTER_OFFSET - hover.y) < 0.2,
			"the server should see the drone hovering at " + hover + ", saw " + seen);
		ctx.takeScreenshot("24-before-shot");
		// From 4 blocks west, level with the frame, at 3 blocks/tick.
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:arrow %.3f %.3f %.3f {Motion:[3.0d,0.0d,0.0d]}",
			hover.x - 4, hover.y + 0.05, hover.z));
		for (int i = 0; i < 20 && ctx.computeOnClient(mc -> FpvSession.get().active()); i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "the pilot should be back in their body after the drone was shot down");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) == null), "a drone hit by an arrow must be destroyed");
		assertTrue(droneItemsAround(world, hover) == 0, "a drone shot down is wrecked, not dropped as an item");
		ctx.waitTicks(3);
		ctx.takeScreenshot("25-shot-down");
		punchedDroneDrops(ctx, world);

		shootKamikaze(ctx, world, false);
		shootKamikaze(ctx, world, true);
	}

	/**
	 * Hostile ranged mobs shoot down a drone hovering in their sight (bow, crossbow, splash potion, fireballs), and
	 * leave it alone when the server rule is off.
	 */
	private void mobsShootDrones(ClientGameTestContext ctx, TestSingleplayerContext world) {
		// On untouched flat ground away from the craters, then back, so the later steps find things as they were.
		net.minecraft.world.phys.Vec3 home = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).position());
		int awayX = (int) Math.floor(home.x) + 48;
		int awayZ = (int) Math.floor(home.z);
		int surface = world.getServer().computeOnServer(srv -> srv.overworld().getHeight(
			net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, awayX, awayZ));
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %d.5 %d %d.5", awayX, surface, awayZ));
		ctx.waitTicks(20);
		String difficulty = world.getServer().computeOnServer(srv -> srv.overworld().getDifficulty().getSerializedName());
		world.getServer().runCommand("difficulty hard");
		// No spread: from behind, a shot at the middle goes between the props and hits the frame, which brings the drone down.
		world.getServer().runOnServer(srv -> net.blockflight.config.ServerConfig.get().mobAccuracyPercent = 200);
		String[][] mobs = {
			// A helmet so it doesn't burn in the sun.
			{"skeleton", "{equipment:{mainhand:{id:\"minecraft:bow\",count:1},head:{id:\"minecraft:leather_helmet\",count:1}}}"},
			{"pillager", "{equipment:{mainhand:{id:\"minecraft:crossbow\",count:1}}}"},
			{"witch", "{}"},
		};
		for (String[] mob : mobs) {
			int ticks = droneVersusMob(ctx, world, mob[0], mob[1], true);
			System.out.println("[blockflight-test] a " + mob[0] + " shot the drone down after " + ticks + " ticks");
		}
		// Pillagers as a spawn egg makes them (finalizeSpawn: maybe an enchanted crossbow, left-handed, a patrol leader),
		// at a normal drone and a kamikaze, near and low and further and higher.
		for (boolean kamikaze : new boolean[] {false, true}) {
			int t = droneVersusEggPillager(ctx, world, kamikaze, 10, 3);
			System.out.println("[blockflight-test] an egg pillager shot the " + (kamikaze ? "kamikaze" : "drone") + " down (10 out, 3 up) after " + t + " ticks");
			t = droneVersusEggPillager(ctx, world, kamikaze, 18, 8);
			System.out.println("[blockflight-test] an egg pillager shot the " + (kamikaze ? "kamikaze" : "drone") + " down (18 out, 8 up) after " + t + " ticks");
		}
		// A blaze's fireballs spread a few blocks (as at players), so whether one hits the little drone is luck: it must
		// at least shoot at it.
		int ticks = droneVersusMob(ctx, world, "blaze", "{}", true);
		System.out.println("[blockflight-test] a blaze fired at the drone after " + ticks + " ticks");
		world.getServer().runOnServer(srv -> net.blockflight.config.ServerConfig.get().mobsShootDrones = false);
		droneVersusMob(ctx, world, mobs[0][0], mobs[0][1], false);
		world.getServer().runOnServer(srv -> {
			net.blockflight.config.ServerConfig.get().mobsShootDrones = true;
			net.blockflight.config.ServerConfig.get().mobAccuracyPercent = 100;
		});
		world.getServer().runCommand("difficulty " + difficulty);
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f", home.x, home.y, home.z));
		ctx.waitTicks(20);
	}

	/**
	 * Flies a drone, pins it hovering 3 blocks up and summons a mob 10 blocks away. Expecting a shot: waits until the
	 * drone is shot down and returns how long it took. Otherwise checks the drone survives and nothing is fired at it.
	 */
	private int droneVersusMob(ClientGameTestContext ctx, TestSingleplayerContext world, String mob, String nbt, boolean expectShot) {
		enterQuickDeploy(ctx);
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 3, st.pos.z);
		});
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 90);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		int groundY = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition().getY());
		int mx = (int) Math.floor(hover.x) + 10;
		int mz = (int) Math.floor(hover.z);
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:%s %d.5 %d %d.5 %s", mob, mx, groundY, mz, nbt));
		int waited = 0;
		int limit = expectShot ? 300 : 150;
		boolean firesOnly = mob.equals("blaze");
		for (; waited < limit && ctx.computeOnClient(mc -> FpvSession.get().active()); waited++) {
			if (firesOnly && firedAt(world, hover) > 0) {
				break;
			}
			pin.run();
			ctx.waitTicks(1);
		}
		if (firesOnly) {
			assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()) || firedAt(world, hover) > 0,
				"a " + mob + " should fire at the drone within " + limit + " ticks");
			if (ctx.computeOnClient(mc -> FpvSession.get().active())) {
				exitGoggles(ctx);
			}
		} else if (expectShot) {
			assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "a " + mob + " should shoot the drone down within " + limit + " ticks");
			assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) == null), "the drone a " + mob + " shot must be gone");
			ctx.waitTicks(3);
			if (mob.equals("skeleton")) {
				ctx.takeScreenshot("27b-shot-by-skeleton");
			}
		} else {
			assertTrue(ctx.computeOnClient(mc -> FpvSession.get().active()), "with mobsShootDrones off, a " + mob + " must leave the drone alone");
			int fired = firedAt(world, hover);
			assertTrue(fired == 0, "with mobsShootDrones off, nothing should be fired, saw " + fired);
			exitGoggles(ctx);
		}
		world.getServer().runCommand("kill @e[type=minecraft:" + mob + "]");
		world.getServer().runCommand("kill @e[type=#minecraft:arrows]");
		world.getServer().runCommand("kill @e[type=minecraft:small_fireball]");
		world.getServer().runCommand("kill @e[type=item]");
		world.getServer().runCommand("kill @e[type=blockflight:drone]");
		// A blaze's fireballs set the ground alight.
		world.getServer().runCommand(String.format("fill %d %d %d %d %d %d minecraft:air replace minecraft:fire", mx - 16, groundY - 1, mz - 8, mx + 4, groundY + 8, mz + 8));
		ctx.waitTicks(5);
		return waited;
	}

	/**
	 * Flies a normal drone (quick deploy) or a kamikaze, pins it hovering {@code up} blocks up, spawns a pillager
	 * {@code out} blocks away the way a spawn egg does and waits until it shoots the drone down.
	 */
	private int droneVersusEggPillager(ClientGameTestContext ctx, TestSingleplayerContext world, boolean kamikaze, int out, int up) {
		String what = kamikaze ? "kamikaze" : "drone";
		if (kamikaze) {
			net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
			world.getServer().computeOnServer(srv -> spawnKamikaze(srv, base, 3));
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> FpvSession.get().active(), 60);
			ctx.waitTicks(5);
		} else {
			enterQuickDeploy(ctx);
		}
		java.util.UUID id = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + up, st.pos.z);
		});
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 90);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		int groundY = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition().getY());
		net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos((int) Math.floor(hover.x) + out, groundY, (int) Math.floor(hover.z));
		String pillager = world.getServer().computeOnServer(srv -> {
			//? if >=26.1 {
			var p = net.minecraft.world.entity.EntityTypes.PILLAGER.spawn(srv.overworld(), at, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
			//?} else {
			/*var p = net.minecraft.world.entity.EntityType.PILLAGER.spawn(srv.overworld(), at, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
			*///?}
			return p == null ? "none" : p.getMainHandItem() + " " + p.getMainHandItem().getEnchantments() + (p.isLeftHanded() ? " left-handed" : "")
				+ (p.isPatrolLeader() ? " leader" : "");
		});
		System.out.println("[blockflight-test] egg pillager vs " + what + ": " + pillager);
		int waited = 0;
		for (; waited < 300 && ctx.computeOnClient(mc -> FpvSession.get().active()); waited++) {
			pin.run();
			ctx.waitTicks(1);
		}
		boolean shotDown = !ctx.computeOnClient(mc -> FpvSession.get().active());
		if (!shotDown) {
			exitGoggles(ctx);
		}
		int drops = droneItemsAround(world, hover);
		world.getServer().runCommand("kill @e[type=minecraft:pillager]");
		world.getServer().runCommand("kill @e[type=#minecraft:arrows]");
		world.getServer().runCommand("kill @e[type=item]");
		world.getServer().runCommand("kill @e[type=blockflight:drone]");
		ctx.waitTicks(5);
		assertTrue(shotDown, "an egg pillager (" + pillager + ") should shoot the " + what + " down (" + out + " out, " + up + " up) within 300 ticks");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) == null), "the " + what + " the pillager shot must be gone");
		assertTrue(drops == 0, "the " + what + " the pillager shot is wrecked, not dropped as an item, got " + drops);
		return waited;
	}

	/** Drone items lying within 6 blocks of {@code at}. */
	private static int droneItemsAround(TestSingleplayerContext world, net.minecraft.world.phys.Vec3 at) {
		return world.getServer().computeOnServer(srv -> srv.overworld().getEntitiesOfClass(
			net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(6),
			e -> e.getItem().getItem() instanceof net.blockflight.item.DroneItem).size());
	}

	/** A survival player punching a drone knocks it down whole: it drops as an item, unlike one shot down or blown up. */
	private void punchedDroneDrops(ClientGameTestContext ctx, TestSingleplayerContext world) {
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		world.getServer().runCommand("kill @e[type=item]");
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv, base, Frame.FIVE, null, null));
		ctx.waitTicks(3);
		net.minecraft.world.phys.Vec3 at = world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id).position());
		world.getServer().runCommand("gamemode survival @a");
		boolean hit = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = srv.overworld();
			var drone = (net.blockflight.entity.DroneEntity) level.getEntity(id);
			return drone.hurtServer(level, level.damageSources().playerAttack(player), 1);
		});
		world.getServer().runCommand("gamemode creative @a");
		ctx.waitTicks(2);
		int drops = droneItemsAround(world, at);
		System.out.println("[blockflight-test] punched drone: hit " + hit + ", dropped items " + drops);
		assertTrue(hit && world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) == null), "a punch should knock the drone down");
		assertTrue(drops == 1, "a punched drone drops as an item, got " + drops);
		world.getServer().runCommand("kill @e[type=item]");
	}

	/** Projectiles in the air around a hovering drone. */
	private static int firedAt(TestSingleplayerContext world, net.minecraft.world.phys.Vec3 hover) {
		return world.getServer().computeOnServer(srv -> srv.overworld().getEntitiesOfClass(
			net.minecraft.world.entity.projectile.Projectile.class, new net.minecraft.world.phys.AABB(hover, hover).inflate(16)).size());
	}

	/**
	 * Shoots a kamikaze drone hovering in mid-air over a 3x3 dirt pad. With the payload armed it must go off (dirt
	 * breaks, no item); safe, it must just be wrecked: no blast and no item either.
	 */
	private void shootKamikaze(ClientGameTestContext ctx, TestSingleplayerContext world, boolean armed) {
		String what = armed ? "armed kamikaze" : "safe kamikaze";
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).blockPosition());
		int tnt = armed ? 3 : 2;
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnKamikaze(srv, base, tnt));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the " + what);
		net.minecraft.world.phys.Vec3 hover = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new net.minecraft.world.phys.Vec3(st.pos.x, st.pos.y + 3, st.pos.z);
		});
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, -90);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		// A dirt pad 2 blocks under it: an HE blast breaks dirt that far off, stone only where it touches.
		net.minecraft.core.BlockPos pad = net.minecraft.core.BlockPos.containing(hover.x, hover.y - 2, hover.z);
		String padBox = String.format("%d %d %d %d %d %d", pad.getX() - 1, pad.getY(), pad.getZ() - 1, pad.getX() + 1, pad.getY(), pad.getZ() + 1);
		world.getServer().runCommand("fill " + padBox + " minecraft:dirt");
		world.getServer().runCommand("kill @e[type=item]");
		if (armed) {
			ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
			for (int i = 0; i < 20 && !serverPayloadArmed(world, id); i++) {
				pin.run();
				ctx.waitTicks(1);
			}
			assertTrue(serverPayloadArmed(world, id), "the server should learn that the payload is armed");
		} else {
			pin.run();
			ctx.waitTicks(1);
			assertTrue(!serverPayloadArmed(world, id), "the payload should be safe");
		}
		int dirtBefore = world.getServer().computeOnServer(srv -> countAround(srv, pad, net.minecraft.world.level.block.Blocks.DIRT));
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "summon minecraft:arrow %.3f %.3f %.3f {Motion:[3.0d,0.0d,0.0d]}",
			hover.x - 4, hover.y + 0.05, hover.z));
		for (int i = 0; i < 20 && ctx.computeOnClient(mc -> FpvSession.get().active()); i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "the pilot should be back in their body after the " + what + " was shot down");
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id) == null), "a shot " + what + " must be gone");
		int dirtAfter = world.getServer().computeOnServer(srv -> countAround(srv, pad, net.minecraft.world.level.block.Blocks.DIRT));
		int drops = world.getServer().computeOnServer(srv -> srv.overworld().getEntitiesOfClass(
			net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(hover, hover).inflate(6),
			e -> e.getItem().getItem() instanceof net.blockflight.item.DroneItem).size());
		System.out.println("[blockflight-test] shot " + what + ": dirt " + dirtBefore + " -> " + dirtAfter + ", dropped items " + drops);
		if (armed) {
			assertTrue(dirtAfter < dirtBefore, "an armed payload must go off when shot down");
			assertTrue(drops == 0, "a kamikaze that went off must not drop as an item");
		} else {
			assertTrue(dirtAfter == dirtBefore, "a safe payload must not go off");
			assertTrue(drops == 0, "a safe kamikaze shot down is wrecked, not dropped as an item, got " + drops);
		}
		ctx.waitTicks(3);
		ctx.takeScreenshot(armed ? "27-armed-kamikaze-shot" : "26-safe-kamikaze-shot");
		world.getServer().runCommand("kill @e[type=item]");
		world.getServer().runCommand("fill " + padBox + " minecraft:air");
	}

	private static boolean serverPayloadArmed(TestSingleplayerContext world, java.util.UUID id) {
		return world.getServer().computeOnServer(srv ->
			srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity k && k.isPayloadArmed());
	}

	private static int countStoneAround(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos center) {
		return countAround(srv, center, net.minecraft.world.level.block.Blocks.STONE);
	}

	/** How many of the 3x3 blocks level with {@code center} are {@code block}. */
	private static int countAround(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos center, net.minecraft.world.level.block.Block block) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
			if (srv.overworld().getBlockState(p).is(block)) n++;
		}
		return n;
	}

	/** What a crafting grid with a casing and {@code tnt} TNT makes: the warhead's TNT, or a negative number if not that warhead. */
	private static int craftedWarhead(net.minecraft.server.MinecraftServer srv, String casing, WarheadType type, int tnt) {
		java.util.List<net.minecraft.world.item.ItemStack> grid = new java.util.ArrayList<>();
		grid.add(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
			net.minecraft.resources.Identifier.parse(casing))));
		for (int i = 0; i < tnt; i++) {
			grid.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TNT));
		}
		while (grid.size() < 9) {
			grid.add(net.minecraft.world.item.ItemStack.EMPTY);
		}
		var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid);
		var level = srv.overworld();
		var recipe = srv.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
		if (recipe.isEmpty()) {
			return -1;
		}
		//? if >=26.1 {
		net.minecraft.world.item.ItemStack out = recipe.get().value().assemble(input);
		//?} else {
		/*net.minecraft.world.item.ItemStack out = recipe.get().value().assemble(input, level.registryAccess());
		*///?}
		if (!out.is(net.blockflight.registry.ModItems.warhead(type))) {
			return -2;
		}
		return out.getOrDefault(net.blockflight.registry.ModComponents.TNT, -3);
	}

	/** A 5" with a pack and an HE warhead of {@code tnt} TNT, linked to the player's radio. */
	static java.util.UUID spawnKamikaze(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base, int tnt) {
		return spawnDrone(srv, base, Frame.FIVE, Warhead.of(WarheadType.HE, tnt), null);
	}

	/** A drone with a full pack 2.5 blocks east of {@code base}, facing east, linked to the player's radio. */
	private static java.util.UUID spawnDrone(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base, Frame frame,
		@org.jspecify.annotations.Nullable Warhead warhead, java.util.@org.jspecify.annotations.Nullable List<Warhead> dropper) {
		return spawnDrone(srv, new net.minecraft.world.phys.Vec3(base.getX() + 2.5, base.getY() + 1.0, base.getZ() + 0.5), frame, true, warhead, dropper);
	}

	static java.util.UUID spawnDrone(net.minecraft.server.MinecraftServer srv, net.minecraft.world.phys.Vec3 at, Frame frame, boolean battery,
		@org.jspecify.annotations.Nullable Warhead warhead, java.util.@org.jspecify.annotations.Nullable List<Warhead> dropper) {
		var player = srv.getPlayerList().getPlayers().get(0);
		var level = player.level();
		var drone = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		drone.setFrame(frame);
		if (battery) drone.installBattery(1F);
		if (warhead != null) drone.setWarhead(warhead);
		if (dropper != null) drone.setDropper(dropper);
		drone.setPos(at.x, at.y, at.z);
		drone.setInitialYaw(-90);
		drone.setOwner(player.getUUID());
		level.addFreshEntity(drone);
		var radio = net.blockflight.item.RadioItem.activeRadio(player);
		if (radio != null) net.blockflight.item.RadioItem.link(radio, drone);
		return drone.getUUID();
	}

	/** Solid ground under where {@link #spawnKamikaze} puts a drone. */
	private static int countGround(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(base.offset(1, -3, -1), base.offset(4, -1, 1))) {
			if (!srv.overworld().getBlockState(p).isAir()) n++;
		}
		return n;
	}

	private static int countStone(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos base) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(base.offset(5, 0, -2), base.offset(6, 3, 2))) {
			if (srv.overworld().getBlockState(p).is(net.minecraft.world.level.block.Blocks.STONE)) n++;
		}
		return n;
	}

	/** Survival rules: quick deploy refused, place the drone item, radio auto-links, goggles required. */
	private void survival(ClientGameTestContext ctx, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode survival @a");
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a blockflight:drone");
		world.getServer().runCommand("give @a blockflight:radio");
		ctx.waitTicks(5);

		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitTicks(10);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "quick deploy must be refused in survival");

		//? if >=26.1 {
		ctx.getInput().lookAt(0, 70);
		//?} else {
		/*ctx.runOnClient(mc -> {
			mc.player.setYRot(0);
			mc.player.setXRot(70);
		});
		*///?}
		ctx.waitTicks(2);
		ctx.getInput().pressKey(options -> options.keyUse);
		ctx.waitTicks(10);
		ctx.takeScreenshot("13-survival-placed");

		// No goggles yet: refused.
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitTicks(10);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "goggles are required in survival");

		world.getServer().runCommand("item replace entity @a armor.head with blockflight:goggles");
		// A hitbox taller than the entity's used to start inside the ground and sink through it.
		double placedY = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				var stack = player.getInventory().getItem(i);
				if (stack.has(net.blockflight.registry.ModComponents.LINKED_DRONE)
					&& player.level().getEntity(stack.get(net.blockflight.registry.ModComponents.LINKED_DRONE)) instanceof net.blockflight.entity.DroneEntity d) {
					// A new drone has no pack: put in a half-charged one (right-click with it), and break a prop.
					var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
					var held = player.getItemInHand(hand);
					var lipo = new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.LIPO_BATTERY);
					lipo.set(net.blockflight.registry.ModComponents.BATTERY_CHARGE, 0.5F);
					player.setItemInHand(hand, lipo);
					service(d, player);
					player.setItemInHand(hand, held);
					if (!d.hasBattery()) return Double.NaN;
					d.setWear(0.5F, new float[] {1, 0.2F, 1, 1}, 0);
					return d.getY();
				}
			}
			return Double.NaN;
		});
		assertTrue(!Double.isNaN(placedY), "right-clicking the placed drone with a LiPo should put it in");
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(20);
		double[] rest = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().state().pos.y - FpvSession.get().flightProfile().hitboxHeight() / 2, FpvSession.get().state().onGround ? 1 : 0
		});
		System.out.println("[blockflight-test] survival: placed at y " + placedY + ", box bottom after goggles " + rest[0]);
		ctx.takeScreenshot("13b-survival-goggles-on-ground");
		assertTrue(rest[0] > placedY - 0.02 && rest[0] < placedY + 0.1, "the drone must stay on the ground, not sink into it");
		assertTrue(rest[1] == 1, "the drone should be resting on the ground");
		java.util.UUID flying = ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID());
		java.util.UUID linked = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				var stack = player.getInventory().getItem(i);
				if (stack.has(net.blockflight.registry.ModComponents.LINKED_DRONE)) return stack.get(net.blockflight.registry.ModComponents.LINKED_DRONE);
			}
			return null;
		});
		System.out.println("[blockflight-test] survival: flying " + flying + ", radio linked to " + linked);
		assertTrue(flying.equals(linked), "goggles should fly the drone the radio was linked to");
		double[] wear = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().state().batteryCharge, FpvSession.get().state().propHealth[DroneState.FRONT_RIGHT],
			FpvSession.get().wearPersistent() ? 1 : 0});
		System.out.println("[blockflight-test] survival wear: charge " + wear[0] + ", front-right prop " + wear[1] + ", persistent " + wear[2]);
		assertTrue(wear[2] == 1, "survival wear carries over");
		assertTrue(Math.abs(wear[0] - 0.5) < 0.01, "the pack is as the drone was left: " + wear[0]);
		assertTrue(Math.abs(wear[1] - 0.2) < 0.01, "and so are the props: " + wear[1]);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().warning()) == FpvSession.Warning.PROP_DAMAGE, "a broken prop is flagged");
		ctx.takeScreenshot("13c-survival-wear");
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().propHealth[DroneState.FRONT_RIGHT]) < 0.5,
			"in survival, R doesn't fix props");
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
	}

	/** Same loop against a dedicated server: real packet encoding, server validation and entity tracking. */
	private void multiplayer(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		net.blockflight.config.ServerConfig.get().fairPlay = true; // the default; it's the same settings as in the world before
		try (TestDedicatedServerContext server = ctx.worldBuilder().createServer();
			//? if >=26.1 {
			TestDedicatedServerConnection conn = server.connect()) {
			//?} else {
			/*TestServerConnection conn = server.connect()) {
			*///?}
			server.runCommand("gamemode creative @a");
			//? if >=26.1 {
			conn.waitForChunksRender();
			//?} else {
			/*conn.getClientWorld().waitForChunksRender();
			*///?}
			ctx.waitFor(mc -> net.blockflight.client.session.Conditions.fairPlay(), 40); // a player gets the server's rule on joining
			server.runOnServer(FpvClientGameTest::noFairPlay);
			ctx.waitFor(mc -> !net.blockflight.client.session.Conditions.fairPlay(), 40);
			ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
			ctx.waitFor(mc -> FpvSession.get().active(), 100);
			//? if >=26.1 {
			ctx.waitFor(mc -> mc.gui.screen() == null, 200);
			//?} else {
			/*ctx.waitFor(mc -> mc.screen == null, 200);
			*///?}
			System.out.println("[blockflight-test] mp diag: " + ctx.computeOnClient(mc -> "paused=" + mc.isPaused()
				+ " active=" + FpvSession.get().active() + " thr=" + FpvSession.get().input().throttle
				+ " axes=" + java.util.Arrays.toString(JoystickManager.get().axes())
				//? if >=26.1 {
				+ " device=" + JoystickManager.get().active() + " screen=" + mc.gui.screen()));
				//?} else {
				/*+ " device=" + JoystickManager.get().active() + " screen=" + mc.screen));
				*///?}
			double startY = server.computeOnServer(s -> droneY(s));
			ctx.getInput().pressKey(Bindings.key(Action.ARM));
			ctx.waitTicks(2);
			assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed),
				"should arm on the server too, warning: " + ctx.computeOnClient(mc -> FpvSession.get().warning()));
			ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, 0.2f, 0)));
			ctx.waitTicks(40);
			//? if >=26.1 {
			conn.waitForServerboundPackets();
			//?} else {
			/*ctx.waitTicks(5);
			*///?}
			double serverY = server.computeOnServer(s -> droneY(s));
			double clientY = ctx.computeOnClient(mc -> FpvSession.get().state().pos.y);
			System.out.println("[blockflight-test] dedicated server drone y " + startY + " -> " + serverY + " (client " + clientY + ")");
			assertTrue(serverY > startY + 3, "server should follow the pilot's drone");
			assertTrue(Math.abs(serverY - clientY) < 8, "server and client positions should roughly agree");
			ctx.takeScreenshot("12-dedicated-server-fpv");
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 40);
			ctx.waitTicks(60);
			boolean piloted = server.computeOnServer(s -> anyPiloted(s));
			assertTrue(!piloted, "drone must be released when the pilot exits");
			// It was climbing when the goggles came off, so the server drops it: the pilot's copy must follow it down and
			// end up where the server has it (on 1.21.11 it used to hang where the flight left it).
			net.minecraft.world.phys.Vec3 serverPos = null;
			net.minecraft.world.phys.Vec3 clientPos = null;
			for (int i = 0; i < 100; i++) {
				serverPos = server.computeOnServer(FpvClientGameTest::dronePos);
				clientPos = ctx.computeOnClient(mc -> clientDronePos(mc));
				if (serverPos != null && clientPos != null && serverPos.distanceTo(clientPos) < 0.1) break;
				ctx.waitTicks(1);
			}
			System.out.println("[blockflight-test] released drone: server " + serverPos + ", client " + clientPos);
			assertTrue(serverPos != null && clientPos != null && serverPos.distanceTo(clientPos) < 0.1,
				"the pilot's client should show the released drone where the server has it: server " + serverPos + ", client " + clientPos);

			// Freecam on a server: nothing new appears server-side.
			int before = server.computeOnServer(FpvClientGameTest::droneCount);
			ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> FpvSession.get().active(), 40);
			ctx.waitTicks(20);
			assertTrue(server.computeOnServer(FpvClientGameTest::droneCount) == before, "freecam must stay client-side on servers");
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 40);

			// Goggles on while rising in a jump: the server has to hear that the player comes down again. Else it takes them for flying, and kicks them after four seconds.
			server.runCommand("gamemode survival @a");
			ctx.waitTicks(20);
			java.util.function.ToDoubleFunction<net.minecraft.server.MinecraftServer> height = s -> s.getPlayerList().getPlayers().isEmpty() ? -1000 : s.getPlayerList().getPlayers().get(0).getY();
			double ground = server.computeOnServer(height::applyAsDouble);
			ctx.getInput().holdKey(options -> options.keyJump);
			for (int i = 0; i < 20 && server.computeOnServer(height::applyAsDouble) < ground + 0.7; i++) ctx.waitTicks(1);
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.getInput().releaseKey(options -> options.keyJump);
			ctx.waitFor(mc -> FpvSession.get().active(), 40);
			double jumped = server.computeOnServer(height::applyAsDouble) - ground;
			ctx.waitTicks(120);
			double later = server.computeOnServer(height::applyAsDouble) - ground;
			System.out.println("[blockflight-test] goggles on in mid-jump: " + jumped + " blocks up, after 6 s " + later);
			assertTrue(jumped > 0.3, "the goggles should have gone on in mid-jump: " + jumped);
			assertTrue(later > -500, "the server has kicked a pilot whose goggles went on in mid-jump");
			assertTrue(Math.abs(later) < 0.01, "they come down again on the server, too: " + later);
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> !FpvSession.get().active(), 40);

			// Server opts out of freecam.
			server.runOnServer(s -> {
				for (var p : s.getPlayerList().getPlayers()) {
					net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new net.blockflight.network.ModPayloads.ServerRulesS2C(false));
				}
			});
			//? if >=26.1 {
			conn.waitForClientboundPackets();
			//?} else {
			/*ctx.waitTicks(5);
			*///?}
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitTicks(10);
			assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "freecam must be refused when the server disallows it");
			ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
		}
	}

	private static double droneY(net.minecraft.server.MinecraftServer s) {
		for (var level : s.getAllLevels()) {
			for (var e : level.getAllEntities()) {
				if (e instanceof net.blockflight.entity.DroneEntity d) return d.getY();
			}
		}
		return Double.NaN;
	}

	private static net.minecraft.world.phys.Vec3 dronePos(net.minecraft.server.MinecraftServer s) {
		for (var level : s.getAllLevels()) {
			for (var e : level.getAllEntities()) {
				if (e instanceof net.blockflight.entity.DroneEntity d) return d.position();
			}
		}
		return null;
	}

	/** Where the client shows the (one) drone entity. */
	private static net.minecraft.world.phys.Vec3 clientDronePos(net.minecraft.client.Minecraft mc) {
		if (mc.level == null) return null;
		for (var e : mc.level.entitiesForRendering()) {
			if (e instanceof net.blockflight.entity.DroneEntity d) return d.position();
		}
		return null;
	}

	private static boolean anyPiloted(net.minecraft.server.MinecraftServer s) {
		for (var level : s.getAllLevels()) {
			for (var e : level.getAllEntities()) {
				if (e instanceof net.blockflight.entity.DroneEntity d && d.getPilot() != null) return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ 0.6.0

	/** 0.6.0: the creative tab, parts and frames, NO BATTERY, the three warhead types, the dropper, and old drones. */
	private void zeroSix(ClientGameTestContext ctx, TestSingleplayerContext world) {
		creativeTab();
		assembly(world);
		framesAndWarheads(ctx, world);
		noBattery(ctx, world);
		warheadTypes(ctx, world);
		dropper(ctx, world);
	}

	private void creativeTab() {
		java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
		net.blockflight.registry.ModItems.creativeTabItems(items::add);
		// 4 drones, 4 LiPos, props, dropper, 2 VTXs, 3 types x 8 TNT, creative warhead, goggles, radio, 2 jammers, radar, its map, screen and alarm, interceptor and missile,
		// fiber spool, antenna mast and net, direction finder and enemy crew, scout component, dummies with 1 to 8 sand and handheld radar.
		assertTrue(items.size() == 4 + 4 + 2 + 2 + 24 + 1 + 4 + 4 + 2 + 3 + 2 + 1 + 8 + 1, "the Blockflight tab should list 62 items, got " + items.size());
		assertTrue(net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(net.blockflight.registry.ModTabs.MAIN_KEY),
			"the Blockflight tab is registered");
	}

	/** Right-clicking a drone with parts: the right LiPo, warheads within the weight limit, the dropper, taking parts off. */
	private void assembly(TestSingleplayerContext world) {
		String result = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			var held = player.getItemInHand(hand).copy();
			StringBuilder fail = new StringBuilder();
			java.util.function.BiConsumer<Boolean, String> check = (ok, what) -> {
				if (!ok) fail.append(what).append("; ");
			};
			java.util.function.BiConsumer<net.blockflight.entity.DroneEntity, net.minecraft.world.item.ItemStack> use = (d, stack) -> {
				player.setItemInHand(hand, stack);
				service(d, player);
			};
			var d7 = (net.blockflight.entity.DroneEntity) level.getEntity(spawnDrone(srv, player.position().add(3, 0, 0), Frame.SEVEN, false, null, null));
			check.accept(!d7.hasBattery() && d7.getBbWidth() > 0.6F, "a new 7\" has no pack and a 7\" box");
			use.accept(d7, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.LIPO_BATTERY));
			check.accept(!d7.hasBattery(), "a 5\" LiPo must not fit a 7\"");
			use.accept(d7, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.LIPO_BATTERY_7IN));
			check.accept(d7.hasBattery(), "a 7\" LiPo fits");
			use.accept(d7, net.blockflight.item.WarheadItem.stack(Warhead.of(WarheadType.HE, 6)));
			check.accept(!d7.hasPayload(), "1.8 kg is too heavy for a 7\"");
			use.accept(d7, net.blockflight.item.WarheadItem.stack(Warhead.of(WarheadType.HE, 5)));
			check.accept(d7.isKamikaze() && d7.payloadGrams() == 1500, "a 1.5 kg warhead mounts on a 7\"");
			use.accept(d7, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.PAYLOAD_DROPPER));
			check.accept(d7.isKamikaze() && !d7.hasDropper(), "no dropper while a warhead is mounted");
			use.accept(d7, net.minecraft.world.item.ItemStack.EMPTY);
			check.accept(!d7.hasPayload() && d7.hasBattery(), "an empty hand takes the warhead off first");
			use.accept(d7, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.PAYLOAD_DROPPER));
			check.accept(d7.hasDropper() && d7.bombCount() == 0, "a dropper fits");
			for (int i = 0; i < 6; i++) {
				use.accept(d7, net.blockflight.item.WarheadItem.stack(Warhead.of(WarheadType.values()[i % 3], 1)));
			}
			check.accept(d7.bombCount() == 5 && d7.payloadGrams() == 100 + 5 * 300, "the dropper takes 5 warheads, not 6: " + d7.bombCount());
			check.accept(d7.bombType(0) == WarheadType.HE && d7.bombType(1) == WarheadType.THERMAL, "loaded in order");
			use.accept(d7, net.minecraft.world.item.ItemStack.EMPTY);
			check.accept(d7.bombCount() == 4, "an empty hand unloads one warhead");
			var d5 = (net.blockflight.entity.DroneEntity) level.getEntity(spawnDrone(srv, player.position().add(3, 0, 2), Frame.FIVE, true, null, null));
			use.accept(d5, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.PAYLOAD_DROPPER));
			for (int i = 0; i < 4; i++) {
				use.accept(d5, net.blockflight.item.WarheadItem.stack(Warhead.of(WarheadType.HE, 1)));
			}
			check.accept(d5.bombCount() == 3, "a 5\" carries 900 g: 3 one-TNT warheads, got " + d5.bombCount());
			var d3 = (net.blockflight.entity.DroneEntity) level.getEntity(spawnDrone(srv, player.position().add(3, 0, -2), Frame.THREE, true, null, null));
			use.accept(d3, net.blockflight.item.WarheadItem.stack(Warhead.of(WarheadType.HE, 1)));
			use.accept(d3, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.PAYLOAD_DROPPER));
			check.accept(!d3.hasPayload(), "a 3\" carries nothing");
			// Sneak + empty hand: the whole drone, parts and all.
			player.getInventory().clearContent();
			player.setShiftKeyDown(true);
			use.accept(d7, net.minecraft.world.item.ItemStack.EMPTY);
			player.setShiftKeyDown(false);
			net.minecraft.world.item.ItemStack picked = net.minecraft.world.item.ItemStack.EMPTY;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				if (player.getInventory().getItem(i).is(net.blockflight.registry.ModItems.DRONE_7IN)) picked = player.getInventory().getItem(i);
			}
			var load = picked.get(net.blockflight.registry.ModComponents.DROPPER);
			check.accept(d7.isRemoved() && load != null && load.size() == 4 && picked.has(net.blockflight.registry.ModComponents.BATTERY_CHARGE),
				"picked up, the 7\" keeps its pack and loaded dropper");
			d5.discard();
			d3.discard();
			player.getInventory().clearContent();
			player.setItemInHand(hand, held);
			return fail.toString();
		});
		System.out.println("[blockflight-test] assembly: " + (result.isEmpty() ? "ok" : result));
		assertTrue(result.isEmpty(), "assembly: " + result);
		world.getServer().runCommand("give @a blockflight:radio");
	}

	/** Each frame size, and each warhead type and a loaded dropper, side by side. */
	private void framesAndWarheads(ClientGameTestContext ctx, TestSingleplayerContext world) {
		java.util.List<java.util.UUID> ids = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			net.minecraft.world.phys.Vec3 p = player.position();
			java.util.List<java.util.UUID> out = new java.util.ArrayList<>();
			out.add(spawnDrone(srv, p.add(4, 0, -3), Frame.THREE, true, null, null));
			out.add(spawnDrone(srv, p.add(4, 0, -1.5), Frame.FIVE, true, Warhead.of(WarheadType.HE, 3), null));
			out.add(spawnDrone(srv, p.add(4, 0, 0), Frame.SEVEN, true, Warhead.of(WarheadType.THERMAL, 4), null));
			out.add(spawnDrone(srv, p.add(4, 0, 1.8), Frame.TEN, true, Warhead.of(WarheadType.AP, 6), null));
			out.add(spawnDrone(srv, p.add(6, 0, 0), Frame.TEN, true, null,
				java.util.List.of(Warhead.of(WarheadType.HE, 1), Warhead.of(WarheadType.THERMAL, 1), Warhead.of(WarheadType.AP, 1))));
			return out;
		});
		//? if >=26.1 {
		ctx.getInput().lookAt(-90, 35);
		//?} else {
		/*ctx.runOnClient(mc -> {
			mc.player.setYRot(-90);
			mc.player.setXRot(35);
		});
		*///?}
		ctx.waitTicks(10);
		ctx.takeScreenshot("28-frames-and-warheads");
		world.getServer().runOnServer(srv -> ids.forEach(id -> srv.overworld().getEntity(id).discard()));
		ctx.waitTicks(2);
	}

	/** A drone without a LiPo won't arm, in creative too. */
	private void noBattery(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		java.util.UUID id = world.getServer().computeOnServer(srv ->
			spawnDrone(srv, srv.getPlayerList().getPlayers().get(0).position().add(2.5, 0, 0), Frame.SEVEN, false, null, null));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the 7\" without a pack");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().warning()) == FpvSession.Warning.NO_BATTERY, "the OSD says NO BATTERY");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(3);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().state().armed), "no pack, no arming");
		ctx.takeScreenshot("29-no-battery");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		exitGoggles(ctx);
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(id).discard());
	}

	/**
	 * The three warhead types, each set off by the server with zombies around (no AI, 200 health; the damage they take
	 * is read a second after the blast, once the thermobaric wave has landed). HE hurts the zombie in the open far more
	 * than the one behind a wall; a thermobaric charge hurts far more in a room than in the open, also behind a pillar,
	 * pushes a zombie in the open away and blows out a glass window but not stone; an AP jet goes through 3 stone and
	 * hits the zombie behind, but not through obsidian.
	 */
	private void warheadTypes(ClientGameTestContext ctx, TestSingleplayerContext world) {
		// 45 blocks west at ground level, clear of the other tests (the mobs fly 48+ blocks east) and of craters.
		net.minecraft.core.BlockPos base = world.getServer().computeOnServer(srv -> {
			net.minecraft.core.BlockPos p = srv.getPlayerList().getPlayers().get(0).blockPosition();
			return new net.minecraft.core.BlockPos(p.getX() - 45, srv.overworld().getMinY() + 4, p.getZ());
		});
		// HE: zombies 4 blocks east (in the open) and 4 west (behind a 3-high stone wall), no block damage.
		net.minecraft.core.BlockPos he = base.offset(0, 0, 0);
		float[] heHurt = blast(ctx, world, he, false, level -> setBox(level, he.offset(-2, 0, -2), he.offset(-2, 2, 2), net.minecraft.world.level.block.Blocks.STONE),
			Warhead.of(WarheadType.HE, 3), new net.minecraft.world.phys.Vec3(0.5, 1.0, 0.5), new net.minecraft.world.phys.Vec3(0, -1, 0),
			new net.minecraft.world.phys.Vec3(4.5, 0, 0.5), new net.minecraft.world.phys.Vec3(-3.5, 0, 0.5),
			new net.minecraft.world.phys.Vec3(0.5, 0, 8.5)).hurt();
		System.out.println("[blockflight-test] HE: in the open " + heHurt[0] + ", behind the wall " + heHurt[1] + ", 8 blocks out " + heHurt[2]);
		assertTrue(heHurt[0] > 8 && heHurt[0] > 2 * heHurt[1], "HE should hurt the zombie in the open far more than the one behind cover");
		assertTrue(heHurt[2] > 0 && heHurt[2] < 10, "3 TNT only scratches someone 8 blocks out in the open: " + heHurt[2]);

		// HE 3 blocks from three zombies: right behind a glass wall, right behind a stone wall, and in the open. Glass is
		// hardly any cover, whether or not warheads may break it.
		net.minecraft.core.BlockPos pane = base.offset(-40, 0, 0);
		for (boolean breaks : new boolean[] {false, true}) {
			float[] h = blast(ctx, world, pane, breaks, level -> {
				setBox(level, pane.offset(2, 0, -2), pane.offset(2, 3, 2), net.minecraft.world.level.block.Blocks.GLASS);
				setBox(level, pane.offset(-2, 0, -2), pane.offset(-2, 3, 2), net.minecraft.world.level.block.Blocks.STONE);
			}, Warhead.of(WarheadType.HE, 3), new net.minecraft.world.phys.Vec3(0.5, 1.0, 0.5), new net.minecraft.world.phys.Vec3(0, -1, 0),
				new net.minecraft.world.phys.Vec3(3.5, 0, 0.5), new net.minecraft.world.phys.Vec3(-2.5, 0, 0.5), new net.minecraft.world.phys.Vec3(0.5, 0, 3.5)).hurt();
			System.out.println("[blockflight-test] HE (breaks blocks: " + breaks + "): behind glass " + h[0] + ", behind stone " + h[1] + ", in the open " + h[2]);
			assertTrue(h[0] > 0.7 * h[2] && h[0] < h[2], "glass should take only a little off the fragments and the blast");
			assertTrue(h[1] < 0.2 * h[0], "stone is still cover");
		}

		// Thermobaric: a 9x3x9 stone room with a 1x2 window and a 2-wide pillar, the charge by the west wall; the same
		// in the open. The zombies stand 6+ blocks away, past the weak side blast (power 3 reaches 6), so only the
		// fireball reaches them.
		net.minecraft.core.BlockPos room = base.offset(0, 0, 20);
		net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(-3.5, 2.0, 0.5);
		net.minecraft.world.phys.Vec3 far = new net.minecraft.world.phys.Vec3(3.5, 1, 0.5);
		net.minecraft.world.phys.Vec3 hidden = new net.minecraft.world.phys.Vec3(2.5, 1, -2.5);
		float[] inside = blast(ctx, world, room, false, level -> {
			setBox(level, room.offset(-5, 0, -5), room.offset(5, 4, 5), net.minecraft.world.level.block.Blocks.STONE);
			setBox(level, room.offset(-4, 1, -4), room.offset(4, 3, 4), net.minecraft.world.level.block.Blocks.AIR);
			setBox(level, room.offset(5, 1, 0), room.offset(5, 2, 0), net.minecraft.world.level.block.Blocks.AIR); // window
			setBox(level, room.offset(0, 1, -2), room.offset(0, 3, -1), net.minecraft.world.level.block.Blocks.STONE); // pillar
		}, Warhead.of(WarheadType.THERMAL, 3), at, new net.minecraft.world.phys.Vec3(1, 0, 0), far, hidden).hurt();
		net.minecraft.core.BlockPos open = base.offset(0, 0, -20);
		Blasted outside = blast(ctx, world, open, false, level -> {
		}, Warhead.of(WarheadType.THERMAL, 3), at, new net.minecraft.world.phys.Vec3(1, 0, 0), far, new net.minecraft.world.phys.Vec3(-1, 0, 0.5));
		System.out.println("[blockflight-test] thermobaric: in the room " + inside[0] + ", behind the pillar " + inside[1] + ", in the open "
			+ outside.hurt()[0] + "; pushed in the open " + outside.velocity()[1]);
		assertTrue(inside[0] > 2 * outside.hurt()[0], "a thermobaric charge should hurt far more in a room than in the open");
		assertTrue(inside[1] > outside.hurt()[0], "it reaches around the pillar");
		// No-AI zombies don't move, so the push stays in their velocity.
		assertTrue(outside.velocity()[1].x > 0.05, "the wave should push the zombie in the open away from the blast");

		// A 5x3x5 stone room with a glass window, blocks allowed to change: the window blows out, the stone stands.
		net.minecraft.core.BlockPos glass = base.offset(0, 0, -40);
		blast(ctx, world, glass, true, level -> {
			setBox(level, glass.offset(-3, 0, -3), glass.offset(3, 4, 3), net.minecraft.world.level.block.Blocks.STONE);
			setBox(level, glass.offset(-2, 1, -2), glass.offset(2, 3, 2), net.minecraft.world.level.block.Blocks.AIR);
			setBox(level, glass.offset(3, 1, 0), glass.offset(3, 2, 0), net.minecraft.world.level.block.Blocks.GLASS);
		}, Warhead.of(WarheadType.THERMAL, 2), new net.minecraft.world.phys.Vec3(0.5, 2.0, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0));
		boolean[] window = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			// Gone (the wave's fires may have caught in the empty window, so not necessarily air).
			boolean blown = !level.getBlockState(glass.offset(3, 1, 0)).is(net.minecraft.world.level.block.Blocks.GLASS)
				&& !level.getBlockState(glass.offset(3, 2, 0)).is(net.minecraft.world.level.block.Blocks.GLASS);
			boolean stands = level.getBlockState(glass.offset(3, 1, 1)).is(net.minecraft.world.level.block.Blocks.STONE)
				&& level.getBlockState(glass.offset(-3, 2, 0)).is(net.minecraft.world.level.block.Blocks.STONE)
				&& level.getBlockState(glass.offset(0, 4, 0)).is(net.minecraft.world.level.block.Blocks.STONE);
			return new boolean[] {blown, stands};
		});
		System.out.println("[blockflight-test] thermobaric glass window: blown out " + window[0] + ", stone stands " + window[1]);
		assertTrue(window[0], "the thermobaric wave should blow out the glass window");
		assertTrue(window[1], "but not the stone walls");

		// AP: a 3-thick stone wall, a zombie 2 blocks behind it on the axis, one 3.5 behind and 1 off it (in the spall
		// cone, off the jet's line), one as far from the back of the wall but 60° off (outside the cone); then 1 obsidian.
		net.minecraft.core.BlockPos ap = base.offset(0, 0, 40);
		float[] apHurt = blast(ctx, world, ap, true, level -> setBox(level, ap.offset(2, 0, -2), ap.offset(4, 3, 2), net.minecraft.world.level.block.Blocks.STONE),
			Warhead.of(WarheadType.AP, 3), new net.minecraft.world.phys.Vec3(1.85, 1.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0),
			new net.minecraft.world.phys.Vec3(6.5, 0, 0.5), new net.minecraft.world.phys.Vec3(8.5, 0, 1.5), new net.minecraft.world.phys.Vec3(7.0, 0, 3.5)).hurt();
		int holes = world.getServer().computeOnServer(srv -> {
			int n = 0;
			for (int x = 2; x <= 4; x++) {
				if (srv.overworld().getBlockState(ap.offset(x, 1, 0)).isAir()) n++;
			}
			return n;
		});
		int apStone = 60 - world.getServer().computeOnServer(srv -> countSolid(srv, ap.offset(2, 0, -2), ap.offset(4, 3, 2)));
		System.out.println("[blockflight-test] AP spall: in the cone " + apHurt[1] + ", outside it " + apHurt[2] + "; stone broken " + apStone);
		assertTrue(apHurt[1] > apHurt[2] + 3, "the spall cone should hit the zombie in it, not the one beside it");
		assertTrue(apStone >= 8, "crater, hole and scab: more than a 1-wide hole");
		screenshotFrom(ctx, world, ap.offset(-2, 0, -3), -50, 5, "29b-ap-entry");
		screenshotFrom(ctx, world, ap.offset(10, 0, 4), 126, 5, "29c-ap-exit");
		net.minecraft.core.BlockPos obs = base.offset(0, 0, 52);
		float[] obsHurt = blast(ctx, world, obs, true, level -> setBox(level, obs.offset(2, 0, -2), obs.offset(2, 3, 2), net.minecraft.world.level.block.Blocks.OBSIDIAN),
			Warhead.of(WarheadType.AP, 3), new net.minecraft.world.phys.Vec3(1.85, 1.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0),
			new net.minecraft.world.phys.Vec3(6.5, 0, 0.5)).hurt();
		boolean obsidianStands = world.getServer().computeOnServer(srv ->
			srv.overworld().getBlockState(obs.offset(2, 1, 0)).is(net.minecraft.world.level.block.Blocks.OBSIDIAN));
		System.out.println("[blockflight-test] AP: behind 3 stone " + apHurt[0] + " (hole " + holes + "/3), behind obsidian " + obsHurt[0]);
		assertTrue(apHurt[0] > 25, "the AP jet should hit the zombie behind 3 stone (5 x power 6, less its armor)");
		assertTrue(holes == 3, "and punch a hole through the wall");
		assertTrue(obsHurt[0] < 1 && obsidianStands, "obsidian stops the jet");

		// AP into 6-thick walls of stone and of iron (same blast resistance, but iron is harder): 3 TNT go 3 blocks deep into
		// stone, 1 into iron.
		int[][] walls = new int[2][];
		for (int i = 0; i < 2; i++) {
			boolean iron = i == 1;
			net.minecraft.core.BlockPos thick = base.offset(-40, 0, iron ? 60 : 30);
			blast(ctx, world, thick, true, level -> setBox(level, thick.offset(2, 0, -3), thick.offset(7, 4, 3),
				iron ? net.minecraft.world.level.block.Blocks.IRON_BLOCK : net.minecraft.world.level.block.Blocks.STONE),
				Warhead.of(WarheadType.AP, 3), new net.minecraft.world.phys.Vec3(1.85, 2.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0));
			walls[i] = world.getServer().computeOnServer(srv -> {
				int deep = 0;
				while (deep < 6 && srv.overworld().getBlockState(thick.offset(2 + deep, 2, 0)).isAir()) deep++;
				return new int[] {deep, 6 * 5 * 7 - countSolid(srv, thick.offset(2, 0, -3), thick.offset(7, 4, 3))};
			});
			screenshotFrom(ctx, world, thick.offset(-2, 0, -3), -50, 0, iron ? "29f-ap-iron" : "29e-ap-stone");
		}
		System.out.println("[blockflight-test] AP 3 TNT: stone " + walls[0][0] + " deep, " + walls[0][1] + " broken; iron " + walls[1][0] + " deep, "
			+ walls[1][1] + " broken");
		assertTrue(walls[0][0] == 3 && walls[1][0] == 1, "iron should hold better than stone");
		assertTrue(walls[0][1] >= 3 * walls[1][1], "and lose far fewer blocks");

		// HE into a 2-thick stone wall, with a glass wall 7 blocks behind the blast: the stone barely cracks, the
		// fragments shatter some of the glass.
		net.minecraft.core.BlockPos heWall = base.offset(0, 0, -64);
		blast(ctx, world, heWall, true, level -> {
			setBox(level, heWall.offset(2, 0, -2), heWall.offset(3, 3, 2), net.minecraft.world.level.block.Blocks.STONE);
			setBox(level, heWall.offset(-5, 0, -3), heWall.offset(-5, 3, 3), net.minecraft.world.level.block.Blocks.GLASS);
		}, Warhead.of(WarheadType.HE, 3), new net.minecraft.world.phys.Vec3(1.85, 1.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0));
		int heStone = 40 - world.getServer().computeOnServer(srv -> countSolid(srv, heWall.offset(2, 0, -2), heWall.offset(3, 3, 2)));
		int heGlass = 28 - world.getServer().computeOnServer(srv -> countSolid(srv, heWall.offset(-5, 0, -3), heWall.offset(-5, 3, 3)));
		System.out.println("[blockflight-test] HE blocks: stone broken " + heStone + " (AP " + apStone + "), glass shattered " + heGlass + "/28");
		assertTrue(heStone >= 1 && heStone <= 2, "a 3-TNT HE only cracks the stone where it hits");
		assertTrue(heStone * 3 < apStone, "AP breaks far more stone than HE");
		assertTrue(heGlass > 0 && heGlass < 28, "fragments shatter some of the glass");
		screenshotFrom(ctx, world, heWall.offset(-2, 0, -3), -50, 5, "29d-he-wall");

		// Creative power 500, far from everything: the block maths is ours and the vanilla blast is capped, so the server
		// thread doesn't stall (a vanilla power-500 explosion took 17 s here).
		for (WarheadType type : new WarheadType[] {WarheadType.HE, WarheadType.AP}) {
			net.minecraft.core.BlockPos big = base.offset(-80, 0, type == WarheadType.HE ? -30 : 30);
			blast(ctx, world, big, true, level -> setBox(level, big.offset(2, 0, -2), big.offset(4, 3, 2), net.minecraft.world.level.block.Blocks.STONE),
				Warhead.creative(type, 500), new net.minecraft.world.phys.Vec3(1.85, 1.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0));
			System.out.println("[blockflight-test] " + type.id + " power 500 detonate: " + lastDetonateMs + " ms on the server thread");
			assertTrue(lastDetonateMs < 1000, type.id + " power 500 took " + lastDetonateMs + " ms");
		}
		// The biggest hole there is: AP 500 into a hill of stone.
		net.minecraft.core.BlockPos hill = base.offset(-80, 0, 70);
		blast(ctx, world, hill, true, level -> setBox(level, hill.offset(2, 0, -11), hill.offset(41, 16, 11), net.minecraft.world.level.block.Blocks.STONE),
			Warhead.creative(WarheadType.AP, 500), new net.minecraft.world.phys.Vec3(1.85, 8.5, 0.5), new net.minecraft.world.phys.Vec3(1, 0, 0));
		int dug = 40 * 17 * 23 - world.getServer().computeOnServer(srv -> countSolid(srv, hill.offset(2, 0, -11), hill.offset(41, 16, 11)));
		System.out.println("[blockflight-test] AP power 500 into a stone hill: " + dug + " blocks in " + lastDetonateMs + " ms on the server thread");
		assertTrue(lastDetonateMs < 1000, "AP 500 into stone took " + lastDetonateMs + " ms");
		assertTrue(dug > 1500, "AP 500 should dig a big hole, broke " + dug);
		screenshotFrom(ctx, world, hill.offset(-14, 0, 6), -115, -15, "29g-ap-500-stone");
	}

	/** Takes a screenshot standing at {@code feet} facing yaw/pitch, then puts the player back where they were. */
	private static void screenshotFrom(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos feet, float yaw, float pitch,
		String name) {
		double[] back = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0);
			return new double[] {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
		});
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %d %.2f %.1f %.1f", feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, pitch));
		ctx.waitTicks(40);
		ctx.takeScreenshot(name);
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f %.1f %.1f", back[0], back[1], back[2], back[3], back[4]));
		ctx.waitTicks(5);
	}

	/** How long the last {@link #blast}'s detonate call took on the server thread. */
	private static volatile long lastDetonateMs;

	/** What a test blast did to each zombie: the damage it took and the velocity it was left with. */
	private record Blasted(float[] hurt, net.minecraft.world.phys.Vec3[] velocity) {
	}

	/**
	 * Clears a 25x8x25 area at {@code origin} (stone floor under it), builds in it, puts no-AI zombies at the given
	 * offsets, sets off the warhead at {@code at} (offset) along {@code axis}, waits a second for the thermobaric wave
	 * (worked out off the server thread, then one pulse per tick) and returns what each zombie got.
	 */
	private static Blasted blast(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.core.BlockPos origin, boolean breakBlocks,
		java.util.function.Consumer<net.minecraft.server.level.ServerLevel> build, Warhead warhead, net.minecraft.world.phys.Vec3 at,
		net.minecraft.world.phys.Vec3 axis, net.minecraft.world.phys.Vec3... zombies) {
		java.util.List<net.minecraft.world.entity.LivingEntity> z = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			setBox(level, origin.offset(-12, -1, -12), origin.offset(12, -1, 12), net.minecraft.world.level.block.Blocks.STONE);
			setBox(level, origin.offset(-12, 0, -12), origin.offset(12, 7, 12), net.minecraft.world.level.block.Blocks.AIR);
			build.accept(level);
			java.util.List<net.minecraft.world.entity.LivingEntity> spawned = new java.util.ArrayList<>();
			for (net.minecraft.world.phys.Vec3 o : zombies) {
				//? if >=26.1 {
				var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				//?} else {
				/*var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				*///?}
				zombie.setNoAi(true);
				// A carved pumpkin keeps the daylight from setting it alight (1 random damage) and gives no armor.
				zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
					new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARVED_PUMPKIN));
				zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
				zombie.setHealth(200);
				zombie.setPos(origin.getX() + o.x, origin.getY() + o.y, origin.getZ() + o.z);
				level.addFreshEntity(zombie);
				spawned.add(zombie);
			}
			var cfg = net.blockflight.config.ServerConfig.get();
			boolean saved = cfg.kamikazeBreaksBlocks;
			cfg.kamikazeBreaksBlocks = breakBlocks;
			var source = net.blockflight.registry.ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			net.minecraft.world.phys.Vec3 point = new net.minecraft.world.phys.Vec3(origin.getX() + at.x, origin.getY() + at.y, origin.getZ() + at.z);
			source.setPos(point.x, point.y, point.z);
			long t0 = System.nanoTime();
			net.blockflight.server.WarheadEffects.detonate(level, warhead, source, null, point, axis);
			lastDetonateMs = (System.nanoTime() - t0) / 1_000_000;
			cfg.kamikazeBreaksBlocks = saved;
			return spawned;
		});
		ctx.waitTicks(20);
		return world.getServer().computeOnServer(srv -> {
			float[] hurt = new float[z.size()];
			net.minecraft.world.phys.Vec3[] velocity = new net.minecraft.world.phys.Vec3[z.size()];
			for (int i = 0; i < z.size(); i++) {
				hurt[i] = 200 - z.get(i).getHealth();
				velocity[i] = z.get(i).getDeltaMovement();
				z.get(i).discard();
			}
			srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), "kill @e[type=item]");
			return new Blasted(hurt, velocity);
		});
	}

	static void setBox(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos a, net.minecraft.core.BlockPos b,
		net.minecraft.world.level.block.Block block) {
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(a, b)) {
			level.setBlock(p, block.defaultBlockState(), 2);
		}
	}

	/**
	 * Payload dropper on a 10": the down camera with the impact marker, Drop releases one live warhead that goes off where
	 * it lands, the drone gets lighter at once; nothing drops while the payload is safe.
	 */
	private void dropper(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		// At a set height: the player may be standing at the bottom of an earlier crater, on bedrock.
		net.minecraft.core.BlockPos area = world.getServer().computeOnServer(srv -> {
			net.minecraft.core.BlockPos p = srv.getPlayerList().getPlayers().get(0).blockPosition();
			return new net.minecraft.core.BlockPos(p.getX(), srv.overworld().getMinY() + 4, p.getZ() + 14);
		});
		world.getServer().runCommand(fill(area.offset(-4, 0, -4), area.offset(4, 15, 4), "minecraft:air"));
		world.getServer().runCommand(fill(area.offset(-4, -3, -4), area.offset(4, -1, 4), "minecraft:stone"));
		java.util.UUID id = world.getServer().computeOnServer(srv -> spawnDrone(srv,
			new net.minecraft.world.phys.Vec3(area.getX() + 0.5, area.getY(), area.getZ() + 0.5), Frame.TEN, true, null,
			// The first one out is a 2-TNT HE (power 4, breaks stone like TNT); from 12 blocks up its blast (8) and
			// fragments (10) don't reach the drone.
			java.util.List.of(Warhead.of(WarheadType.HE, 2), Warhead.of(WarheadType.HE, 1), Warhead.of(WarheadType.THERMAL, 1))));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().drone().getUUID()).equals(id), "should fly the 10\" with the dropper");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().hasDropper() && FpvSession.get().drone().bombCount() == 3), "3 warheads loaded");
		double massBefore = ctx.computeOnClient(mc -> FpvSession.get().flightProfile().massGrams);
		assertTrue(massBefore == 2000 + 100 + 1200, "a 10\" with a dropper and 4 TNT of warheads weighs 3300 g, got " + massBefore);
		net.minecraft.world.phys.Vec3 hover = new net.minecraft.world.phys.Vec3(area.getX() + 0.5, area.getY() + 12, area.getZ() + 0.5);
		Runnable pin = () -> ctx.runOnClient(mc -> {
			if (FpvSession.get().active()) FpvSession.get().state().resetAt(hover.x, hover.y, hover.z, 0);
		});
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		// Safe: Drop does nothing.
		ctx.getInput().pressKey(Bindings.key(Action.DROP));
		for (int i = 0; i < 5; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(serverBombs(world, id) == 3, "nothing drops while the payload is safe");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		for (int i = 0; i < 20 && !serverPayloadArmed(world, id); i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(serverPayloadArmed(world, id), "the server should learn that the payload is armed");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().cameraDown()), "Z points the camera down");
		double[] marker = ctx.computeOnClient(mc -> net.blockflight.client.render.OsdData.fromSession(FpvSession.get()).dropPoint);
		assertTrue(marker != null && Math.abs(marker[1] - area.getY()) < 0.3 && Math.abs(marker[0] - hover.x) < 0.5,
			"the impact marker should sit on the ground under the drone, got " + java.util.Arrays.toString(marker));
		pin.run();
		ctx.waitTicks(2);
		ctx.takeScreenshot("30-dropper-down-camera");
		int groundBefore = world.getServer().computeOnServer(srv -> countSolid(srv, area.offset(-2, -3, -2), area.offset(2, -1, 2)));
		ctx.getInput().pressKey(Bindings.key(Action.DROP));
		for (int i = 0; i < 20 && serverBombs(world, id) != 2; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		assertTrue(serverBombs(world, id) == 2, "Drop releases one warhead");
		for (int i = 0; i < 10; i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		double massAfter = ctx.computeOnClient(mc -> FpvSession.get().flightProfile().massGrams);
		assertTrue(massAfter == 2700, "the pilot's client flies 600 g lighter at once, got " + massAfter);
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getEntity(id)) != null, "the drone is still there");
		for (int i = 0; i < 80 && world.getServer().computeOnServer(srv -> countBombs(srv, area) > 0); i++) {
			pin.run();
			ctx.waitTicks(1);
		}
		int groundAfter = world.getServer().computeOnServer(srv -> countSolid(srv, area.offset(-2, -3, -2), area.offset(2, -1, 2)));
		System.out.println("[blockflight-test] dropper: ground " + groundBefore + " -> " + groundAfter);
		assertTrue(world.getServer().computeOnServer(srv -> countBombs(srv, area)) == 0, "the dropped warhead should have gone off");
		assertTrue(groundAfter < groundBefore, "it goes off where it lands");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_DOWN));
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(2);
		exitGoggles(ctx);
		world.getServer().runOnServer(srv -> srv.overworld().getEntity(id).discard());
	}

	private static int serverBombs(TestSingleplayerContext world, java.util.UUID id) {
		return world.getServer().computeOnServer(srv ->
			srv.overworld().getEntity(id) instanceof net.blockflight.entity.DroneEntity d ? d.bombCount() : -1);
	}

	private static int countBombs(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos area) {
		return srv.overworld().getEntitiesOfClass(net.blockflight.entity.DroppedWarheadEntity.class,
			new net.minecraft.world.phys.AABB(area).inflate(16)).size();
	}

	private static int countSolid(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos a, net.minecraft.core.BlockPos b) {
		int n = 0;
		for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(a, b)) {
			if (!srv.overworld().getBlockState(p).isAir()) n++;
		}
		return n;
	}

	static void assertTrue(boolean cond, String msg) {
		if (!cond) throw new AssertionError(msg);
	}

	// ------------------------------------------------------------------ 0.4.0

	private void zeroFour(ClientGameTestContext ctx, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode creative @a");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		modMenuAndScreens(ctx, world);
		serverFrames(ctx, world);
		battery(ctx);
		props(ctx, world);
		vtx(ctx, world);
		signalMaterials(ctx, world);
		farSounds(ctx, world);
		wind(ctx, world);
		gpsRescue(ctx);
		jammer(ctx, world);
		spectating(ctx, world);
		radar(ctx, world);
		InterceptorTest.run(ctx, world);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
	}

	/**
	 * The server changes the 5" frame (0.6.1): drone entities fly the new hardware with the pilot's own camera and rates,
	 * and the Server Rules screen opens the frame.
	 */
	private void serverFrames(ClientGameTestContext ctx, TestSingleplayerContext world) {
		String json = world.getServer().computeOnServer(srv -> net.blockflight.config.ServerConfig.get().toJson());
		com.google.gson.JsonObject changed = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
		com.google.gson.JsonObject five = changed.getAsJsonObject("frames").getAsJsonObject("5in");
		five.addProperty("massGrams", 800);
		five.addProperty("maxPayloadGrams", 1200);
		five.addProperty("waterproof", true);
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetRulesC2S(changed.toString())));
		ctx.waitFor(mc -> Frame.FIVE.hardware().massGrams == 800, 40);
		assertTrue(world.getServer().computeOnServer(srv -> net.blockflight.config.ServerConfig.get().frames.get("5in").maxPayloadGrams) == 1200,
			"the server saved the 5\" payload limit");
		assertTrue(ctx.computeOnClient(mc -> Frame.FIVE.maxPayloadGrams()) == 1200, "the client has the 5\" payload limit");

		enterQuickDeploy(ctx);
		double[] flown = ctx.computeOnClient(mc -> {
			net.blockflight.physics.DroneProfile p = FpvSession.get().flightProfile();
			return new double[] {p.massGrams, p.waterproof ? 1 : 0, p.cameraAngle - ProfileStore.active().cameraAngle};
		});
		assertTrue(flown[0] == 800 && flown[1] == 1, "a 5\" drone flies the server's hardware, got " + flown[0] + " g, waterproof " + flown[1]);
		assertTrue(flown[2] == 0, "the pilot keeps their own camera angle");
		exitGoggles(ctx);

		ctx.setScreen(() -> new ServerRulesScreen(null));
		ctx.waitFor(mc -> net.blockflight.client.render.Gfx.screen() instanceof ServerRulesScreen r && r.loaded(), 100);
		ctx.runOnClient(mc -> ((ServerRulesScreen) net.blockflight.client.render.Gfx.screen()).openFrame(Frame.FIVE));
		ctx.waitFor(mc -> net.blockflight.client.render.Gfx.screen() instanceof net.blockflight.client.screen.FrameRulesScreen, 20);
		ctx.waitTicks(3);
		ctx.takeScreenshot("43b-server-rules-5in-frame");
		ctx.setScreen(() -> null);

		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetRulesC2S(json)));
		ctx.waitFor(mc -> Frame.FIVE.hardware().massGrams == 650 && Frame.FIVE.maxPayloadGrams() == 900, 40);
	}

	/** Stick position (-1..1) that gives the motor output this profile hovers at. */
	private static float hoverStick(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> {
			net.blockflight.physics.DroneProfile p = ProfileStore.active();
			return (float) (net.blockflight.physics.GpsRescue.stickFor(net.blockflight.physics.DronePhysics.hoverMotorFraction(p), p) * 2 - 1);
		});
	}

	static void enterQuickDeploy(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.getInput().pressKey(Bindings.key(Action.QUICK_DEPLOY));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(5);
	}

	static void exitGoggles(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
		ctx.waitTicks(3);
	}

	private static FpvSession.Warning warning(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> FpvSession.get().warning());
	}

	/** Mod Menu opens the K menu; screenshots of the new screens; a rule change reaches the server and back. */
	private void modMenuAndScreens(ClientGameTestContext ctx, TestSingleplayerContext world) {
		String screenClass = ctx.computeOnClient(mc -> {
			try {
				Object api = net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class).stream()
					.filter(c -> c.getProvider().getMetadata().getId().equals("blockflight")).findFirst().orElseThrow().getEntrypoint();
				Object factory = api.getClass().getMethod("getModConfigScreenFactory").invoke(api);
				Class<?> type = Class.forName("com.terraformersmc.modmenu.api.ConfigScreenFactory");
				Object screen = type.getMethod("create", net.minecraft.client.gui.screens.Screen.class).invoke(factory, (Object) null);
				return screen.getClass().getName();
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		assertTrue(screenClass.equals(FpvMenuScreen.class.getName()), "Mod Menu's Configure button should open the Blockflight menu, got " + screenClass);

		ctx.setScreen(() -> SettingsScreens.battery(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("40-battery-props");
		ctx.setScreen(() -> SettingsScreens.video(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("41-video-failsafe");
		ctx.setScreen(() -> SettingsScreens.wind(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("42-wind");
		ctx.setScreen(() -> new ServerRulesScreen(null));
		ctx.waitFor(mc -> net.blockflight.client.render.Gfx.screen() instanceof ServerRulesScreen r && r.loaded(), 100);
		assertTrue(ctx.computeOnClient(mc -> net.blockflight.client.render.Gfx.screen() instanceof ServerRulesScreen r && r.editable()),
			"the singleplayer host may change the server rules");
		ctx.waitTicks(3);
		ctx.takeScreenshot("43-server-rules");
		ctx.setScreen(() -> null);

		// A rule change from the screen's packet: saved on the server and sent back to the client.
		String json = world.getServer().computeOnServer(srv -> net.blockflight.config.ServerConfig.get().toJson());
		assertTrue(json.contains("\"allowSpectating\":true"), json);
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetRulesC2S(json.replace("\"allowSpectating\":true", "\"allowSpectating\":false"))));
		ctx.waitFor(mc -> FpvSession.get().rules2() != null && !FpvSession.get().rules2().allowSpectating(), 40);
		assertTrue(!world.getServer().computeOnServer(srv -> net.blockflight.config.ServerConfig.get().allowSpectating), "the server took the change");
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new net.blockflight.network.ModPayloads.SetRulesC2S(json)));
		ctx.waitFor(mc -> FpvSession.get().rules2().allowSpectating(), 40);
	}

	/** A nearly flat pack warns, cuts the motors when it's empty, refuses to arm; R gives a fresh one (creative). */
	private void battery(ClientGameTestContext ctx) {
		enterQuickDeploy(ctx);
		ctx.runOnClient(mc -> net.blockflight.physics.Battery.setCharge(FpvSession.get().state(), 0.02));
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "arms on a low pack");
		float hover = hoverStick(ctx);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, hover + 0.1f, 0)));
		ctx.waitTicks(10);
		assertTrue(warning(ctx) == FpvSession.Warning.LAND_NOW, "a nearly flat pack says LAND NOW, got " + warning(ctx));
		ctx.takeScreenshot("44-battery-land-now");
		ctx.waitFor(mc -> FpvSession.get().state().batteryEmpty, 20 * 30);
		ctx.waitTicks(2);
		double[] st = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().state().armed ? 1 : 0, FpvSession.get().state().batteryDrawnMah, FpvSession.get().state().batteryVoltage});
		System.out.println("[blockflight-test] battery empty after " + st[1] + " mAh at " + st[2] + " V");
		assertTrue(st[0] == 0, "an empty pack disarms");
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.waitTicks(30);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().state().armed), "an empty pack can't arm");
		assertTrue(warning(ctx) == FpvSession.Warning.BATTERY_EMPTY, "BATTERY EMPTY, got " + warning(ctx));
		ctx.takeScreenshot("45-battery-empty");
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().batteryCharge == 1 && !FpvSession.get().state().batteryEmpty),
			"R gives a fresh pack in creative");
		exitGoggles(ctx);
	}

	/** A broken prop is flagged and R fixes it (creative); on the ground, Spare Props and a LiPo Battery service a drone. */
	private void props(ClientGameTestContext ctx, TestSingleplayerContext world) {
		enterQuickDeploy(ctx);
		ctx.runOnClient(mc -> {
			FpvSession.get().state().propHealth[DroneState.FRONT_RIGHT] = 0.2;
			FpvSession.get().state().propHealth[DroneState.FRONT_LEFT] = 0.6;
			net.blockflight.physics.Battery.setCharge(FpvSession.get().state(), 0.5);
		});
		ctx.waitTicks(3);
		assertTrue(warning(ctx) == FpvSession.Warning.PROP_DAMAGE, "PROP DAMAGE, got " + warning(ctx));
		ctx.takeScreenshot("46-prop-damage");
		// Everyone sees the damage: the server syncs it to the drone entity.
		ctx.waitTicks(5);
		float synced = ctx.computeOnClient(mc -> FpvSession.get().drone().syncedPropHealth(DroneState.FRONT_RIGHT));
		System.out.println("[blockflight-test] synced front-right prop " + synced);
		assertTrue(Math.abs(synced - 0.2) < 0.01, "the drone entity carries the prop damage: " + synced);
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.waitTicks(5);
		ctx.takeScreenshot("46b-prop-damage-chase");
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.getInput().pressKey(Bindings.key(Action.CAMERA_VIEW));
		ctx.waitTicks(2);
		// Goggles off and on again, in creative: the props and the pack are as they were.
		int droneId = ctx.computeOnClient(mc -> FpvSession.get().drone().getId());
		exitGoggles(ctx);
		ctx.runOnClient(mc -> net.blockflight.client.net.ClientNet.send(new net.blockflight.network.ModPayloads.EnterFpvC2S(droneId)));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(5);
		double[] again = ctx.computeOnClient(mc -> new double[] {FpvSession.get().drone().getId(),
			FpvSession.get().state().propHealth[DroneState.FRONT_RIGHT], FpvSession.get().state().batteryCharge});
		System.out.println("[blockflight-test] creative re-entry: drone " + (int) again[0] + " (was " + droneId + "), front-right "
			+ again[1] + ", pack " + again[2]);
		assertTrue((int) again[0] == droneId, "flying the same drone again");
		assertTrue(Math.abs(again[1] - 0.2) < 0.01, "the damaged prop is still damaged after goggles off and on: " + again[1]);
		assertTrue(Math.abs(again[2] - 0.5) < 0.01, "and the pack is as it was: " + again[2]);
		ctx.getInput().pressKey(Bindings.key(Action.RESET));
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().worstPropHealth()) == 1, "R fits new props in creative");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().batteryCharge) == 1, "and a fresh pack");
		hearing(ctx);
		motorSounds(ctx);
		exitGoggles(ctx);

		world.getServer().runCommand("gamemode survival @a");
		ctx.waitTicks(2);
		float[] r = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			net.blockflight.entity.DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(player.getX() + 2, player.getY(), player.getZ());
			level.addFreshEntity(d);
			d.installBattery(1F);
			d.setWear(0.3F, new float[] {1, 0.2F, 1, 1}, 0);
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.SPARE_PROPS, 3));
			service(d, player);
			float worst = 1;
			for (float h : d.propHealth()) worst = Math.min(worst, h);
			float left = player.getItemInHand(hand).getCount();
			player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.LIPO_BATTERY));
			service(d, player);
			float droneCharge = d.batteryCharge();
			float heldCharge = net.blockflight.item.BatteryItem.charge(player.getItemInHand(hand));
			player.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
			d.discard();
			return new float[] {worst, left, droneCharge, heldCharge};
		});
		world.getServer().runCommand("gamemode creative @a");
		System.out.println("[blockflight-test] service: props " + r[0] + ", spares left " + r[1] + ", drone pack " + r[2] + ", old pack " + r[3]);
		assertTrue(r[0] == 1, "Spare Props fix all four props");
		assertTrue(r[1] == 2, "and one set is used up");
		assertTrue(r[2] == 1, "a full LiPo goes into the drone");
		assertTrue(Math.abs(r[3] - 0.3) < 1e-4, "and the drone's 30% pack comes back");
	}

	/**
	 * "Hear from": with Pilot the listener stays at the pilot's head while flying, with Drone it follows the camera. (No
	 * audio device here, so the sound engine never moves its listener: this checks what the mixin would hand it.)
	 */
	private void hearing(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> ClientConfig.get().hearing = ClientConfig.Hearing.PILOT);
		ctx.waitTicks(2);
		double[] h = ctx.computeOnClient(mc -> new double[] {FpvSession.hearFromPilot() ? 1 : 0,
			FpvSession.get().pilotEye(1F).distanceTo(mc.player.getEyePosition(1F)),
			FpvSession.get().pilotLook().distanceTo(mc.player.getViewVector(1F)),
			FpvSession.get().pilotUp().dot(FpvSession.get().pilotLook())});
		System.out.println("[blockflight-test] hearing: pilot " + h[0] + ", eye off by " + h[1] + ", look off by " + h[2] + ", up.look " + h[3]);
		assertTrue(h[0] == 1, "Hear from: Pilot applies while flying");
		// Minecraft's sin/cos are table lookups, good to about 1e-4.
		assertTrue(h[1] < 1e-6 && h[2] < 1e-3 && Math.abs(h[3]) < 1e-3, "the ears are the pilot's head");
		ctx.runOnClient(mc -> ClientConfig.get().hearing = ClientConfig.Hearing.DRONE);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.hearFromPilot()), "Hear from: Drone follows the camera");
	}

	/**
	 * Motor sounds: each frame's four loops (assets/blockflight/sounds.json) load with their files and carry as far as MotorSound says, a 3" still at half volume
	 * 20 blocks away and bigger frames further. (Minecraft fades a sound linearly to silence at its range, fixed when it starts.)
	 */
	private void motorSounds(ClientGameTestContext ctx) {
		int last = 0;
		for (Frame frame : Frame.values()) {
			int range = ctx.computeOnClient(mc -> net.blockflight.client.sound.DroneSounds.motorRange(frame));
			for (int kind = 0; kind < 4; kind++) {
				boolean high = kind % 2 == 1;
				boolean onboard = kind / 2 == 1;
				String file = "motor_" + frame.id + (high ? "_high_" : "_low_") + (onboard ? "onboard" : "outside");
				String found = ctx.computeOnClient(mc -> {
					var sounds = mc.getSoundManager().getSoundEvent(net.blockflight.client.sound.DroneSounds.motorEvent(frame, high, onboard).location());
					if (sounds == null) return "no event";
					var sound = sounds.getSound(net.minecraft.util.RandomSource.create(1));
					boolean there = mc.getResourceManager().getResource(sound.getPath()).isPresent();
					//? if >=26.1 {
					int reach = (int) sound.getAttenuationDistance(0F);
					//?} else {
					/*int reach = sound.getAttenuationDistance();
					*///?}
					return sound.getLocation() + " " + reach + (there ? "" : " (no file)");
				});
				assertTrue(found.equals("blockflight:" + file + " " + range), "motor sound " + file + ": " + found);
			}
			System.out.println("[blockflight-test] motor sound " + frame.id + ": four loops, range " + range);
			assertTrue(range > last, frame.id + " carries further than the smaller frame");
			last = range;
		}
		assertTrue(net.blockflight.client.sound.DroneSounds.motorRange(Frame.THREE) >= 40, "a 3\" is at half volume or more 20 blocks away");
	}

	/**
	 * Video transmitters: the same wall costs a 1.3 GHz VTX far less signal than the 5"'s stock 400 mW; a part that isn't
	 * better than the frame's own is refused; an empty hand takes it off; it stays on the drone item.
	 */
	private void vtx(ClientGameTestContext ctx, TestSingleplayerContext world) {
		int id = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			net.minecraft.core.BlockPos feet = player.blockPosition();
			// A 6-thick stone wall between the player and a 5" 12 blocks north.
			setBox(level, feet.offset(-3, 0, -9), feet.offset(3, 4, -4), net.minecraft.world.level.block.Blocks.STONE);
			setBox(level, feet.offset(-1, 0, -13), feet.offset(1, 2, -11), net.minecraft.world.level.block.Blocks.AIR);
			net.blockflight.entity.DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() - 11.5);
			d.setOwner(player.getUUID());
			level.addFreshEntity(d);
			return d.getId();
		});
		ctx.waitTicks(5);
		java.util.function.Supplier<Double> signal = () -> {
			ctx.runOnClient(mc -> net.blockflight.client.net.ClientNet.send(new net.blockflight.network.ModPayloads.EnterFpvC2S(id)));
			ctx.waitFor(mc -> FpvSession.get().active(), 60);
			ctx.waitTicks(30);
			double v = ctx.computeOnClient(mc -> FpvSession.get().signal().signal());
			return v;
		};
		double stock = signal.get();
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().vtx()) == net.blockflight.physics.Vtx.MW400, "a 5\" comes with a 400 mW VTX");
		ctx.takeScreenshot("51-vtx-400mw-behind-wall");
		exitGoggles(ctx);
		world.getServer().runOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var d = (net.blockflight.entity.DroneEntity) srv.overworld().getEntity(id);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.VTX_1G3));
			service(d, player);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
		});
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> ((net.blockflight.entity.DroneEntity) mc.level.getEntity(id)).fittedVtx())
			== net.blockflight.physics.Vtx.GHZ1_3, "the fitted VTX reaches the client");
		double upgraded = signal.get();
		System.out.println("[blockflight-test] vtx behind a 6-block wall: 400 mW " + stock + ", 1.3 GHz " + upgraded);
		assertTrue(stock < 0.85, "the wall costs the stock VTX signal: " + stock);
		assertTrue(upgraded > stock + 0.15, "the 1.3 GHz VTX gets through the wall far better: " + upgraded + " vs " + stock);
		double vtxAmps = ctx.computeOnClient(mc -> net.blockflight.physics.Battery.vtxCurrent(FpvSession.get().flightProfile()));
		assertTrue(Math.abs(vtxAmps - 13 / (6 * 3.9)) < 1e-6, "the 1.3 GHz VTX draws 13 W from the 6S pack: " + vtxAmps);
		ctx.takeScreenshot("52-vtx-1g3-behind-wall");
		exitGoggles(ctx);
		boolean[] parts = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			var d = (net.blockflight.entity.DroneEntity) level.getEntity(id);
			// Sneak-pick it up: the item keeps the VTX, and a drone placed from it has it again.
			player.getInventory().clearContent();
			player.setShiftKeyDown(true);
			service(d, player);
			player.setShiftKeyDown(false);
			net.minecraft.world.item.ItemStack item = net.minecraft.world.item.ItemStack.EMPTY;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				if (player.getInventory().getItem(i).is(net.blockflight.registry.ModItems.DRONE)) item = player.getInventory().getItem(i);
			}
			boolean onItem = "1g3".equals(net.blockflight.registry.ItemData.get(item, net.blockflight.registry.ModComponents.VTX));
			net.blockflight.entity.DroneEntity placed = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			placed.copyFromStack(item);
			placed.setOwner(player.getUUID());
			placed.setPos(player.getX() + 2, player.getY(), player.getZ());
			level.addFreshEntity(placed);
			boolean back = placed.fittedVtx() == net.blockflight.physics.Vtx.GHZ1_3;
			// An empty hand takes it off and gives it back.
			player.getInventory().clearContent();
			service(placed, player);
			boolean off = placed.fittedVtx() == null && player.getInventory().contains(new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.VTX_1G3));
			placed.discard();
			// A 7" already has a 1 W: another 1 W isn't an upgrade.
			net.blockflight.entity.DroneEntity seven = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			seven.setFrame(net.blockflight.physics.Frame.SEVEN);
			seven.setOwner(player.getUUID());
			seven.setPos(player.getX() + 2, player.getY(), player.getZ());
			level.addFreshEntity(seven);
			player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.VTX_1W));
			service(seven, player);
			boolean refused = seven.fittedVtx() == null && seven.effectiveVtx() == net.blockflight.physics.Vtx.W1;
			player.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
			seven.discard();
			player.getInventory().clearContent();
			net.minecraft.core.BlockPos feet = player.blockPosition();
			setBox(level, feet.offset(-3, 0, -9), feet.offset(3, 4, -4), net.minecraft.world.level.block.Blocks.AIR);
			return new boolean[] {onItem, back, off, refused};
		});
		System.out.println("[blockflight-test] vtx parts: on item " + parts[0] + ", placed back " + parts[1] + ", taken off " + parts[2]
			+ ", 1 W on a 7\" refused " + parts[3]);
		assertTrue(parts[0], "the drone item keeps the VTX");
		assertTrue(parts[1], "a drone placed from it has the VTX again");
		assertTrue(parts[2], "an empty hand takes the VTX off and gives it back");
		assertTrue(parts[3], "a VTX no better than the frame's own is refused");
	}

	/**
	 * 0.7.1: blocks weaken the signal by what they're made of. Real blocks get the right material and fill; a 3-thick iron
	 * wall takes the picture where the same dirt wall hardly matters; a sealed iron box around the drone loses the link
	 * and a window toward the pilot brings it back; three blocks of water in that window lose it again, unless the
	 * server's water rule is 0 %.
	 */
	private void signalMaterials(ClientGameTestContext ctx, TestSingleplayerContext world) {
		String wrong = ctx.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			java.util.function.BiConsumer<net.minecraft.world.level.block.Block, net.blockflight.physics.RfMaterial> is = (b, m) -> {
				var got = net.blockflight.block.RfBlocks.material(b.defaultBlockState());
				if (got != m) sb.append(b).append(" is ").append(got).append(", not ").append(m).append("; ");
			};
			is.accept(net.minecraft.world.level.block.Blocks.IRON_BLOCK, net.blockflight.physics.RfMaterial.METAL);
			is.accept(net.minecraft.world.level.block.Blocks.GOLD_BLOCK, net.blockflight.physics.RfMaterial.METAL);
			// By id: 26.3 keeps copper and wool blocks in collections.
			java.util.function.Function<String, net.minecraft.world.level.block.Block> byId = name ->
				net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name));
			is.accept(byId.apply("copper_block"), net.blockflight.physics.RfMaterial.METAL);
			is.accept(byId.apply("oxidized_copper"), net.blockflight.physics.RfMaterial.METAL);
			is.accept(net.minecraft.world.level.block.Blocks.ANVIL, net.blockflight.physics.RfMaterial.METAL);
			is.accept(net.minecraft.world.level.block.Blocks.IRON_DOOR, net.blockflight.physics.RfMaterial.METAL);
			is.accept(net.minecraft.world.level.block.Blocks.IRON_BARS, net.blockflight.physics.RfMaterial.METAL);
			is.accept(net.minecraft.world.level.block.Blocks.STONE, net.blockflight.physics.RfMaterial.STONE);
			is.accept(net.minecraft.world.level.block.Blocks.DEEPSLATE, net.blockflight.physics.RfMaterial.STONE);
			is.accept(net.minecraft.world.level.block.Blocks.BRICKS, net.blockflight.physics.RfMaterial.STONE);
			is.accept(net.minecraft.world.level.block.Blocks.OBSIDIAN, net.blockflight.physics.RfMaterial.STONE);
			is.accept(net.minecraft.world.level.block.Blocks.DIRT, net.blockflight.physics.RfMaterial.SOIL);
			is.accept(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, net.blockflight.physics.RfMaterial.SOIL);
			is.accept(net.minecraft.world.level.block.Blocks.SAND, net.blockflight.physics.RfMaterial.SOIL);
			is.accept(net.minecraft.world.level.block.Blocks.GRAVEL, net.blockflight.physics.RfMaterial.SOIL);
			is.accept(net.minecraft.world.level.block.Blocks.OAK_LOG, net.blockflight.physics.RfMaterial.WOOD);
			is.accept(net.minecraft.world.level.block.Blocks.OAK_PLANKS, net.blockflight.physics.RfMaterial.WOOD);
			is.accept(net.minecraft.world.level.block.Blocks.OAK_LEAVES, net.blockflight.physics.RfMaterial.PLANT);
			is.accept(byId.apply("white_wool"), net.blockflight.physics.RfMaterial.PLANT);
			is.accept(net.minecraft.world.level.block.Blocks.HAY_BLOCK, net.blockflight.physics.RfMaterial.PLANT);
			is.accept(net.minecraft.world.level.block.Blocks.SNOW_BLOCK, net.blockflight.physics.RfMaterial.PLANT);
			is.accept(net.minecraft.world.level.block.Blocks.GLASS, net.blockflight.physics.RfMaterial.GLASS);
			is.accept(net.minecraft.world.level.block.Blocks.GLASS_PANE, net.blockflight.physics.RfMaterial.GLASS);
			is.accept(net.minecraft.world.level.block.Blocks.ICE, net.blockflight.physics.RfMaterial.GLASS);
			java.util.function.BiConsumer<net.minecraft.world.level.block.Block, Double> fills = (b, f) -> {
				double got = net.blockflight.block.RfBlocks.fill(b.defaultBlockState());
				if (Math.abs(got - f) > 1e-6) sb.append(b).append(" fills ").append(got).append(", not ").append(f).append("; ");
			};
			fills.accept(net.minecraft.world.level.block.Blocks.STONE, 1.0);
			fills.accept(net.minecraft.world.level.block.Blocks.STONE_SLAB, 0.5);
			fills.accept(net.minecraft.world.level.block.Blocks.IRON_DOOR, 3 / 16.0);
			fills.accept(net.minecraft.world.level.block.Blocks.POPPY, 0.0);
			fills.accept(net.minecraft.world.level.block.Blocks.WATER, 0.0);
			double water = net.blockflight.client.session.SignalBlocks.loss(net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),
				net.blockflight.physics.Vtx.MW400);
			if (Math.abs(water - 0.5) > 1e-9) sb.append("a block of water costs ").append(water).append("; ");
			return sb.toString();
		});
		System.out.println("[blockflight-test] signal materials: " + (wrong.isEmpty() ? "all as expected" : wrong));
		assertTrue(wrong.isEmpty(), "signal materials: " + wrong);

		// A 5" (400 mW) 13.5 blocks north, at ground level.
		int id = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			net.minecraft.core.BlockPos feet = player.blockPosition();
			net.blockflight.entity.DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() - 13.5);
			d.setOwner(player.getUUID());
			level.addFreshEntity(d);
			return d.getId();
		});
		ctx.waitTicks(5);
		java.util.function.Supplier<double[]> fly = () -> {
			ctx.runOnClient(mc -> net.blockflight.client.net.ClientNet.send(new net.blockflight.network.ModPayloads.EnterFpvC2S(id)));
			ctx.waitFor(mc -> FpvSession.get().active(), 60);
			ctx.waitTicks(30);
			double[] v = ctx.computeOnClient(mc -> new double[] {FpvSession.get().signal().signal(), FpvSession.get().linkLost() ? 1 : 0});
			exitGoggles(ctx);
			return v;
		};
		// Build relative to the player's feet (x, y, z offsets, inclusive).
		interface Build {
			void box(int x0, int y0, int z0, int x1, int y1, int z1, net.minecraft.world.level.block.Block block);
		}
		java.util.function.Consumer<java.util.function.Consumer<Build>> build = steps -> {
			world.getServer().runOnServer(srv -> {
				var player = srv.getPlayerList().getPlayers().get(0);
				net.minecraft.core.BlockPos feet = player.blockPosition();
				steps.accept((x0, y0, z0, x1, y1, z1, block) -> setBox(player.level(), feet.offset(x0, y0, z0), feet.offset(x1, y1, z1), block));
			});
			ctx.waitTicks(3);
		};
		var air = net.minecraft.world.level.block.Blocks.AIR;
		var iron = net.minecraft.world.level.block.Blocks.IRON_BLOCK;
		var dirt = net.minecraft.world.level.block.Blocks.DIRT;
		var glass = net.minecraft.world.level.block.Blocks.GLASS;

		// Walls 3 thick, too wide and tall to get round, halfway.
		build.accept(b -> b.box(-10, -6, -7, 10, 10, -5, dirt));
		double[] throughDirt = fly.get();
		build.accept(b -> b.box(-10, -6, -7, 10, 10, -5, iron));
		double[] throughIron = fly.get();
		ctx.takeScreenshot("52b-signal-iron-wall");
		build.accept(b -> {
			b.box(-10, -6, -7, 10, -1, -5, dirt);
			b.box(-10, 0, -7, 10, 10, -5, air);
		});
		System.out.println("[blockflight-test] signal through 3 blocks: dirt " + throughDirt[0] + ", iron " + throughIron[0]);
		assertTrue(throughDirt[0] > 0.85, "3 blocks of dirt hardly matter: " + throughDirt[0]);
		assertTrue(throughIron[0] < throughDirt[0] - 0.3, "3 blocks of iron cost far more than dirt: " + throughIron[0]);

		// A sealed iron box around the drone (inside x -1..1, y 0..2, z -15..-13): a Faraday cage.
		build.accept(b -> {
			b.box(-2, -1, -16, 2, 3, -12, iron);
			b.box(-1, 0, -15, 1, 2, -13, air);
		});
		double[] sealed = fly.get();
		// Freecam in the same box: a camera, not a radio link, so the picture stays clear.
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active() && FpvSession.get().kind() == FpvSession.Kind.FREECAM, 40);
		ctx.runOnClient(mc -> {
			net.minecraft.core.BlockPos feet = mc.player.blockPosition();
			FpvSession.get().state().pos.set(feet.getX() + 0.5, feet.getY() + 0.2, feet.getZ() - 13.5);
		});
		ctx.waitTicks(30);
		double[] freecamSealed = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().signal().signal(), FpvSession.get().linkLost() ? 1 : 0, FpvSession.get().state().pos.z - mc.player.getZ()});
		exitGoggles(ctx);
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
		System.out.println("[blockflight-test] freecam in the sealed iron box: signal " + freecamSealed[0] + " (lost " + freecamSealed[1]
			+ "), rig " + freecamSealed[2] + " blocks north");
		assertTrue(freecamSealed[2] < -12, "the freecam rig should be in the box: " + freecamSealed[2]);
		assertTrue(freecamSealed[0] > 0.99 && freecamSealed[1] == 0, "Freecam keeps a clear picture in a sealed iron box: " + freecamSealed[0]);
		// A window in the face toward the pilot (the test world's grass may still be in the way: a bump costs 2.5 %).
		build.accept(b -> b.box(-1, 0, -12, 1, 2, -12, air));
		double[] window = fly.get();
		// Three blocks of water in that window, held in by glass on both ends.
		build.accept(b -> {
			b.box(-2, -1, -12, 2, 3, -8, iron);
			b.box(-1, 0, -11, 1, 2, -9, net.minecraft.world.level.block.Blocks.WATER);
			b.box(-1, 0, -12, 1, 2, -12, glass);
			b.box(-1, 0, -8, 1, 2, -8, glass);
		});
		double[] underWater = fly.get();
		ctx.takeScreenshot("52c-signal-through-water");
		// The server lets water through (0 %), and tells the client.
		world.getServer().runOnServer(srv -> {
			net.blockflight.config.ServerConfig.get().waterSignalLossPercent = 0;
			net.blockflight.server.PilotSessions.onJoin(srv.getPlayerList().getPlayers().get(0));
		});
		ctx.waitTicks(3);
		int clientRule = ctx.computeOnClient(mc -> net.blockflight.client.session.SignalBlocks.waterLossPercent());
		double[] clearWater = fly.get();
		world.getServer().runOnServer(srv -> {
			net.blockflight.config.ServerConfig.get().waterSignalLossPercent = net.blockflight.physics.RfMaterial.DEFAULT_WATER_LOSS_PERCENT;
			net.blockflight.server.PilotSessions.onJoin(srv.getPlayerList().getPlayers().get(0));
			srv.overworld().getEntity(id).discard();
		});
		build.accept(b -> {
			b.box(-3, 0, -17, 3, 4, -7, air);
			b.box(-3, -1, -17, 3, -1, -7, dirt);
		});
		ctx.waitTicks(3);
		System.out.println("[blockflight-test] signal: sealed iron box " + sealed[0] + " (lost " + sealed[1] + "), window " + window[0]
			+ ", 3 blocks of water " + underWater[0] + " (lost " + underWater[1] + "), water rule 0% (client " + clientRule + ") "
			+ clearWater[0]);
		assertTrue(sealed[0] < 0.02 && sealed[1] == 1, "a sealed iron box loses the picture: " + sealed[0]);
		assertTrue(window[0] > 0.95, "a window toward the pilot brings it back: " + window[0]);
		assertTrue(underWater[0] < 0.02 && underWater[1] == 1, "3 blocks of water lose the picture: " + underWater[0]);
		assertTrue(clientRule == 0, "the water rule reaches the client: " + clientRule);
		assertTrue(clearWater[0] > 0.95, "with the water rule at 0% the water is clear: " + clearWater[0]);
		assertTrue(ctx.computeOnClient(mc -> net.blockflight.client.session.SignalBlocks.waterLossPercent())
			== net.blockflight.physics.RfMaterial.DEFAULT_WATER_LOSS_PERCENT, "and back to 50%");
	}

	/**
	 * 0.7.1: what happens near the drone reaches its pilot even when their body is too far away for vanilla to send it
	 * (Hear from: Drone). Sounds can't be heard here (no audio device), so a block event, which the server sends out the
	 * same way as a sound (PlayerList.broadcast, 64 blocks), stands in: a chest 72 blocks away opens on the client only
	 * once the drone flies next to it, and a chest as far away but nowhere near the drone never does.
	 */
	private void farSounds(ClientGameTestContext ctx, TestSingleplayerContext world) {
		int renderDistance = ctx.computeOnClient(mc -> mc.options.renderDistance().get());
		ctx.runOnClient(mc -> mc.options.renderDistance().set(8));
		ctx.waitTicks(20);
		record Setup(net.minecraft.core.BlockPos chest, net.minecraft.core.BlockPos control, int drone) {
		}
		Setup at = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			net.minecraft.core.BlockPos feet = player.blockPosition();
			net.minecraft.core.BlockPos nearDrone = feet.offset(2, 10, -72);
			net.minecraft.core.BlockPos elsewhere = feet.offset(72, 10, 0);
			for (net.minecraft.core.BlockPos c : new net.minecraft.core.BlockPos[] {nearDrone, elsewhere}) {
				setBox(level, c.offset(-3, -1, -2), c.offset(1, -1, 2), net.minecraft.world.level.block.Blocks.STONE);
				setBox(level, c.offset(-3, 0, -2), c.offset(1, 3, 2), net.minecraft.world.level.block.Blocks.AIR);
				level.setBlock(c, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
			}
			net.blockflight.entity.DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(nearDrone.getX() - 1.5, nearDrone.getY(), nearDrone.getZ() + 0.5);
			d.setOwner(player.getUUID());
			level.addFreshEntity(d);
			return new Setup(nearDrone, elsewhere, d.getId());
		});
		net.minecraft.core.BlockPos chest = at.chest();
		net.minecraft.core.BlockPos control = at.control();
		int id = at.drone();
		ctx.waitFor(mc -> mc.level.getBlockEntity(chest) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
			&& mc.level.getBlockEntity(control) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
			&& mc.level.getEntity(id) != null, 600);
		java.util.function.Consumer<net.minecraft.core.BlockPos> open = pos -> world.getServer().runOnServer(srv ->
			srv.overworld().blockEvent(pos, net.minecraft.world.level.block.Blocks.CHEST, 1, 1));
		java.util.function.Function<net.minecraft.core.BlockPos, Float> lid = pos -> ctx.computeOnClient(mc ->
			((net.minecraft.world.level.block.entity.ChestBlockEntity) mc.level.getBlockEntity(pos)).getOpenNess(1F));

		// Not flying: 72 blocks is too far for the server to tell us.
		open.accept(chest);
		ctx.waitTicks(10);
		float before = lid.apply(chest);
		// Flying the drone next to it.
		ctx.runOnClient(mc -> net.blockflight.client.net.ClientNet.send(new net.blockflight.network.ModPayloads.EnterFpvC2S(id)));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(5);
		open.accept(chest);
		open.accept(control);
		ctx.waitTicks(10);
		float flying = lid.apply(chest);
		float far = lid.apply(control);
		exitGoggles(ctx);
		world.getServer().runOnServer(srv -> {
			var level = srv.overworld();
			level.getEntity(id).discard();
			for (net.minecraft.core.BlockPos c : new net.minecraft.core.BlockPos[] {chest, control}) {
				setBox(level, c.offset(-3, -1, -2), c.offset(1, 3, 2), net.minecraft.world.level.block.Blocks.AIR);
			}
		});
		ctx.runOnClient(mc -> mc.options.renderDistance().set(renderDistance));
		ctx.waitTicks(10);
		System.out.println("[blockflight-test] far events: chest lid before flying " + before + ", with the drone beside it " + flying
			+ ", chest far from the drone " + far);
		assertTrue(before == 0, "72 blocks from the body the server doesn't send the chest's event: " + before);
		assertTrue(flying > 0, "with the drone beside the chest its pilot gets the event: " + flying);
		assertTrue(far == 0, "a chest far from both the body and the drone stays shut: " + far);
	}

	private static void service(net.blockflight.entity.DroneEntity d, net.minecraft.world.entity.player.Player player) {
		//? if >=26.1 {
		d.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, d.position());
		//?} else {
		/*d.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
		*///?}
	}

	/** Strong steady wind blows a hovering quad downwind; under a roof it's calm. */
	private void wind(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> {
			ClientConfig.WindSettings w = ClientConfig.get().wind;
			w.enabled = true;
			w.strength = 2;
			w.gusts = 0;
			w.weather = false;
		});
		enterQuickDeploy(ctx);
		ctx.runOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			st.resetAt(st.pos.x, st.pos.y + 10, st.pos.z, 0);
		});
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		float hover = hoverStick(ctx);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, hover, 0)));
		ctx.waitTicks(5);
		double[] a = ctx.computeOnClient(mc -> new double[] {
			FpvSession.get().state().pos.x, FpvSession.get().state().pos.z, FpvSession.get().input().wind.x, FpvSession.get().input().wind.z});
		ctx.waitTicks(60);
		double[] b = ctx.computeOnClient(mc -> new double[] {FpvSession.get().state().pos.x, FpvSession.get().state().pos.z});
		double windSpeed = Math.hypot(a[2], a[3]);
		double downwind = ((b[0] - a[0]) * a[2] + (b[1] - a[1]) * a[3]) / Math.max(1e-6, windSpeed);
		System.out.println("[blockflight-test] wind " + windSpeed + " m/s, drifted " + downwind + " m downwind in 3 s");
		assertTrue(windSpeed > 1, "there should be wind up here: " + windSpeed);
		assertTrue(downwind > 0.5, "the quad drifts with the wind: " + downwind);
		ctx.takeScreenshot("47-wind");

		// A roof over the quad: no wind.
		net.minecraft.core.BlockPos at = ctx.computeOnClient(mc -> net.minecraft.core.BlockPos.containing(
			FpvSession.get().state().pos.x, FpvSession.get().state().pos.y, FpvSession.get().state().pos.z));
		String roof = String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d ", at.getX() - 3, at.getY() + 3, at.getZ() - 3,
			at.getX() + 3, at.getY() + 3, at.getZ() + 3);
		world.getServer().runCommand(roof + "minecraft:glass");
		ctx.waitTicks(5);
		double sheltered = ctx.computeOnClient(mc -> FpvSession.get().input().wind.length());
		world.getServer().runCommand(roof + "minecraft:air");
		assertTrue(sheltered == 0, "no wind under a roof: " + sheltered);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		exitGoggles(ctx);
		ctx.runOnClient(mc -> ClientConfig.get().wind.enabled = false);
	}

	/** The GPS Rescue switch flies the quad home from out in the field and lands it there. */
	private void gpsRescue(ClientGameTestContext ctx) {
		float hover = hoverStick(ctx);
		ctx.runOnClient(mc -> JoystickManager.get().profile().bindings.put(Action.GPS_RESCUE.name(), SwitchBinding.axis(4, 0.33, 1.01)));
		enterQuickDeploy(ctx);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(new float[] {0, 0, hover, 0, -1});
			FpvSession f = FpvSession.get();
			f.state().resetAt(f.home().x + 18, f.home().y + 6, f.home().z + 12, 30);
			f.state().motor = net.blockflight.physics.DronePhysics.hoverMotorFraction(ProfileStore.active());
		});
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(new float[] {0, 0, hover, 0, 1}));
		ctx.waitTicks(3);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().rescuing()), "the switch starts GPS Rescue");
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().modeName()).equals("RESCUE"), "the OSD says RESCUE");
		ctx.waitTicks(60);
		ctx.takeScreenshot("48-gps-rescue");
		ctx.waitFor(mc -> !FpvSession.get().state().armed, 20 * 75);
		double[] end = ctx.computeOnClient(mc -> {
			DroneState st = FpvSession.get().state();
			return new double[] {Math.hypot(st.pos.x - FpvSession.get().home().x, st.pos.z - FpvSession.get().home().z), st.onGround ? 1 : 0};
		});
		System.out.println("[blockflight-test] GPS Rescue landed " + end[0] + " m from home, on ground " + end[1]);
		assertTrue(end[0] < 4, "landed at home: " + end[0] + " m off");
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().rescuing()), "the rescue is over");
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(new float[] {0, 0, -1, 0, -1});
			JoystickManager.get().profile().bindings.remove(Action.GPS_RESCUE.name());
		});
		ctx.waitTicks(2);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		exitGoggles(ctx);
	}

	/** A powered Drone Jammer next to the quad cuts the link and forces a disarm, even with GPS Rescue as the failsafe. */
	private void jammer(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> ClientConfig.get().failsafe = ClientConfig.FailsafeProcedure.GPS_RESCUE);
		enterQuickDeploy(ctx);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		float hover = hoverStick(ctx);
		ctx.runOnClient(mc -> {
			JoystickManager.get().setTestAxes(sticks(0, 0, hover, 0));
			FpvSession f = FpvSession.get();
			f.state().resetAt(f.state().pos.x, f.state().pos.y + 4, f.state().pos.z, 0);
		});
		net.minecraft.core.BlockPos home = ctx.computeOnClient(mc -> net.minecraft.core.BlockPos.containing(
			FpvSession.get().home().x, FpvSession.get().home().y, FpvSession.get().home().z));
		String jammer = String.format(java.util.Locale.ROOT, "%d %d %d", home.getX() - 3, home.getY(), home.getZ() - 3);
		String power = String.format(java.util.Locale.ROOT, "%d %d %d", home.getX() - 3, home.getY() + 1, home.getZ() - 3);
		world.getServer().runCommand("setblock " + jammer + " blockflight:drone_jammer");
		world.getServer().runCommand("setblock " + power + " minecraft:redstone_block");
		ctx.waitTicks(3);
		boolean powered = world.getServer().computeOnServer(srv -> {
			var state = srv.overworld().getBlockState(home.offset(-3, 0, -3));
			return state.is(net.blockflight.registry.ModBlocks.DRONE_JAMMER) && state.getValue(net.blockflight.block.JammerBlock.POWERED);
		});
		assertTrue(powered, "redstone powers the jammer");
		ctx.waitFor(mc -> FpvSession.get().drone().jam() > 0.99, 40);
		ctx.waitFor(mc -> !FpvSession.get().state().armed, 20);
		boolean disarmed = ctx.computeOnClient(mc -> !FpvSession.get().state().armed && !FpvSession.get().rescuing());
		assertTrue(disarmed, "a jammer forces a disarm, without GPS Rescue");
		assertTrue(warning(ctx) == FpvSession.Warning.FAILSAFE, "FAILSAFE shows, got " + warning(ctx));
		ctx.waitTicks(10);
		ctx.takeScreenshot("49-jammed");
		// Arming is refused while jammed (the switch is still on: flip it off and on, at idle throttle).
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, -1, 0)));
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().state().armed), "the quad must not arm while jammed");
		world.getServer().runCommand("setblock " + power + " minecraft:air");
		ctx.waitFor(mc -> FpvSession.get().drone().jam() < 0.01, 40);
		world.getServer().runCommand("setblock " + jammer + " minecraft:air");
		if (ctx.computeOnClient(mc -> FpvSession.get().state().armed)) {
			ctx.getInput().pressKey(Bindings.key(Action.ARM));
		}
		exitGoggles(ctx);
	}

	/** Watching: a piloted drone on R3 shows up through the goggles; nothing on R6. */
	private void spectating(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> ClientConfig.get().videoChannel = 2);
		int id = world.getServer().computeOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			var level = player.level();
			net.blockflight.entity.DroneEntity d = net.blockflight.registry.ModEntities.DRONE.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(player.getX() + 6, player.getY() + 5, player.getZ() + 6);
			level.addFreshEntity(d);
			d.setPilot(java.util.UUID.randomUUID());
			d.setPilotName("Tester");
			d.setVideo(2, 25, 120);
			return d.getId();
		});
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.WATCH));
		ctx.waitFor(mc -> net.blockflight.client.session.VideoReceiver.get().watching(), 40);
		assertTrue(ctx.computeOnClient(mc -> mc.getCameraEntity() != null && mc.getCameraEntity().getId() == id), "the goggles show the drone on R3");
		ctx.waitTicks(10);
		ctx.takeScreenshot("50-watching");
		ctx.getInput().pressKey(Bindings.key(Action.WATCH));
		ctx.waitTicks(3);
		assertTrue(!ctx.computeOnClient(mc -> net.blockflight.client.session.VideoReceiver.get().watching()), "Watch again stops watching");
		assertTrue(ctx.computeOnClient(mc -> mc.getCameraEntity() == mc.player), "back in the pilot's eyes");
		ctx.runOnClient(mc -> ClientConfig.get().videoChannel = 5);
		ctx.getInput().pressKey(Bindings.key(Action.WATCH));
		ctx.waitTicks(3);
		assertTrue(!ctx.computeOnClient(mc -> net.blockflight.client.session.VideoReceiver.get().watching()), "nothing to watch on R6");
		world.getServer().runOnServer(srv -> {
			var e = srv.overworld().getEntity(id);
			if (e != null) e.discard();
		});
		ctx.waitTicks(3);
	}

	// ------------------------------------------------------------------ radar

	/** What the radar and the blocks linked to it say right now (server side). */
	private record RadarNow(int contacts, boolean friend, int height, boolean powered, boolean wiredAlarm, boolean linkedAlarm) {
	}

	private static net.blockflight.block.entity.RadarBlockEntity radarAt(net.minecraft.server.MinecraftServer srv, net.minecraft.core.BlockPos pos) {
		return (net.blockflight.block.entity.RadarBlockEntity) srv.overworld().getBlockEntity(pos);
	}

	/** Right-clicks the top (or another side) of a block with an item, as the player would, on the server. */
	static void clickBlock(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.ItemStack stack,
		net.minecraft.core.BlockPos pos) {
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		player.setItemInHand(hand, stack);
		player.gameMode.useItemOn(player, player.level(), stack, hand, new net.minecraft.world.phys.BlockHitResult(
			net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false));
	}

	/** Keeps the flown drone hanging at a point for some ticks, motors running. */
	static void hang(ClientGameTestContext ctx, double x, double y, double z, int ticks) {
		for (int i = 0; i < ticks; i++) {
			ctx.runOnClient(mc -> {
				DroneState st = FpvSession.get().state();
				st.pos.set(x, y, z);
				st.vel.zero();
				st.omega.zero();
			});
			ctx.waitTicks(1);
		}
	}

	/** Waits until this many Drone Alarms wail. (Without an audio device their sirens are started again and again, so there may be a tick without them.) */
	private static void waitForSirens(ClientGameTestContext ctx, int count, String when) {
		int[] seen = {-1};
		for (int i = 0; i < 100 && seen[0] != count; i++) {
			seen[0] = ctx.computeOnClient(mc -> net.blockflight.client.sound.DroneSounds.sirens());
			if (seen[0] != count) ctx.waitTicks(1);
		}
		assertTrue(seen[0] == count, count + " sirens " + when + ", got " + seen[0]);
	}

	/** The siren loads from assets/blockflight/sounds.json with its own file, and carries as far as AlarmSound says. */
	private static void sirenSound(ClientGameTestContext ctx) {
		String problem = ctx.computeOnClient(mc -> {
			var sounds = mc.getSoundManager().getSoundEvent(net.blockflight.client.sound.DroneSounds.sirenEvent().location());
			if (sounds == null) return "no such sound event";
			var sound = sounds.getSound(net.minecraft.util.RandomSource.create(1));
			if (!sound.getLocation().toString().equals("blockflight:siren")) return "it plays " + sound.getLocation();
			//? if >=26.1 {
			int range = (int) sound.getAttenuationDistance(0F);
			//?} else {
			/*int range = sound.getAttenuationDistance();
			*///?}
			int expected = net.blockflight.client.sound.DroneSounds.sirenRange();
			return range == expected ? null : "it carries " + range + " blocks, AlarmSound says " + expected;
		});
		assertTrue(problem == null, "the siren: " + problem);
	}

	/**
	 * The Drone Radar with a Portable Radar Map, a Radar Screen and two Drone Alarms (one beside the radar on its redstone,
	 * one linked): height, delay, terrain in the way, friend or foe, the rules, a drone let go of in the air, and Freecam.
	 */
	private void radar(ClientGameTestContext ctx, TestSingleplayerContext world) {
		var air = net.minecraft.world.level.block.Blocks.AIR;
		double[] back = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0);
			return new double[] {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
		});
		// A clean site: a stone floor with nothing above it, the player looking north.
		world.getServer().runCommand("tp @a 700.5 0 700.5 180 0");
		ctx.waitTicks(60);
		net.minecraft.core.BlockPos feet = new net.minecraft.core.BlockPos(700, 0, 700);
		world.getServer().runOnServer(srv -> {
			setBox(srv.overworld(), feet.offset(-20, 0, -24), feet.offset(20, 14, 6), air);
			setBox(srv.overworld(), feet.offset(-20, -1, -24), feet.offset(20, -1, 6), net.minecraft.world.level.block.Blocks.STONE);
		});
		world.getServer().runCommand("tp @a 700.5 0 700.5 180 0");
		ctx.waitTicks(20);

		net.minecraft.core.BlockPos radar = feet.offset(-1, 0, -6);
		net.minecraft.core.BlockPos wired = radar.east();
		net.minecraft.core.BlockPos linked = feet.offset(-4, 0, -5);
		net.minecraft.core.BlockPos screen = feet.offset(1, 1, -3);
		String problem = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			var player = srv.getPlayerList().getPlayers().get(0);
			// Placed by a command: nobody's radar.
			level.setBlock(radar, net.blockflight.registry.ModBlocks.DRONE_RADAR.defaultBlockState(), 3);
			level.setBlock(wired, net.blockflight.registry.ModBlocks.DRONE_ALARM.defaultBlockState(), 3);
			level.setBlock(screen.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
			for (var item : new net.minecraft.world.item.Item[] {net.blockflight.registry.ModItems.RADAR_SCREEN, net.blockflight.registry.ModItems.DRONE_ALARM}) {
				var stack = new net.minecraft.world.item.ItemStack(item);
				clickBlock(player, stack, radar);
				var link = net.blockflight.registry.ItemData.get(player.getMainHandItem(), net.blockflight.registry.ModComponents.LINKED_RADAR);
				if (link == null || !link.pos().equals(radar)) return item + " should link to the clicked radar, got " + link;
				if (!level.getBlockState(radar.above()).isAir()) return item + " should link, not be placed on the radar";
				clickBlock(player, player.getMainHandItem(), item == net.blockflight.registry.ModItems.RADAR_SCREEN ? screen.below() : linked.below());
			}
			if (level.getBlockState(screen).getOptionalValue(net.blockflight.block.RadarScreenBlock.FACING).orElse(null) != net.minecraft.core.Direction.SOUTH) {
				return "the screen should stand facing the player: " + level.getBlockState(screen);
			}
			for (var pos : new net.minecraft.core.BlockPos[] {screen, linked}) {
				if (!(level.getBlockEntity(pos) instanceof net.blockflight.block.entity.RadarLinkedBlockEntity be) || be.link() == null || !be.link().pos().equals(radar)) {
					return "the placed block at " + pos + " should keep the link: " + level.getBlockState(pos);
				}
			}
			clickBlock(player, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.RADAR_MAP), radar);
			return net.blockflight.registry.ItemData.has(player.getMainHandItem(), net.blockflight.registry.ModComponents.LINKED_RADAR) ? null : "the map should link";
		});
		assertTrue(problem == null, problem);
		ctx.waitTicks(25);
		assertTrue(ctx.computeOnClient(mc -> {
			var p = net.blockflight.client.radar.RadarPictures.screen(screen);
			return p != null && p.status() == net.blockflight.network.ModPayloads.RadarS2C.OK && p.contacts().isEmpty();
		}), "the screen shows an empty scope");

		java.util.function.Supplier<RadarNow> now = () -> world.getServer().computeOnServer(srv -> {
			var r = radarAt(srv, radar);
			var level = srv.overworld();
			var c = r.contacts();
			return new RadarNow(c.size(), !c.isEmpty() && c.get(0).friend(), c.isEmpty() ? 0 : c.get(0).height(),
				level.getBlockState(radar).getValue(net.blockflight.block.RadarBlock.POWERED),
				level.getBlockState(wired).getValue(net.blockflight.block.AlarmBlock.POWERED),
				level.getBlockState(linked).getValue(net.blockflight.block.AlarmBlock.POWERED));
		});
		RadarNow quiet = new RadarNow(0, false, 0, false, false, false);
		sirenSound(ctx);
		waitForSirens(ctx, 0, "while nothing flies");

		enterQuickDeploy(ctx);
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.LINE_OF_SIGHT);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		double x = radar.getX() + 9.5;
		double z = radar.getZ() - 6.5;
		hang(ctx, x, radar.getY() + 2, z, 60);
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().state().armed), "the drone should be flying");
		assertTrue(now.get().equals(quiet), "2 blocks above the radar is too low: " + now.get());
		hang(ctx, x, radar.getY() + 8, z, 15);
		assertTrue(now.get().equals(quiet), "not detected before a second is up: " + now.get());
		int waited = 15;
		while (now.get().contacts == 0 && waited < 80) {
			hang(ctx, x, radar.getY() + 8, z, 1);
			waited++;
		}
		hang(ctx, x, radar.getY() + 8, z, 12);
		RadarNow seen = now.get();
		System.out.println("[blockflight-test] radar: detected after " + waited + " ticks, " + seen);
		assertTrue(waited > 20 && waited < 45, "detected just after a second, got " + waited + " ticks");
		assertTrue(seen.equals(new RadarNow(1, false, 8, true, true, true)), "a foe: a red contact, redstone and both alarms, got " + seen);
		waitForSirens(ctx, 2, "for a foe");
		for (boolean hand : new boolean[] {false, true}) {
			String shown = ctx.computeOnClient(mc -> {
				var p = hand ? net.blockflight.client.radar.RadarPictures.handheld(radar) : net.blockflight.client.radar.RadarPictures.screen(screen);
				return p == null ? "nothing" : p.contacts().size() + (p.contacts().isEmpty() ? "" : " friend=" + p.contacts().get(0).friend()
					+ " east=" + Math.round(p.contacts().get(0).dx()) + " south=" + Math.round(p.contacts().get(0).dz()));
			});
			assertTrue(shown.equals("1 friend=false east=9 south=-7"), (hand ? "the map" : "the screen") + " shows it: " + shown);
		}
		ctx.takeScreenshot("55-radar-foe");

		// Low over the alarm beside the radar: the antenna is higher than the alarm, so the beam passes over it. A full
		// block in its place is in the way.
		double lowX = radar.getX() + 40.5;
		double lowY = radar.getY() + 4;
		double lowZ = radar.getZ() + 0.5;
		java.util.function.IntSupplier plotted = () -> world.getServer().computeOnServer(srv -> radarAt(srv, radar).contacts().size());
		java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.Block> put = (pos, block) ->
			world.getServer().runOnServer(srv -> srv.overworld().setBlock(pos, block.defaultBlockState(), 3));
		hang(ctx, lowX, lowY, lowZ, 60);
		assertTrue(plotted.getAsInt() == 1, "an alarm beside the radar isn't in the way of a low drone");
		put.accept(wired, net.minecraft.world.level.block.Blocks.STONE);
		hang(ctx, lowX, lowY, lowZ, 60);
		assertTrue(plotted.getAsInt() == 0, "a full block beside the radar hides a low drone on that side");
		put.accept(wired, net.blockflight.registry.ModBlocks.DRONE_ALARM);
		hang(ctx, x, radar.getY() + 8, z, 45);

		// A stone wall in the beam: the track coasts for two seconds, then it's gone.
		java.util.function.Consumer<net.minecraft.world.level.block.Block> wall = block -> world.getServer().runOnServer(srv ->
			setBox(srv.overworld(), radar.offset(4, 0, -9), radar.offset(4, 9, 2), block));
		wall.accept(net.minecraft.world.level.block.Blocks.STONE);
		hang(ctx, x, radar.getY() + 8, z, 20);
		assertTrue(now.get().contacts == 1, "the track coasts behind the wall");
		hang(ctx, x, radar.getY() + 8, z, 35);
		assertTrue(now.get().equals(quiet), "a stone wall hides the drone: " + now.get());
		waitForSirens(ctx, 0, "once the alarm is over and they have run down");
		wall.accept(net.minecraft.world.level.block.Blocks.OAK_LEAVES);
		hang(ctx, x, radar.getY() + 8, z, 45);
		assertTrue(now.get().contacts == 1, "leaves don't: " + now.get());
		// Iron bars let half of it through, stone nothing: 13 blocks is within half of the 5"'s range.
		world.getServer().runOnServer(srv -> {
			var bars = net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState()
				.setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, true).setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, true);
			for (int by = 0; by <= 9; by++) {
				for (int bz = -9; bz <= 2; bz++) srv.overworld().setBlock(radar.offset(4, by, bz), bars, 2 | 16);
			}
		});
		hang(ctx, x, radar.getY() + 8, z, 45);
		assertTrue(now.get().contacts == 1, "iron bars don't hide a drone close by: " + now.get());
		wall.accept(air);

		// How long looking for a drone takes: in the clear, and with leaves all the way.
		String cost = world.getServer().computeOnServer(srv -> {
			var level = srv.overworld();
			var drone = net.blockflight.entity.DroneEntity.ownedBy(level, srv.getPlayerList().getPlayers().get(0).getUUID()).stream()
				.filter(net.blockflight.entity.DroneEntity::isPiloted).findFirst().orElseThrow();
			var at = drone.position();
			StringBuilder out = new StringBuilder();
			for (boolean leaves : new boolean[] {false, true}) {
				if (leaves) setBox(level, radar.offset(2, 5, 0), radar.offset(12, 9, 0), net.minecraft.world.level.block.Blocks.OAK_LEAVES);
				drone.setPos(radar.getX() + 100.5, radar.getY() + 60, radar.getZ() + 0.5);
				boolean seen100 = false;
				long t = 0;
				for (int i = 0; i < 4000; i++) {
					if (i == 2000) t = System.nanoTime();
					seen100 = net.blockflight.block.entity.RadarBlockEntity.sees(level, radar, drone, 170);
				}
				double ms = (System.nanoTime() - t) / 2000 / 1e6;
				out.append(leaves ? ", leaves " : "clear ").append(String.format(java.util.Locale.ROOT, "%.4f ms (seen %s)", ms, seen100));
				if (ms > 0.25) out.append(" TOO SLOW");
			}
			setBox(level, radar.offset(2, 5, 0), radar.offset(12, 9, 0), air);
			drone.setPos(at);
			return out.toString();
		});
		System.out.println("[blockflight-test] radar: one look at a drone 116 blocks away: " + cost);
		assertTrue(!cost.contains("TOO SLOW"), "looking for a drone should be quick (0.03 ms on the machine it was written on): " + cost);

		// The rules: higher than the drone, then too short a range, then a longer delay.
		var cfg = net.blockflight.config.ServerConfig.get();
		world.getServer().runOnServer(srv -> cfg.radarMinHeight = 10);
		hang(ctx, x, radar.getY() + 8, z, 50);
		assertTrue(now.get().equals(quiet), "below the minimum height rule: " + now.get());
		world.getServer().runOnServer(srv -> {
			cfg.radarMinHeight = 3;
			cfg.radarRange = 18; // 12.7 for a 5"; the drone is 13.4 away
		});
		hang(ctx, x, radar.getY() + 8, z, 50);
		assertTrue(now.get().equals(quiet), "out of the 5\"'s range: " + now.get());
		world.getServer().runOnServer(srv -> {
			cfg.radarRange = 160;
			cfg.radarDelaySeconds = 3;
		});
		hang(ctx, x, radar.getY() + 8, z, 50);
		assertTrue(now.get().equals(quiet), "not before the delay rule's 3 seconds: " + now.get());
		hang(ctx, x, radar.getY() + 8, z, 35);
		assertTrue(now.get().contacts == 1, "after 3 seconds: " + now.get());
		world.getServer().runOnServer(srv -> cfg.radarDelaySeconds = 1);

		// The pilot's own radar: green, no alarm.
		world.getServer().runOnServer(srv -> {
			var level = srv.overworld();
			var player = srv.getPlayerList().getPlayers().get(0);
			var map = player.getMainHandItem();
			level.setBlock(radar, air.defaultBlockState(), 3);
			clickBlock(player, new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.DRONE_RADAR), radar.below());
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, map);
		});
		hang(ctx, x, radar.getY() + 8, z, 50);
		RadarNow own = now.get();
		assertTrue(own.equals(new RadarNow(1, true, 8, false, false, false)), "the owner's drone is a friend: green, no alarm, got " + own);
		waitForSirens(ctx, 0, "for a friend");
		ctx.takeScreenshot("55b-radar-friend");

		// Goggles off in the air: it falls out of sight, and the scope is empty once the track has coasted out.
		ctx.runOnClient(mc -> ClientConfig.get().cameraView = ClientConfig.CameraView.FPV);
		exitGoggles(ctx);
		ctx.waitTicks(100);
		assertTrue(now.get().equals(quiet), "a drone lying on the ground isn't seen: " + now.get());

		// The map in hand, with a foe and a friend on it (sent here by the test: one player can't fly and look).
		for (String shot : new String[] {"55c-radar-map", "55d-radar-map-unlinked"}) {
			boolean unlinked = shot.endsWith("unlinked");
			if (unlinked) {
				world.getServer().runOnServer(srv -> srv.getPlayerList().getPlayers().get(0).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
					new net.minecraft.world.item.ItemStack(net.blockflight.registry.ModItems.RADAR_MAP)));
				ctx.waitTicks(25);
			} else {
				ctx.runOnClient(mc -> {
					var contacts = java.util.List.of(new net.blockflight.radar.RadarTracks.Contact(70, -60, 24, false),
						new net.blockflight.radar.RadarTracks.Contact(-90, 30, 112, false), new net.blockflight.radar.RadarTracks.Contact(-20, -75, 9, true));
					for (boolean hand : new boolean[] {true, false}) {
						net.blockflight.client.radar.RadarPictures.receive(new net.blockflight.network.ModPayloads.RadarS2C(screen, hand,
							net.blockflight.network.ModPayloads.RadarS2C.OK, radar, 160, contacts));
					}
				});
			}
			ctx.takeScreenshot(shot);
		}

		// Freecam right over the radar and beside a powered jammer: a camera, so nothing notices it and nothing jams it.
		world.getServer().runOnServer(srv -> {
			srv.overworld().setBlock(feet.offset(8, 0, -12), net.blockflight.registry.ModBlocks.DRONE_JAMMER.defaultBlockState(), 3);
			srv.overworld().setBlock(feet.offset(8, 1, -12), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
		});
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active() && FpvSession.get().kind() == FpvSession.Kind.FREECAM, 40);
		ctx.waitTicks(5);
		ctx.getInput().pressKey(Bindings.key(Action.ARM));
		ctx.waitTicks(2);
		hang(ctx, x, radar.getY() + 8, z, 60);
		boolean jammed = !ctx.computeOnClient(mc -> FpvSession.get().state().armed) || ctx.computeOnClient(mc -> FpvSession.get().linkLost());
		assertTrue(now.get().equals(quiet), "a radar can't see Freecam: " + now.get());
		assertTrue(!jammed, "a jammer can't touch Freecam");
		exitGoggles(ctx);
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);

		// A lever's worth of redstone sets an alarm off too; the radar gone, its screen has no signal.
		world.getServer().runOnServer(srv -> {
			srv.overworld().setBlock(radar, air.defaultBlockState(), 3);
			srv.overworld().setBlock(linked.west(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
		});
		ctx.waitTicks(25);
		assertTrue(world.getServer().computeOnServer(srv -> srv.overworld().getBlockState(linked).getValue(net.blockflight.block.AlarmBlock.POWERED)),
			"redstone sets a linked alarm off");
		waitForSirens(ctx, 1, "on redstone");
		world.getServer().runOnServer(srv -> srv.overworld().setBlock(linked, air.defaultBlockState(), 3));
		ctx.waitTicks(4);
		assertTrue(ctx.computeOnClient(mc -> net.blockflight.client.sound.DroneSounds.sirens()) == 0, "a broken alarm is silent at once");
		assertTrue(ctx.computeOnClient(mc -> {
			var p = net.blockflight.client.radar.RadarPictures.screen(screen);
			return p != null && p.status() == net.blockflight.network.ModPayloads.RadarS2C.NO_SIGNAL;
		}), "without its radar the screen shows NO SIGNAL");
		ctx.takeScreenshot("55e-radar-no-signal");

		world.getServer().runOnServer(srv -> {
			var player = srv.getPlayerList().getPlayers().get(0);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
			for (var d : net.blockflight.entity.DroneEntity.ownedBy(srv.overworld(), player.getUUID())) d.discard();
		});
		world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f %.1f %.1f", back[0], back[1], back[2], back[3], back[4]));
		ctx.waitTicks(40);
	}

	/**
	 * Fabric's test tool waits until no packet is on its way. It looks first and only then begins to wait, so when the last packet arrives in between, it waits for
	 * a signal that has already come, and gives up after 10 seconds ("Network synchronizer in invalid state"). So the signal is repeated for as long as there's nothing
	 * to wait for. A packet that's really lost is still an error.
	 */
	private static void repeatTheSignal() {
		Thread t = new Thread(() -> {
			try {
				Class<?> tool = Class.forName("net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer");
				java.lang.reflect.Field onTheirWay = tool.getDeclaredField("inFlightPackets");
				java.lang.reflect.Method signal = tool.getDeclaredMethod("signalMorePackets");
				onTheirWay.setAccessible(true);
				signal.setAccessible(true);
				Object[] sides = {tool.getField("CLIENTBOUND").get(null), tool.getField("SERVERBOUND").get(null)};
				while (true) {
					Thread.sleep(200);
					for (Object side : sides) {
						if (((java.util.concurrent.atomic.AtomicInteger) onTheirWay.get(side)).get() == 0) signal.invoke(side);
					}
				}
			} catch (ClassNotFoundException e) {
				// The tool for 26.x works differently.
			} catch (ReflectiveOperationException | InterruptedException e) {
				System.out.println("[blockflight-test] the test tool's signal isn't repeated: " + e);
			}
		}, "blockflight test signal");
		t.setDaemon(true);
		t.start();
	}
}
