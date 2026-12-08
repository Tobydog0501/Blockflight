package net.blockflight.video;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Pipes raw frames (RGBA, or NV12 already converted on the GPU) into an ffmpeg process, which encodes them live
 * (H.264 .mp4 by default; see {@link HwEncoder} for the hardware encoders). ffmpeg runs at below-normal priority so
 * it yields to the game. If the game dies, ffmpeg sees the end of its input and still finishes the file.
 */
public final class FfmpegEncoder extends VideoEncoder<byte[]> {
	/** Software (libx264) output options, used when there is no working hardware encoder. */
	public static final String DEFAULT_ARGS = "-c:v libx264 -preset veryfast -crf 18 -pix_fmt yuv420p -movflags +faststart";
	/** How {@link PixelFormat#NV12} input is encoded; also tagged on the output so players show the right colors. */
	private static final List<String> NV12_COLOR = List.of(
		"-color_range", "tv", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709");

	private final Process process;
	private final OutputStream stdin;
	private final long finishTimeoutMs;

	public FfmpegEncoder(String ffmpeg, String args, int width, int height, int fps, PixelFormat input, Path file, Path log,
		long finishTimeoutMs, Consumer<byte[]> recycle) throws IOException {
		super(width, height, fps, file, recycle, 4, null);
		this.finishTimeoutMs = finishTimeoutMs;
		ProcessBuilder pb = new ProcessBuilder(command(ffmpeg, args, width, height, fps, input, file));
		pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
		pb.redirectError(ProcessBuilder.Redirect.to(log.toFile()));
		this.process = pb.start();
		// Off the render thread: renice is a process of its own, waited for up to 2 s.
		Thread lower = new Thread(() -> ProcessPriority.lower(process), "FPV recorder priority");
		lower.setDaemon(true);
		lower.start();
		this.stdin = new BufferedOutputStream(process.getOutputStream(), 1 << 20);
		start();
	}

	public static List<String> command(String ffmpeg, String args, int width, int height, int fps, PixelFormat input, Path file) {
		List<String> cmd = new ArrayList<>();
		cmd.add(ffmpeg);
		cmd.add("-hide_banner");
		cmd.add("-y");
		cmd.add("-f");
		cmd.add("rawvideo");
		cmd.add("-pix_fmt");
		cmd.add(input.ffmpegName);
		cmd.add("-video_size");
		cmd.add(width + "x" + height);
		cmd.add("-framerate");
		cmd.add(Integer.toString(fps));
		if (input == PixelFormat.NV12) cmd.addAll(NV12_COLOR);
		cmd.add("-i");
		cmd.add("-");
		// Before the user's options, so theirs win.
		if (input == PixelFormat.NV12) cmd.addAll(NV12_COLOR);
		cmd.addAll(splitArgs(args == null || args.isBlank() ? DEFAULT_ARGS : args));
		cmd.add(file.toAbsolutePath().toString());
		return cmd;
	}

	/** Splits a command line on whitespace, honoring "double" and 'single' quotes. */
	public static List<String> splitArgs(String s) {
		List<String> out = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		boolean inArg = false;
		char quote = 0;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (quote != 0) {
				if (c == quote) quote = 0;
				else cur.append(c);
			} else if (c == '"' || c == '\'') {
				quote = c;
				inArg = true;
			} else if (Character.isWhitespace(c)) {
				if (inArg) {
					out.add(cur.toString());
					cur.setLength(0);
					inArg = false;
				}
			} else {
				cur.append(c);
				inArg = true;
			}
		}
		if (inArg) out.add(cur.toString());
		return out;
	}

	@Override
	protected byte[] prepare(byte[] frame) {
		return frame;
	}

	@Override
	protected void write(byte[] frame, int slots) throws IOException {
		if (!process.isAlive()) {
			throw new IOException("ffmpeg exited with code " + process.exitValue());
		}
		for (int i = 0; i < slots; i++) {
			stdin.write(frame);
		}
	}

	@Override
	protected void release(byte[] frame) {
		recycle.accept(frame);
	}

	@Override
	protected void finish() throws IOException {
		try {
			stdin.close();
		} catch (IOException ignored) {
			// ffmpeg already gone; the exit code tells
		}
		try {
			if (!process.waitFor(finishTimeoutMs, TimeUnit.MILLISECONDS)) {
				throw new IOException("ffmpeg did not finish within " + finishTimeoutMs / 1000 + " s");
			}
			if (process.exitValue() != 0) {
				throw new IOException("ffmpeg exited with code " + process.exitValue());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while waiting for ffmpeg", e);
		}
	}
}
