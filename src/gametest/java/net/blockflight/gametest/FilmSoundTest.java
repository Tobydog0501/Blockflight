package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;
import static net.blockflight.gametest.FpvClientGameTest.sticks;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ClientConfig.CameraView;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.mixin.SoundEngineAccessor;
import net.blockflight.client.mixin.SoundManagerAccessor;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.sound.SoundTap;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModItems;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Sound in recordings: three views filmed at once, the drone far from its pilot, first with the motors on and then with a siren beside the pilot. Each video has
 * to hear that from its own camera, as long as the pictures and at the right time. Then an MP4, whose sound is put into it at the end.
 */
final class FilmSoundTest extends TestSite {
	/** The longest sounds of the game, 7 to 18 seconds. */
	private static final List<String> LONG = List.of("entity.ender_dragon.death", "entity.enderman.stare", "entity.wither.spawn", "item.elytra.flying", "block.portal.travel",
		"entity.warden.emerge", "entity.wither.death", "block.end_portal.spawn");

	private FilmSoundTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(2300, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FilmSoundTest(ctx, world).run();
	}

	// ------------------------------------------------------------------ files

	/** What's heard in a video: left and right by turns, 48000 frames a second; and how long its pictures are, in seconds. */
	private record Heard(float[] lr, double pictures) {
		double seconds() {
			return lr.length / 96000.0;
		}

		/** How loud a side is from a to b seconds (dB). side: 0 left, 1 right, 2 both. */
		double loud(int side, double a, double b) {
			double sum = 0;
			int from = (int) (a * 48000);
			int to = (int) Math.min(lr.length / 2.0, b * 48000);
			for (int i = from; i < to; i++) sum += side == 2 ? lr[2 * i] * lr[2 * i] + lr[2 * i + 1] * lr[2 * i + 1] : lr[2 * i + side] * lr[2 * i + side];
			return 10 * Math.log10(sum / Math.max(1, to - from) + 1e-10);
		}

		/** When it first gets louder than this (dB), looking from a on, in steps of 5 ms. */
		double starts(double a, double than) {
			for (double t = a; t < seconds() - 0.01; t += 0.005) if (loud(2, t, t + 0.005) > than) return t;
			return Double.NaN;
		}
	}

	private static float[] samples(byte[] pcm) {
		ByteBuffer b = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
		float[] out = new float[pcm.length / 2];
		for (int i = 0; i < out.length; i++) out[i] = b.getShort() / 32768F;
		return out;
	}

	/** Reads the sound track of one of our MOV files. */
	private static Heard mov(Path file) {
		try {
			byte[] all = Files.readAllBytes(file);
			ByteBuffer b = ByteBuffer.wrap(all);
			List<int[]> tracks = new ArrayList<>();
			for (int[] moov : boxes(b, all, 0, all.length, "moov")) tracks.addAll(boxes(b, all, moov[0], moov[1], "trak"));
			assertTrue(tracks.size() == 2, file.getFileName() + " should have a video and a sound track: " + tracks.size());
			int[] pictures = inside(b, all, tracks.get(0), "mdia", "mdhd");
			double seconds = b.getInt(pictures[0] + 16) / (double) b.getInt(pictures[0] + 12);
			int[] stbl = inside(b, all, tracks.get(1), "mdia", "minf", "stbl");
			int[] runs = inside(b, all, stbl, "stsc");
			int[] offsets = inside(b, all, stbl, "co64");
			ByteArrayOutputStream pcm = new ByteArrayOutputStream();
			for (int i = 0; i < b.getInt(offsets[0] + 4); i++) {
				int frames = 0;
				for (int k = 0; k < b.getInt(runs[0] + 4); k++) if (i + 1 >= b.getInt(runs[0] + 8 + 12 * k)) frames = b.getInt(runs[0] + 12 + 12 * k);
				pcm.write(all, (int) b.getLong(offsets[0] + 8 + 8 * i), frames * 4);
			}
			return new Heard(samples(pcm.toByteArray()), seconds);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static int[] inside(ByteBuffer b, byte[] all, int[] box, String... path) {
		for (String type : path) box = boxes(b, all, box[0], box[1], type).get(0);
		return box;
	}

	/** Where the contents of the boxes of a type begin and end. */
	private static List<int[]> boxes(ByteBuffer b, byte[] all, int from, int to, String type) {
		List<int[]> out = new ArrayList<>();
		for (int p = from; p + 8 <= to; ) {
			long size = Integer.toUnsignedLong(b.getInt(p));
			int header = 8;
			if (size == 1) {
				size = b.getLong(p + 8);
				header = 16;
			}
			if (new String(all, p + 4, 4, StandardCharsets.US_ASCII).equals(type)) out.add(new int[] {p + header, (int) (p + size)});
			p += (int) size;
		}
		return out;
	}

	// ------------------------------------------------------------------ the test

	private void config(java.util.function.Consumer<ClientConfig.Recording> what) {
		ctx.runOnClient(mc -> what.accept(ClientConfig.get().recording));
	}

	private double film() {
		return ctx.computeOnClient(mc -> Recorder.get().elapsedSeconds());
	}

	private void record() {
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> Recorder.get().isRecording(), 200);
	}

	private List<Path> stopRecording() {
		List<Path> before = ctx.computeOnClient(mc -> Recorder.get().lastFiles());
		ctx.getInput().pressKey(Bindings.key(Action.RECORD));
		ctx.waitFor(mc -> !Recorder.get().isRecording() && Recorder.get().lastFiles() != before, 1200);
		return ctx.computeOnClient(mc -> Recorder.get().lastFiles());
	}

	/** Whether the samples of one of the game's sounds are in memory. */
	private boolean samplesOf(String sound) {
		return ctx.computeOnClient(mc -> SoundTap.pcm(((SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager()).blockflight$engine()).blockflight$buffers()
			.getCompleteBuffer(Identifier.withDefaultNamespace("sounds/" + sound + ".ogg")).join()).loaded());
	}

	private void throttle(float stick) {
		ctx.runOnClient(mc -> JoystickManager.get().setTestAxes(sticks(0, 0, stick, 0)));
	}

	@Override
	void test() {
		ctx.runOnClient(mc -> {
			mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
			mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(0.0); // the notice of new recipes makes a sound at any time
		});
		onServer((level, player) -> player.getInventory().add(new ItemStack(ModItems.RADIO)));
		ctx.waitTicks(3);
		BlockPos alarm = feet.offset(3, 0, 0);
		put(alarm, ModBlocks.DRONE_ALARM);
		world.getServer().computeOnServer(srv -> spawnDrone(srv, at(0, 0, -3), Frame.FIVE, true, null, null));
		ctx.waitTicks(10);
		threeViews(alarm);
		mp4();
	}

	private void threeViews(BlockPos alarm) {
		config(r -> {
			r.format = ClientConfig.Recording.Format.MOV_BUILTIN;
			r.resolution = ClientConfig.Recording.Resolution.WINDOW;
			r.fps = 30;
			r.views = List.of(CameraView.FPV, CameraView.CHASE, CameraView.LINE_OF_SIGHT);
		});
		Vec3 far = at(0, 6, -50);
		gogglesOn();
		takeOff(at(0, 3, -4));
		throttle(-0.2F);
		hang(far, 20);
		record();
		hang(far, 60);
		double quiet = film();
		ctx.getInput().pressKey(Bindings.key(Action.ARM)); // motors off
		hang(far, 20);
		// A sharp sound beside the pilot, to see that it's in time.
		double struck = film();
		command(String.format(java.util.Locale.ROOT, "playsound minecraft:block.anvil.land block @a %d %d %d 1", feet.getX() + 2, feet.getY(), feet.getZ()));
		hang(far, 50);
		double siren = film();
		put(alarm.east(), Blocks.REDSTONE_BLOCK);
		hang(far, 80);
		double over = film();
		List<Path> files = stopRecording();
		put(alarm.east(), Blocks.AIR);
		gogglesOff();
		assertTrue(files.size() == 3, "a file for each view: " + files);
		Heard fpv = mov(files.get(0));
		Heard chase = mov(files.get(1));
		Heard los = mov(files.get(2));
		for (Heard h : List.of(fpv, chase, los)) {
			assertTrue(Math.abs(h.seconds() - h.pictures()) < 0.002 && h.seconds() > over - 0.1, "the sound is as long as the pictures: " + h.seconds() + ", " + h.pictures() + " s");
		}
		double[] motors = {fpv.loud(2, 0.5, quiet - 0.2), chase.loud(2, 0.5, quiet - 0.2), los.loud(2, 0.5, quiet - 0.2)};
		say("sound of the motors: FPV %.0f dB, chase %.0f dB, line of sight %.0f dB", motors[0], motors[1], motors[2]);
		assertTrue(motors[0] > -35 && motors[1] > -35, "loud on board and from right behind");
		assertTrue(motors[2] < motors[1] - 10, "faint from 50 blocks away");
		double after = fpv.loud(2, quiet + 0.7, struck - 0.02);
		assertTrue(after < motors[0] - 25, "nothing once the motors are off: " + after);

		double hit = los.starts(quiet + 0.7, -45);
		say("an anvil at %.2f s of the video is heard at %.2f s", struck, hit);
		assertTrue(hit > struck - 0.01 && hit < struck + 0.25, "a sound is in the video when it was in the game, and never before: " + struck + ", " + hit);

		double[] wail = {fpv.loud(2, siren + 1.5, over - 0.1), chase.loud(2, siren + 1.5, over - 0.1), los.loud(2, siren + 1.5, over - 0.1)};
		say("a siren beside the pilot: FPV %.1f dB, chase %.1f dB, line of sight %.1f dB", wail[0], wail[1], wail[2]);
		// It carries 128 blocks: from 50 away it's 5 dB quieter.
		double expected = 20 * Math.log10((1 - 53 / 128.0) / (1 - 3 / 128.0));
		assertTrue(Math.abs(wail[0] - wail[2] - expected) < 1.5 && Math.abs(wail[1] - wail[2] - expected) < 1.5, "as much quieter as OpenAL would have it: " + expected);
		// The pilot watches the drone in the north; the siren is to their right.
		double right = los.loud(1, siren + 1.5, over - 0.1);
		double left = los.loud(0, siren + 1.5, over - 0.1);
		assertTrue(right > left + 6, "it's on the right: " + left + ", " + right);
	}

	private void mp4() {
		Path ffmpeg = FpvClientGameTest.standInFfmpeg(ctx);
		if (ffmpeg == null) return;
		config(r -> {
			r.format = ClientConfig.Recording.Format.MP4_FFMPEG;
			r.ffmpegPath = ffmpeg.toString();
			r.views = List.of();
		});
		try {
			ctx.waitTicks(20);
			// The siren takes a few seconds to run down, and music plays even at volume 0. Once they're stopped, no sound may be left behind.
			ctx.runOnClient(mc -> mc.getSoundManager().stop());
			ctx.waitFor(mc -> SoundTap.playing().isEmpty(), 100);
			assertTrue(ctx.computeOnClient(mc -> SoundTap.inMemory()) == 0 && !samplesOf("random/anvil_land"), "without a recording no samples are kept");
			record();
			ctx.waitTicks(5);
			// A recording mixes 80 ms after the game, and reads long sounds again in between. The shortest sounds last 36 ms, and none of them may get lost.
			for (String l : LONG) {
				command(String.format(java.util.Locale.ROOT, "playsound minecraft:%s block @a %d %d %d 0.001", l, feet.getX(), feet.getY(), feet.getZ()));
				ctx.waitTicks(2);
				command(String.format(java.util.Locale.ROOT, "playsound minecraft:entity.chicken.step block @a %d %d %d 1", feet.getX(), feet.getY(), feet.getZ()));
				ctx.waitTicks(4);
			}
			double clicked = film();
			command(String.format(java.util.Locale.ROOT, "playsound minecraft:block.anvil.land block @a %d %d %d 1", feet.getX(), feet.getY(), feet.getZ()));
			ctx.waitTicks(25);
			int inMemory = ctx.computeOnClient(mc -> SoundTap.inMemory());
			assertTrue(inMemory > 1 && samplesOf("random/anvil_land"), "read again for the recording: " + inMemory);
			Path file = stopRecording().get(0);
			waitUntil("the samples are gone again", 40, () -> ctx.computeOnClient(mc -> SoundTap.inMemory()) == 0 && !samplesOf("random/anvil_land"));
			Path beside = file.resolveSibling(file.getFileName().toString().replace(".mp4", ".wav"));
			Path joined = Path.of(file + ".joined.wav");
			assertTrue(Files.exists(joined) && !Files.exists(beside), "ffmpeg should get the sound, and it isn't left beside the video");
			byte[] wav = Files.readAllBytes(joined);
			Heard h = new Heard(samples(java.util.Arrays.copyOfRange(wav, 44, wav.length)), 0);
			assertTrue(h.seconds() > 1.2 && h.loud(2, 0, h.seconds()) > -50, "with what the player heard: " + h.seconds() + " s, " + h.loud(2, 0, h.seconds()) + " dB");
			int heard = 0;
			for (double t = 0; !Double.isNaN(t = h.starts(t, -40)) && t < clicked - 0.02; t += 0.15) heard++;
			say("%d of %d steps of a chicken are in the video", heard, LONG.size());
			assertTrue(heard == LONG.size(), "every step is heard: " + heard);
			// If it doesn't work out, both files stay.
			Files.createFile(file.resolveSibling("no_joining"));
			ctx.waitTicks(5);
			record();
			ctx.waitTicks(15);
			Path other = stopRecording().get(0);
			assertTrue(Files.size(other) > 0 && Files.exists(other.resolveSibling(other.getFileName().toString().replace(".mp4", ".wav"))), "video and sound stay beside each other");
			ctx.takeScreenshot("94-sound-beside-the-video");
			Files.delete(file.resolveSibling("no_joining"));
			// Without sound there's nothing to join.
			config(r -> r.sound = false);
			record();
			ctx.waitTicks(15);
			Path silent = stopRecording().get(0);
			assertTrue(!Files.exists(Path.of(silent + ".joined.wav")) && !Files.exists(silent.resolveSibling(silent.getFileName().toString().replace(".mp4", ".wav"))), "sound can be off");
			for (Path p : List.of(file, other, silent)) Files.delete(p); // (raw pictures: they're big)
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		config(r -> {
			r.sound = true;
			r.format = ClientConfig.Recording.Format.AUTO;
			r.ffmpegPath = "";
			r.resolution = ClientConfig.Recording.Resolution.P1080;
			r.fps = 60;
		});
		say("the sound of an MP4 is put into it, or stays beside it");
	}
}
