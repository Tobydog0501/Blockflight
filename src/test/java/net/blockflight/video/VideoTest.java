package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VideoTest {
	@TempDir
	Path dir;

	@Test
	void movWriterIndexesEverySample() throws IOException {
		Path file = dir.resolve("a.mov");
		int[] durations = {1, 1, 3, 1, 2, 2, 2, 1, 1, 5};
		List<byte[]> samples = new ArrayList<>();
		try (MovWriter w = new MovWriter(file, 64, 48, 30)) {
			for (int i = 0; i < durations.length; i++) {
				byte[] s = new byte[100 + i * 7];
				java.util.Arrays.fill(s, (byte) i);
				samples.add(s);
				w.addSample(s, durations[i]);
			}
		}
		MovReader r = new MovReader(file);
		assertEquals(List.of("ftyp", "mdat", "moov"), r.topLevel);
		assertEquals("jpeg", r.fourcc);
		assertEquals(64, r.width);
		assertEquals(48, r.height);
		assertEquals(30, r.timescale);
		assertEquals(19, r.mediaDuration);
		assertEquals(durations.length, r.sizes.size());
		assertEquals(durations.length, r.offsets.size());
		for (int i = 0; i < durations.length; i++) {
			assertEquals(durations[i], r.durations.get(i));
			assertArrayEquals(samples.get(i), r.sample(i));
		}
	}

	@Test
	void mjpegEncoderMakesPlayableFramesAndStretchesGaps() throws Exception {
		Path file = dir.resolve("b.mov");
		int w = 32;
		int h = 16;
		ConcurrentLinkedQueue<byte[]> recycled = new ConcurrentLinkedQueue<>();
		MjpegMovEncoder enc = new MjpegMovEncoder(w, h, 30, file, 0.9F, 2, recycled::add);
		long[] slots = {0, 1, 2, 5, 6, 7};
		for (int i = 0; i < slots.length; i++) {
			byte[] rgba = new byte[w * h * 4];
			for (int p = 0; p < w * h; p++) {
				boolean top = p / w < h / 2;
				rgba[p * 4] = (byte) (top ? 255 : 0); // red on top
				rgba[p * 4 + 2] = (byte) (top ? 0 : 255); // blue below
				rgba[p * 4 + 3] = (byte) 255;
			}
			while (!enc.offer(rgba, slots[i])) {
				Thread.sleep(1);
			}
		}
		assertTrue(enc.close(10, 10_000));
		assertNull(enc.error());
		assertEquals(slots.length, recycled.size());

		MovReader r = new MovReader(file);
		assertEquals(List.of(1, 1, 3, 1, 1, 3), r.durations);
		assertEquals(10, r.mediaDuration);
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(r.sample(3)));
		assertNotNull(img);
		assertEquals(w, img.getWidth());
		int topRgb = img.getRGB(w / 2, 2);
		int bottomRgb = img.getRGB(w / 2, h - 3);
		assertTrue(((topRgb >> 16) & 0xFF) > 200 && (topRgb & 0xFF) < 60, "top should be red: " + Integer.toHexString(topRgb));
		assertTrue((bottomRgb & 0xFF) > 200 && ((bottomRgb >> 16) & 0xFF) < 60, "bottom should be blue: " + Integer.toHexString(bottomRgb));
	}

	@Test
	void anEncoderThatFallsBehindKeepsItsFileInSync() throws Exception {
		Path file = dir.resolve("c.mov");
		MjpegMovEncoder enc = new MjpegMovEncoder(8, 8, 30, file, 0.8F, 1, b -> {
		});
		assertTrue(enc.offer(new byte[8 * 8 * 4], 0));
		while (!enc.offer(new byte[8 * 8 * 4], 1000)) Thread.sleep(1);
		assertTrue(enc.close(1001, 10_000));
		assertEquals(List.of(1000, 1), new MovReader(file).durations, "the picture before a gap lasts until the next one, however long that takes");
	}

	@Test
	void aMovieHasItsSoundBetweenThePictures() throws IOException {
		Path file = dir.resolve("sound.mov");
		byte[] sound = new byte[4 * 48000];
		new java.util.Random(1).nextBytes(sound);
		try (MovWriter w = new MovWriter(file, 64, 48, 30)) {
			for (int i = 0; i < 30; i++) {
				w.addSample(new byte[100 + i], 1);
				if (i % 10 == 5) w.addSound(java.util.Arrays.copyOfRange(sound, (i / 10) * 64000, (i / 10 + 1) * 64000), 64000, 48000);
			}
		}
		MovReader r = new MovReader(file);
		assertEquals(30, r.sizes.size(), "the pictures are as they were");
		assertEquals(30, r.mediaDuration);
		assertEquals("sowt", r.soundFourcc);
		assertEquals(48000, r.soundRate);
		assertEquals(48000, r.soundFrames, "a second of sound for a second of pictures");
		org.junit.jupiter.api.Assertions.assertArrayEquals(sound, r.sound);
	}

	/** The built-in encoder takes the sound in pieces of any size and writes few big ones. */
	@Test
	void theBuiltInEncoderKeepsTheSoundWhole() throws Exception {
		Path file = dir.resolve("whole.mov");
		MjpegMovEncoder enc = new MjpegMovEncoder(32, 16, 30, file, 0.8F, 1, b -> {
		});
		var sink = enc.sound();
		byte[] sound = new byte[4 * 70001];
		new java.util.Random(2).nextBytes(sound);
		for (int at = 0, n; at < sound.length; at += n) {
			n = Math.min(4 * 777, sound.length - at);
			sink.write(java.util.Arrays.copyOfRange(sound, at, at + n), n);
		}
		sink.close();
		assertTrue(enc.offer(new byte[32 * 16 * 4], 0));
		assertTrue(enc.close(44, 20_000));
		MovReader r = new MovReader(file);
		org.junit.jupiter.api.Assertions.assertArrayEquals(sound, r.sound);
		assertEquals(44, r.mediaDuration);
	}

	@Test
	void joiningCopiesThePicturesAndAddsTheSound() {
		var cmd = FfmpegEncoder.joinCommand("ffmpeg", Path.of("/v/a.mp4"), Path.of("/v/a.wav"), Path.of("/v/a_joining.mp4"));
		String line = String.join(" ", cmd);
		assertTrue(line.contains("-i " + Path.of("/v/a.mp4").toAbsolutePath() + " -i " + Path.of("/v/a.wav").toAbsolutePath()), line);
		assertTrue(line.contains("-c:v copy -c:a aac"), line);
		assertTrue(line.endsWith(Path.of("/v/a_joining.mp4").toAbsolutePath().toString()), line);
	}

	@Test
	void ffmpegCommandLine() {
		List<String> cmd = FfmpegEncoder.command("/x/ffmpeg", "-c:v libx264 -metadata title=\"My flight\"", 1920, 1080, 60,
			PixelFormat.RGBA, Path.of("/v/out.mp4"));
		assertEquals("/x/ffmpeg", cmd.get(0));
		assertTrue(cmd.containsAll(List.of("-video_size", "1920x1080", "-framerate", "60", "-pix_fmt", "rgba")));
		assertEquals(List.of("-c:v", "libx264", "-metadata", "title=My flight", "/v/out.mp4"), cmd.subList(cmd.size() - 5, cmd.size()));
		assertEquals(FfmpegEncoder.splitArgs(FfmpegEncoder.DEFAULT_ARGS), FfmpegEncoder.command("f", " ", 2, 2, 30, PixelFormat.RGBA, Path.of("o.mp4"))
			.subList(13, 13 + FfmpegEncoder.splitArgs(FfmpegEncoder.DEFAULT_ARGS).size()));
		assertTrue(!cmd.contains("bt709"), "RGBA input is converted by ffmpeg, which picks the matrix");
	}

	@Test
	void ffmpegCommandLineForGpuConvertedFrames() {
		List<String> cmd = FfmpegEncoder.command("ffmpeg", HwEncoder.NVENC.args, 1920, 1080, 60, PixelFormat.NV12, Path.of("o.mp4"));
		int input = cmd.indexOf("-i");
		List<String> in = cmd.subList(0, input);
		List<String> out = cmd.subList(input + 2, cmd.size());
		assertEquals("nv12", in.get(in.indexOf("-pix_fmt") + 1));
		// The raw frames are BT.709 limited range: say so for the input, and tag the output (before the user's args).
		for (List<String> side : List.of(in, out)) {
			assertTrue(String.join(" ", side).contains("-color_range tv -colorspace bt709 -color_primaries bt709 -color_trc bt709"), side.toString());
		}
		assertTrue(out.indexOf("-colorspace") < out.indexOf("-c:v"), "user args come last so they can override");
		assertEquals(Path.of("o.mp4").toAbsolutePath().toString(), cmd.get(cmd.size() - 1));
	}

	@Test
	void frameSizes() {
		assertEquals(1920 * 1080 * 4, PixelFormat.RGBA.frameBytes(1920, 1080));
		assertEquals(1920 * 1080 * 3 / 2, PixelFormat.NV12.frameBytes(1920, 1080));
		assertEquals(8 * 2 + 8, PixelFormat.NV12.frameBytes(8, 2));
	}

	@Test
	void hardwareEncodersAreReadFromTheEncoderList() {
		String listing = """
			Encoders:
			 V..... = Video
			 ------
			 V....D libx264              libx264 H.264 / AVC / MPEG-4 AVC (codec h264)
			 V....D h264_amf             AMD AMF H.264 Encoder (codec h264)
			 V....D h264_nvenc           NVIDIA NVENC H.264 encoder (codec h264)
			 V....D hevc_nvenc           NVIDIA NVENC hevc encoder (codec hevc)
			 A....D aac                  AAC (Advanced Audio Coding)
			 V..... h264_qsv_fake        not a match
			""";
		// Preference order, not listing order.
		assertEquals(List.of(HwEncoder.NVENC, HwEncoder.AMF), HwEncoder.listed(listing));
		assertEquals(List.of(), HwEncoder.listed("V....D libx264 libx264 H.264"));
	}

	@Test
	void hardwareEncoderCommands() {
		List<String> test = HwEncoder.NVENC.testCommand("ffmpeg");
		assertEquals("ffmpeg", test.get(0));
		assertTrue(test.containsAll(List.of("-nostdin", "lavfi", "h264_nvenc", "nv12")));
		assertEquals(List.of("-f", "null", "-"), test.subList(test.size() - 3, test.size()));
		assertTrue(!test.contains("-movflags"), "the null muxer has no movflags");
		for (HwEncoder e : HwEncoder.values()) {
			List<String> cmd = FfmpegEncoder.command("ffmpeg", e.args, 1920, 1080, 60, PixelFormat.NV12, Path.of("o.mp4"));
			assertTrue(cmd.containsAll(List.of("-c:v", e.codec, "-movflags", "+faststart")), e + ": " + cmd);
		}
	}
}
