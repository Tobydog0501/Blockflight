package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.decodeNv12;
import static net.blockflight.gametest.FpvClientGameTest.lastFrame;
import static net.blockflight.gametest.FpvClientGameTest.meanBlockDifference;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.blockflight.Blockflight;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ClientConfig.CameraView;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.SettingsScreens;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.LostVideo;
import net.blockflight.physics.DroneState;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
*///?}
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Recording views that aren't on the screen: a file for each, all equally long and showing what that view shows on the screen, while the screen itself stays
 * exactly as it was; the ground that only the line-of-sight camera sees; the zoom; the outside cameras staying for the explosion; fully bright and dark
 * views in one frame; giving way when the screen gets too slow; and one view failing without the others.
 *
 * <p>The stand-in ffmpeg saves the raw pictures, so they can be compared.
 */
final class ViewsTest {
	private static final int FPS = 30;
	/** Makes every frame on the screen take this much longer (ms), to be a slow computer. */
	private static volatile int slowDown;
	/** Makes the extra pictures fail in the middle of the world. */
	private static volatile boolean failInTheWorld;

	private final ClientGameTestContext ctx;
	private final TestSingleplayerContext world;
	private final BlockPos feet = new BlockPos(1500, 0, 700);
	private final Path screenshots;

	private ViewsTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		this.ctx = ctx;
		this.world = world;
		screenshots = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("screenshots"));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new ViewsTest(ctx, world).run();
	}

	/** A recorded file: raw pictures, as the stand-in ffmpeg got them. */
	record Clip(Path file, int w, int h, int frames) {
		static Clip of(Path file) {
			try {
				List<String> args = Files.readAllLines(Path.of(file + ".args"));
				String[] size = args.get(args.indexOf("-video_size") + 1).split("x");
				int w = Integer.parseInt(size[0]);
				int h = Integer.parseInt(size[1]);
				long bytes = Files.size(file);
				assertTrue(bytes % (w * h * 3 / 2) == 0, "whole pictures in " + file);
				return new Clip(file, w, h, (int) (bytes / (w * h * 3 / 2)));
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		}

		BufferedImage frame(double seconds) {
			int i = Math.max(0, Math.min(frames - 1, (int) (seconds * FPS)));
			byte[] b = new byte[w * h * 3 / 2];
			try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
				f.seek((long) i * b.length);
				f.readFully(b);
			} catch (IOException e) {
				throw new AssertionError(e);
			}
			return decodeNv12(b, 0, w, h);
		}

		double seconds() {
			return frames / (double) FPS;
		}

		/** The most pixels that are different from one picture to the next, from there on. Of something that stands still, there shouldn't be any. */
		int flicker(double fromSeconds) {
			byte[] last = null;
			int most = 0;
			try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 20)) {
				int first = (int) (fromSeconds * FPS);
				in.skipNBytes((long) first * w * h * 3 / 2);
				for (int i = first; i < frames; i++) {
					byte[] now = in.readNBytes(w * h * 3 / 2);
					int n = 0;
					for (int k = 0; last != null && k < w * h; k++) {
						if (Math.abs((now[k] & 0xFF) - (last[k] & 0xFF)) > 5) n++;
					}
					most = Math.max(most, n);
					last = now;
				}
			} catch (IOException e) {
				throw new AssertionError(e);
			}
			return most;
		}

		void delete() {
			try {
				Files.deleteIfExists(file);
				Files.deleteIfExists(Path.of(file + ".args"));
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		}
	}

	private void run() {
		double[] back = world.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0);
			return new double[] {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
		});
		Path ffmpeg = FpvClientGameTest.standInFfmpeg(ctx);
		if (ffmpeg == null) {
			return; // no /bin/sh
		}
		// Without the things from other tests: with a radio that's linked to a drone with a payload, the goggles never show a Freecam.
		world.getServer().runCommand("gamemode creative @a");
		world.getServer().runCommand("clear @a");
		CloudStatus clouds = ctx.computeOnClient(mc -> mc.options.cloudStatus().get());
		boolean osd = ctx.computeOnClient(mc -> OsdStore.get().enabled);
		ctx.runOnClient(mc -> {
			mc.options.cloudStatus().set(CloudStatus.OFF); // they drift
			OsdStore.get().enabled = false; // to compare the screen with clean videos
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.MP4_FFMPEG;
			r.ffmpegPath = ffmpeg.toString();
			r.resolution = ClientConfig.Recording.Resolution.WINDOW;
			r.fps = FPS;
			r.recordOsd = false;
			r.autoRecordWhenArmed = false;
			ClientConfig.get().cameraView = CameraView.FPV;
			//? if >=26.1 {
			LevelRenderEvents.END_MAIN.register(world -> failInTheWorld());
			//?} else {
			/*WorldRenderEvents.END_MAIN.register(world -> failInTheWorld());
			*///?}
			HudElementRegistry.addLast(Blockflight.id("test_slow_screen"), (graphics, delta) -> {
				if (slowDown > 0) {
					try {
						Thread.sleep(slowDown);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
			});
		});
		build();

		try {
			for (String part : System.getenv().getOrDefault("BLOCKFLIGHT_VIEWS", "settings,three,screen,pilot,ground,glass,zoom,bright,explosion,slow,encoder,failure").split(",")) {
				switch (part) {
					case "settings" -> settings();
					case "three" -> allThree();
					case "screen" -> theOneThatIsOnTheScreenIsFree();
					case "pilot" -> thePilotFromTheDrone();
					case "ground" -> whatOnlyThePilotSees();
					case "glass" -> glass();
					case "zoom" -> zoom();
					case "bright" -> brightAndDark();
					case "explosion" -> explosion();
					case "slow" -> tooSlow();
					case "encoder" -> oneEncoderFallsBehind();
					case "failure" -> oneFails();
					case "pack" -> withAShaderPack();
					default -> throw new AssertionError("no such part: " + part);
				}
				if (ctx.computeOnClient(mc -> FpvSession.get().active())) leave();
			}
		} finally {
			// Whatever happens: the other parts of the test need these as they were.
			slowDown = 0;
			failInTheWorld = false;
			ctx.runOnClient(mc -> mc.options.cloudStatus().set(clouds));
		}

		ctx.runOnClient(mc -> {
			OsdStore.get().enabled = osd;
			ClientConfig.Recording r = ClientConfig.get().recording;
			r.format = ClientConfig.Recording.Format.AUTO;
			r.ffmpegPath = "";
			r.views = new ArrayList<>();
			r.zoomLineOfSight = true;
			ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY;
			ClientConfig.get().freecamGhost = false;
		});
		tp(back[0], back[1], back[2], back[3], back[4]);
		ctx.waitTicks(40);
	}

	// ------------------------------------------------------------------ the parts

	/** The new rows in the settings. */
	private void settings() {
		ctx.runOnClient(mc -> ClientConfig.get().recording.views = new ArrayList<>(List.of(CameraView.FPV, CameraView.CHASE)));
		ctx.setScreen(() -> SettingsScreens.recording(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("70-recording-views");
		ctx.setScreen(() -> SettingsScreens.camera(null));
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> Gfx.screen().mouseScrolled(Gfx.screen().width / 2.0, 100, 0, -4)); // down to the chase camera
		ctx.waitTicks(3);
		ctx.takeScreenshot("70b-chase-camera");
		ctx.setScreen(() -> null);
	}

	/** A parked drone, flown in FPV: three files at once, each like that view on the screen, and nothing on the screen changes. */
	private void allThree() {
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		Path[] onScreen = new Path[3];
		for (CameraView v : new CameraView[] {CameraView.CHASE, CameraView.LINE_OF_SIGHT, CameraView.FPV}) {
			look(v);
			onScreen[v.ordinal()] = lastFrame(ctx, "71-screen-" + v.name().toLowerCase(Locale.ROOT));
		}
		start(false, CameraView.values());
		ctx.waitTicks(30);
		Path during = lastFrame(ctx, "71-screen-fpv-while-recording");
		ctx.waitTicks(20);
		List<Clip> clips = stop(3);

		int changed = pixelsThatDiffer(onScreen[0], during);
		System.out.println("[blockflight-test] views: " + changed + " pixels of the screen changed while recording three views");
		assertTrue(changed < 20, "recording other views must not change the screen, but " + changed + " pixels did");
		assertTrue(clips.get(0).frames == clips.get(1).frames && clips.get(1).frames == clips.get(2).frames, "the files should be equally long: " + clips);
		String[] ends = {"_fpv.mp4", "_chase.mp4", "_line-of-sight.mp4"};
		for (int i = 0; i < 3; i++) {
			Clip c = clips.get(i);
			assertTrue(c.file.toString().endsWith(ends[i]), "named after its view: " + c.file);
			BufferedImage frame = c.frame(c.seconds() / 2);
			save(frame, "71-video-" + CameraView.values()[i].name().toLowerCase(Locale.ROOT));
			for (int k = 0; k < 3; k++) {
				double diff = meanBlockDifference(frame, read(onScreen[k]), false);
				System.out.printf(Locale.ROOT, "[blockflight-test] views: the %s video is %.1f from the %s screen%n", CameraView.values()[i], diff, CameraView.values()[k]);
				assertTrue(k == i ? diff < 3 : diff > 8, "the " + CameraView.values()[i] + " video against the " + CameraView.values()[k] + " screen: " + diff);
			}
			// From start to end: nothing else got into the file.
			int flicker = c.flicker(0);
			assertTrue(flicker < 20, "the drone stands still, but in the " + CameraView.values()[i] + " video " + flicker + " pixels change from one picture to the next");
		}
		clips.forEach(Clip::delete);
	}

	/**
	 * A heap of glass in four colours between the drone and its pilot, who see it from opposite sides. The game sorts it for the screen's camera, and that must not
	 * change with every picture for another one. (So irregular that Sodium can't sort it once for all sides. It sorts at once what's near a camera, and what's more
	 * than 25 blocks away later: so once from near and once from far.)
	 */
	private void glass() {
		BlockPos heap = new BlockPos(1494, 0, 689); // all of it in one chunk section, right in front of the pilot
		world.getServer().runOnServer(srv -> {
			Block[] colours = Stream.of("red", "blue", "lime", "yellow").map(c -> BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(c + "_stained_glass"))).toArray(Block[]::new);
			Random random = new Random(5);
			for (BlockPos p : BlockPos.betweenClosed(heap, heap.offset(9, 9, 7))) {
				if (random.nextInt(3) > 0) srv.overworld().setBlock(p, colours[random.nextInt(4)].defaultBlockState(), 2);
			}
		});
		glass("near", 675);
		glass("far", 652);
		setBlocks(heap, heap.offset(9, 9, 7), Blocks.AIR);
	}

	private void glass(String name, int z) {
		park(feet.getX() + 0.5, 3, z, 0);
		Path[] onScreen = new Path[3];
		for (CameraView v : new CameraView[] {CameraView.CHASE, CameraView.LINE_OF_SIGHT, CameraView.FPV}) {
			look(v);
			ctx.waitTicks(20);
			onScreen[v.ordinal()] = lastFrame(ctx, "78-screen-glass-" + name + "-" + v.name().toLowerCase(Locale.ROOT));
		}
		start(false, CameraView.values());
		ctx.waitTicks(50);
		List<Clip> clips = stop(3);
		int[] flicker = new int[3];
		double[] diff = new double[3];
		for (int i = 0; i < 3; i++) {
			BufferedImage frame = clips.get(i).frame(clips.get(i).seconds() / 2);
			save(frame, "78-video-glass-" + name + "-" + CameraView.values()[i].name().toLowerCase(Locale.ROOT));
			flicker[i] = clips.get(i).flicker(0.5);
			diff[i] = meanBlockDifference(frame, read(onScreen[i]), false);
		}
		System.out.printf(Locale.ROOT, "[blockflight-test] views: glass, %s: FPV (the screen), chase and line of sight are %.1f, %.1f and %.1f from how the screen shows them, and flicker by %d, %d and %d pixels%n",
			name, diff[0], diff[1], diff[2], flicker[0], flicker[1], flicker[2]);
		assertTrue(diff[0] < 1 && flicker[0] < 20, "filming other views must not change how the screen shows glass: " + diff[0] + ", " + flicker[0]);
		assertTrue(flicker[1] < 20 && flicker[2] < 20, "glass must not flicker in the videos: " + flicker[1] + ", " + flicker[2]);
		clips.forEach(Clip::delete);
	}

	/** Flying in the chase view: that one is copied from the screen, only the FPV one has to be drawn. */
	private void theOneThatIsOnTheScreenIsFree() {
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		look(CameraView.FPV);
		Path fpvScreen = lastFrame(ctx, "72-screen-fpv");
		look(CameraView.CHASE);
		Path chase = lastFrame(ctx, "72-screen-chase");
		start(false, CameraView.FPV, CameraView.CHASE);
		ctx.waitTicks(30);
		int[] drawn = drawn();
		List<Clip> clips = stop(2);
		System.out.println("[blockflight-test] views: with the chase view on the screen, pictures drawn for FPV and chase: " + drawn[0] + ", " + drawn[1]);
		assertTrue(drawn[0] > 5 && drawn[1] == 0, "only what isn't on the screen has to be drawn");
		assertTrue(meanBlockDifference(clips.get(1).frame(1), read(chase), false) < 3, "the chase video is the screen");
		double fpv = meanBlockDifference(clips.get(0).frame(1), read(fpvScreen), false);
		assertTrue(fpv < 3, "the FPV video is " + fpv + " from the FPV view");
		clips.forEach(Clip::delete);
		look(CameraView.FPV);
	}

	/** From the drone you see yourself standing there. (Minecraft hides the player's own body while the camera is on something else.) */
	private void thePilotFromTheDrone() {
		park(feet.getX() + 0.5, 1, feet.getZ() - 5, 0); // it looks at the pilot
		for (CameraView v : new CameraView[] {CameraView.FPV, CameraView.CHASE}) {
			look(v);
			String name = "72b-pilot-" + v.name().toLowerCase(Locale.ROOT);
			Path there = lastFrame(ctx, name);
			tp(feet.getX() + 15.5, 0, feet.getZ() + 0.5, 180, 0);
			ctx.waitTicks(10);
			int pixels = pixelsThatDiffer(there, lastFrame(ctx, name + "-gone"));
			tp(feet.getX() + 0.5, 0, feet.getZ() + 0.5, 180, 0);
			ctx.waitTicks(10);
			System.out.println("[blockflight-test] views: seen from the drone (" + v + "), the pilot is " + pixels + " pixels big");
			assertTrue(pixels > 500, "the pilot should be visible from the drone: " + pixels);
		}
		look(CameraView.FPV);
	}

	/**
	 * The drone behind a big wall doesn't see the ground around its pilot, so the game doesn't have it on its list. The line-of-sight video needs it all the same,
	 * also what is built there meanwhile.
	 */
	private void whatOnlyThePilotSees() {
		BlockPos wall = new BlockPos(1456, 0, 656); // whole chunk sections: 6 wide, 2 high
		setBlocks(wall, wall.offset(95, 31, 15), Blocks.STONE);
		ctx.waitTicks(20);
		park(feet.getX() + 0.5, 3, 640, 180);
		look(CameraView.LINE_OF_SIGHT);
		ctx.waitTicks(20);
		Path screen = lastFrame(ctx, "73-screen-behind-the-wall");
		look(CameraView.FPV);
		ctx.waitTicks(20);
		start(false, CameraView.FPV, CameraView.LINE_OF_SIGHT);
		ctx.waitTicks(30);
		setBlocks(feet.offset(-3, 0, -9), feet.offset(3, 5, -9), Blocks.GOLD_BLOCK);
		ctx.waitTicks(50);
		look(CameraView.LINE_OF_SIGHT);
		Path built = lastFrame(ctx, "73-screen-something-built");
		look(CameraView.FPV);
		ctx.waitTicks(10);
		List<Clip> clips = stop(2);
		BufferedImage before = clips.get(1).frame(1);
		BufferedImage after = clips.get(1).frame(3.2);
		save(before, "73-video-behind-the-wall");
		save(after, "73-video-something-built");
		double a = meanBlockDifference(before, read(screen), false);
		double b = meanBlockDifference(after, read(built), false);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: line of sight behind a wall is %.1f from the screen, %.1f after something was built%n", a, b);
		assertTrue(a < 3, "the ground around the pilot is missing in the line-of-sight video: " + a + " from the screen");
		assertTrue(b < 3 && meanBlockDifference(before, after, false) > 5, "what's built there has to show up: " + b);
		clips.forEach(Clip::delete);
		// When it's gone again, there's nothing left in that chunk section. Minecraft doesn't draw it any more, but it doesn't forget what was there either.
		setBlocks(feet.offset(-3, 0, -9), feet.offset(3, 5, -9), Blocks.AIR);
		ctx.waitTicks(10);
		start(false, CameraView.FPV, CameraView.LINE_OF_SIGHT);
		ctx.waitTicks(20);
		clips = stop(2);
		save(clips.get(1).frame(0), "73-video-gone-again");
		// (The ground it stood on may be a picture late: it has changed too, and the game only gets it ready again when a camera sees it.)
		double first = meanBlockDifference(clips.get(1).frame(0), before, false);
		double later = meanBlockDifference(clips.get(1).frame(0.5), before, false);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: once that's gone, the first picture is %.2f from what it was before, later ones %.2f%n", first, later);
		assertTrue(first < 2, "what's gone must not show up any more, not even in the first picture: " + first);
		assertTrue(later < 0.3, "and there must be nothing left of it: " + later);
		clips.forEach(Clip::delete);
		setBlocks(wall, wall.offset(95, 31, 15), Blocks.AIR);
		ctx.waitTicks(10);
	}

	/** Line of sight zooms in on a drone that's far away, and out again while it's hidden. */
	private void zoom() {
		park(feet.getX() + 0.5, 25, feet.getZ() - 55, 180);
		look(CameraView.LINE_OF_SIGHT);
		Path screen = lastFrame(ctx, "74-screen-60-blocks");
		look(CameraView.FPV);
		start(true, CameraView.LINE_OF_SIGHT);
		ctx.waitTicks(40);
		// Something in between, close to the pilot.
		BlockPos hide = feet.offset(-6, 2, -8);
		setBlocks(hide, hide.offset(12, 8, 0), Blocks.STONE);
		ctx.waitTicks(100);
		look(CameraView.LINE_OF_SIGHT);
		Path hidden = lastFrame(ctx, "74-screen-hidden");
		look(CameraView.FPV);
		List<Clip> clips = stop(1);
		BufferedImage near = clips.get(0).frame(1.5);
		BufferedImage wide = clips.get(0).frame(clips.get(0).seconds() - 0.3);
		save(near, "74-video-zoomed");
		save(wide, "74-video-hidden");
		int without = droneWidth(read(screen));
		int with = droneWidth(near);
		double diff = meanBlockDifference(wide, read(hidden), false);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: at 60 blocks the drone is %d pixels wide, zoomed %d; hidden, the video is %.1f from the unzoomed screen%n",
			without, with, diff);
		assertTrue(with >= 10 && with >= 3 * without, "zoomed in, you should be able to see the drone: " + without + " -> " + with + " pixels wide");
		assertTrue(diff < 4, "while it's hidden, the camera should zoom out: " + diff);
		clips.forEach(Clip::delete);
		setBlocks(hide, hide.offset(12, 8, 0), Blocks.AIR);
	}

	/** Full bright is for what the drone sees, not for the pilot's own eyes: at night, one frame has both. */
	private void brightAndDark() {
		world.getServer().runCommand("time set midnight");
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.FULL_BRIGHT);
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		ctx.waitTicks(20);
		Path screen = lastFrame(ctx, "75-screen-bright");
		start(false, CameraView.CHASE, CameraView.LINE_OF_SIGHT);
		ctx.waitTicks(30);
		Path during = lastFrame(ctx, "75-screen-bright-while-recording");
		List<Clip> clips = stop(2);
		save(clips.get(0).frame(1), "75-video-chase-bright");
		save(clips.get(1).frame(1), "75-video-line-of-sight-dark");
		double bright = groundLuma(clips.get(0).frame(1));
		double dark = groundLuma(clips.get(1).frame(1));
		int changed = pixelsThatDiffer(screen, during);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: full bright at night: ground %.0f in the chase video, %.0f in line of sight, %d pixels of the screen changed%n",
			bright, dark, changed);
		assertTrue(bright > 2 * dark, "the drone's view is fully bright, the pilot's own isn't: " + bright + ", " + dark);
		assertTrue(changed < 20, "the screen stays as bright as it was: " + changed + " pixels changed");
		clips.forEach(Clip::delete);
		ctx.runOnClient(mc -> ClientConfig.get().vision = ClientConfig.Vision.NORMAL);
		world.getServer().runCommand("time set day");
	}

	/** A detonation: the goggles come off, but the outside cameras stay for 3 seconds and have it in the video. */
	private void explosion() {
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a blockflight:radio");
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.ENTITY);
		BlockPos spot = feet.offset(3, 0, -9);
		setBlocks(spot.offset(4, 0, -3), spot.offset(4, 5, 3), Blocks.PURPUR_BLOCK);
		world.getServer().computeOnServer(srv -> FpvClientGameTest.spawnKamikaze(srv, spot, 3));
		ctx.waitTicks(10);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active(), 60);
		ctx.waitTicks(5);
		start(false, CameraView.values());
		ctx.waitTicks(30);
		ctx.getInput().pressKey(Bindings.key(Action.ARM_PAYLOAD));
		ctx.waitTicks(5);
		double at = ctx.computeOnClient(mc -> Recorder.get().elapsedSeconds());
		ctx.getInput().pressKey(Bindings.key(Action.DETONATE));
		ctx.waitFor(mc -> !FpvSession.get().active(), 60);
		ctx.waitFor(mc -> !LostVideo.showing(), 60);
		waitUntil(at + 5);
		Path screen = lastFrame(ctx, "76-screen-after");
		ctx.waitTicks(5);
		List<Clip> clips = stop(3);
		assertTrue(clips.get(0).frames == clips.get(1).frames && clips.get(1).frames == clips.get(2).frames, "still equally long: " + clips);
		// The FPV camera is lost with the drone, so its file has what the screen shows then, only without the HUD.
		BufferedImage body = clips.get(0).frame(at + 4.8);
		double hud = meanBlockDifference(body, read(screen), false);
		assertTrue(hud < 10, "after the flight the files show the screen: " + hud);
		for (int i = 0; i < 3; i++) {
			String view = CameraView.values()[i].name().toLowerCase(Locale.ROOT);
			BufferedImage before = clips.get(i).frame(at - 0.2);
			BufferedImage after = clips.get(i).frame(at + 2.5);
			BufferedImage end = clips.get(i).frame(at + 4.8);
			save(before, "76-video-" + view + "-1-before");
			save(clips.get(i).frame(at + 0.4), "76-video-" + view + "-2-blast");
			save(after, "76-video-" + view + "-3-after");
			save(end, "76-video-" + view + "-4-end");
			double there = meanBlockDifference(after, before, false);
			double gone = meanBlockDifference(after, body, false);
			double last = meanBlockDifference(end, body, false);
			System.out.printf(Locale.ROOT, "[blockflight-test] views: %s 2.5 s after the blast is %.1f from before it and %.1f from the pilot's own view; at the end %.1f from that%n",
				view, there, gone, last);
			assertTrue(last < 2, "after 3 s every file shows the screen again, but " + view + " is " + last + " from it");
			if (i == 0) assertTrue(gone < 2, "the FPV camera is lost at once: " + gone);
			else assertTrue(there < gone / 2, "the " + view + " camera should stay: " + there + " from before the blast, " + gone + " from the pilot's view");
		}
		clips.forEach(Clip::delete);
		world.getServer().runCommand("kill @e[type=item]");
		build();
	}

	/** When the screen gets too slow to fly, the other views get fewer pictures, one at a time, and the pilot is told. The files stay equally long. */
	private void tooSlow() {
		ctx.runOnClient(mc -> ClientConfig.get().recording.fps = 60);
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		slowDown = 35;
		start(false, CameraView.CHASE, CameraView.LINE_OF_SIGHT);
		assertTrue(!ctx.computeOnClient(mc -> Recorder.get().reduced()), "not from the start");
		waitUntil(5);
		boolean reduced = ctx.computeOnClient(mc -> Recorder.get().reduced());
		int[] from = drawn();
		double t0 = ctx.computeOnClient(mc -> Recorder.get().elapsedSeconds());
		waitUntil(7);
		int[] to = drawn();
		double seconds = ctx.computeOnClient(mc -> Recorder.get().elapsedSeconds()) - t0;
		slowDown = 0;
		List<Clip> clips = stop(2);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: on a slow screen %.1f and %.1f pictures a second, files of %d and %d frames%n",
			(to[0] - from[0]) / seconds, (to[1] - from[1]) / seconds, clips.get(0).frames, clips.get(1).frames);
		assertTrue(reduced, "a screen with less than 50 fps should make the other views give way");
		assertTrue(Math.abs((to[0] - from[0]) - (to[1] - from[1])) <= 2, "both views get as many pictures: " + (to[0] - from[0]) + ", " + (to[1] - from[1]));
		assertTrue((to[0] - from[0] + to[1] - from[1]) / seconds < 1000.0 / 35 + 1, "never more than one per screen frame");
		assertTrue(clips.get(0).frames == clips.get(1).frames, "equally long all the same: " + clips);
		clips.forEach(Clip::delete);
		ctx.runOnClient(mc -> ClientConfig.get().recording.fps = FPS);
	}

	/** An encoder that falls behind for seconds loses pictures. But its file stays as long as the others, or it would be out of sync from there on. */
	private void oneEncoderFallsBehind() {
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		Path slow = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("fpv_recordings/slow_chase.mp4")); // (see standInFfmpeg)
		try {
			Files.createDirectories(slow.getParent());
			Files.createFile(slow);
			start(false, CameraView.FPV, CameraView.CHASE);
			waitUntil(6);
			List<Clip> clips = stop(2);
			System.out.printf(Locale.ROOT, "[blockflight-test] views: with one encoder behind for 4 s, files of %d and %d frames%n", clips.get(0).frames, clips.get(1).frames);
			assertTrue(clips.get(0).frames == clips.get(1).frames && clips.get(0).frames > 5 * FPS, "a slow encoder must not make its file shorter: " + clips);
			clips.forEach(Clip::delete);
			Files.delete(slow);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	/** A view that can't be drawn (a clash with another mod, say) only ends its own file. The screen and the other files go on as if nothing had happened. */
	private void oneFails() {
		park(feet.getX() + 0.5, 5, feet.getZ() - 14, 180);
		Path before = lastFrame(ctx, "77-screen-before-a-failure");
		start(false, CameraView.values());
		ctx.waitTicks(20);
		// Its camera fails, before anything has been drawn...
		ctx.runOnClient(mc -> set(get(recordings().get(1), "extra"), "camera", null));
		ctx.waitTicks(20);
		theScreenIsTheSame(before, "77-screen-after-a-failure", 2);
		// ...and the next one in the middle of the world.
		failInTheWorld = true;
		ctx.waitTicks(20);
		failInTheWorld = false;
		theScreenIsTheSame(before, "77-screen-after-another", 1);
		List<Clip> clips = stop(1);
		assertTrue(clips.get(0).file.toString().endsWith("_fpv.mp4"), "" + clips);
		double diff = meanBlockDifference(clips.get(0).frame(clips.get(0).seconds() - 0.2), read(before), false);
		assertTrue(diff < 3, "the file that's left has the FPV view until the end: " + diff);
		clips.forEach(Clip::delete);
		ctx.runOnClient(mc -> clearChat(mc));
	}

	private void theScreenIsTheSame(Path before, String name, int filesLeft) {
		assertTrue(ctx.computeOnClient(mc -> Recorder.get().isRecording() && recordings().size() == filesLeft), filesLeft + " should go on");
		ctx.runOnClient(mc -> clearChat(mc)); // it says which one ended
		ctx.waitTicks(5);
		int changed = pixelsThatDiffer(before, lastFrame(ctx, name));
		System.out.println("[blockflight-test] views: after a view failed, " + filesLeft + " files go on, " + changed + " pixels of the screen changed");
		assertTrue(changed < 20, "a view that fails must not change the screen, but " + changed + " pixels did");
	}

	/**
	 * With a shader pack (Iris), so not one of the usual parts. Its pictures are never quite still, so this only says how far they are from each other. A video or a
	 * screen that is far from the one before has something of another view smeared into it.
	 */
	private void withAShaderPack() {
		setBlocks(feet.offset(-6, -1, -12), feet.offset(0, -1, -4), Blocks.WATER);
		ctx.runOnClient(mc -> ClientConfig.get().recording.views = new ArrayList<>(List.of(CameraView.values())));
		park(feet.getX() + 0.5, 3, feet.getZ() - 14, 180);
		Path[] onScreen = new Path[3];
		for (CameraView v : new CameraView[] {CameraView.CHASE, CameraView.LINE_OF_SIGHT, CameraView.FPV}) {
			look(v);
			ctx.waitTicks(30);
			onScreen[v.ordinal()] = lastFrame(ctx, "79-screen-" + v.name().toLowerCase(Locale.ROOT));
		}
		System.out.println("[blockflight-test] views: pack: recording now");
		start(false, CameraView.values());
		waitUntil(4);
		Path during = lastFrame(ctx, "79-screen-fpv-while-recording");
		waitUntil(6);
		List<Clip> clips = stop(3);
		System.out.printf(Locale.ROOT, "[blockflight-test] views: pack: while recording, the screen is %.1f from before%n", meanBlockDifference(read(onScreen[0]), read(during), false));
		for (int i = 0; i < 3; i++) {
			Clip c = clips.get(i);
			BufferedImage frame = c.frame(4);
			save(frame, "79-video-" + CameraView.values()[i].name().toLowerCase(Locale.ROOT));
			System.out.printf(Locale.ROOT, "[blockflight-test] views: pack: the %s video is %.1f, %.1f and %.1f from the FPV, chase and line-of-sight screens%n", CameraView.values()[i],
				meanBlockDifference(frame, read(onScreen[0]), false), meanBlockDifference(frame, read(onScreen[1]), false), meanBlockDifference(frame, read(onScreen[2]), false));
		}
		// Another view on the screen, in flight: what's loaded has to do.
		start(false, CameraView.FPV, CameraView.CHASE);
		waitUntil(1.5);
		System.out.println("[blockflight-test] views: pack: chase on the screen now");
		look(CameraView.CHASE);
		waitUntil(4);
		Path chase = lastFrame(ctx, "79-screen-chase-later");
		clips = stop(2);
		BufferedImage fpv = clips.get(0).frame(clips.get(0).seconds() - 0.3);
		save(fpv, "79-video-fpv-later");
		System.out.printf(Locale.ROOT, "[blockflight-test] views: pack: with chase on the screen, that is %.1f from before, and the FPV video %.1f%n",
			meanBlockDifference(read(onScreen[1]), read(chase), false), meanBlockDifference(fpv, read(onScreen[0]), false));
		look(CameraView.FPV);
		setBlocks(feet.offset(-6, -1, -12), feet.offset(0, -1, -4), Blocks.SMOOTH_SANDSTONE);
	}

	// ------------------------------------------------------------------ helpers

	/** Coloured walls and pillars on a pale floor, so that every view is different. Above it nothing but sky. */
	private void build() {
		tp(feet.getX() + 0.5, 0, feet.getZ() + 0.5, 180, 0);
		ctx.waitTicks(40);
		setBlocks(feet.offset(-20, -3, -50), feet.offset(20, -1, 9), Blocks.SMOOTH_SANDSTONE);
		setBlocks(feet.offset(-20, 0, -50), feet.offset(20, 12, 9), Blocks.AIR);
		setBlocks(feet.offset(-20, 0, -50), feet.offset(20, 11, -50), Blocks.REDSTONE_BLOCK);
		setBlocks(feet.offset(20, 0, -50), feet.offset(20, 11, 9), Blocks.LAPIS_BLOCK);
		setBlocks(feet.offset(-20, 0, 9), feet.offset(20, 5, 9), Blocks.PUMPKIN);
		setBlocks(feet.offset(-8, 0, -25), feet.offset(-7, 6, -24), Blocks.EMERALD_BLOCK);
		setBlocks(feet.offset(6, 0, -18), feet.offset(7, 9, -17), Blocks.DIAMOND_BLOCK);
		tp(feet.getX() + 0.5, 0, feet.getZ() + 0.5, 180, 0);
		ctx.waitTicks(40);
	}

	private void setBlocks(BlockPos from, BlockPos to, Block block) {
		world.getServer().runOnServer(srv -> setBox(srv.overworld(), from, to, block));
	}

	private void tp(double x, double y, double z, double yaw, double pitch) {
		world.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.1f %.1f", x, y, z, yaw, pitch));
	}

	/** A drone that stands still in the air: a Freecam that passes through blocks parks where it is while it's disarmed. */
	private void park(double x, double y, double z, float yaw) {
		if (!ctx.computeOnClient(mc -> FpvSession.get().active())) {
			ctx.runOnClient(mc -> {
				ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM;
				ClientConfig.get().freecamGhost = true;
			});
			ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
			ctx.waitFor(mc -> FpvSession.get().active(), 40);
		}
		ctx.runOnClient(mc -> {
			DroneState s = FpvSession.get().state();
			s.resetAt(x, y, z, yaw);
			clearChat(mc);
		});
		ctx.waitTicks(30); // for the ground there to be ready
	}

	private void leave() {
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> !FpvSession.get().active(), 40);
	}

	/** Switches the screen to a view. */
	private void look(CameraView view) {
		ctx.runOnClient(mc -> {
			ClientConfig.get().cameraView = view;
			clearChat(mc);
		});
		ctx.waitTicks(10);
	}

	private static void clearChat(Minecraft mc) {
		//? if >=26.1 {
		mc.gui.hud.getChat().clearMessages(true);
		//?} else {
		/*mc.gui.getChat().clearMessages(true);
		*///?}
	}

	private void start(boolean zoom, CameraView... views) {
		ctx.runOnClient(mc -> {
			ClientConfig.get().recording.views = new ArrayList<>(List.of(views));
			ClientConfig.get().recording.zoomLineOfSight = zoom;
			clearChat(mc);
		});
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> Recorder.get().isRecording(), 200);
	}

	private static void failInTheWorld() {
		if (failInTheWorld && ExtraViews.drawing()) throw new IllegalStateException("a test: this view can't be drawn");
	}

	private List<Clip> stop(int files) {
		List<Path> before = ctx.computeOnClient(mc -> Recorder.get().lastFiles());
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> !Recorder.get().lastFiles().equals(before), 400);
		List<Path> saved = ctx.computeOnClient(mc -> Recorder.get().lastFiles());
		assertTrue(saved.size() == files, files + " files expected, got " + saved);
		List<Clip> clips = saved.stream().map(Clip::of).toList();
		for (Clip c : clips) System.out.printf(Locale.ROOT, "[blockflight-test] views: %s, %d frames of %dx%d%n", c.file.getFileName(), c.frames, c.w, c.h);
		return clips;
	}

	private void waitUntil(double seconds) {
		while (ctx.computeOnClient(mc -> Recorder.get().elapsedSeconds()) < seconds) ctx.waitTick();
	}

	/** How many pictures have been drawn for each file so far. */
	private int[] drawn() {
		return ctx.computeOnClient(mc -> recordings().stream().mapToInt(r -> (int) get(r, "drawn")).toArray());
	}

	private static List<?> recordings() {
		return (List<?>) get(Recorder.get(), "recordings");
	}

	private static Object get(Object of, String field) {
		return field(of, field, f -> f.get(of));
	}

	private static void set(Object of, String field, Object value) {
		field(of, field, f -> {
			f.set(of, value);
			return null;
		});
	}

	private interface FieldUse {
		Object with(Field f) throws IllegalAccessException;
	}

	private static Object field(Object of, String name, FieldUse use) {
		try {
			Field f = of.getClass().getDeclaredField(name);
			f.setAccessible(true);
			return use.with(f);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static BufferedImage read(Path png) {
		try {
			return ImageIO.read(png.toFile());
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private void save(BufferedImage picture, String name) {
		save(picture, screenshots.resolve(name + ".png"));
	}

	static void save(BufferedImage picture, Path png) {
		try {
			ImageIO.write(picture, "png", png.toFile());
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private static int pixelsThatDiffer(Path a, Path b) {
		return pixelsThatDiffer(a, b, 1, 1);
	}

	/** Only in that much of the pictures, from the left and from the top (0..1): without the hand, the hotbar and what pops up on the right, say. */
	static int pixelsThatDiffer(Path a, Path b, double left, double top) {
		BufferedImage x = read(a);
		BufferedImage y = read(b);
		int n = 0;
		for (int j = 0; j < (int) (x.getHeight() * top); j++) {
			for (int i = 0; i < (int) (x.getWidth() * left); i++) {
				int p = x.getRGB(i, j);
				int q = y.getRGB(i, j);
				if (Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)) + Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) + Math.abs((p & 0xFF) - (q & 0xFF)) > 12) n++;
			}
		}
		return n;
	}

	private static double luma(int rgb) {
		return 0.2126 * (rgb >> 16 & 0xFF) + 0.7152 * (rgb >> 8 & 0xFF) + 0.0722 * (rgb & 0xFF);
	}

	/** How wide (pixels) the dark thing in the middle of a picture of the sky is. */
	private static int droneWidth(BufferedImage img) {
		double sky = luma(img.getRGB(img.getWidth() / 2, img.getHeight() / 6));
		int left = img.getWidth();
		int right = -1;
		for (int y = img.getHeight() / 2 - 20; y < img.getHeight() / 2 + 20; y++) {
			for (int x = img.getWidth() / 2 - 40; x < img.getWidth() / 2 + 40; x++) {
				if (Math.abs(luma(img.getRGB(x, y)) - sky) > 40) {
					left = Math.min(left, x);
					right = Math.max(right, x);
				}
			}
		}
		return Math.max(0, right - left + 1);
	}

	/** How bright the lower third of a picture is: there's ground in it, no sky. */
	private static double groundLuma(BufferedImage img) {
		double sum = 0;
		int n = 0;
		for (int y = img.getHeight() * 2 / 3; y < img.getHeight(); y += 2) {
			for (int x = 0; x < img.getWidth(); x += 2, n++) sum += luma(img.getRGB(x, y));
		}
		return sum / n;
	}
}
