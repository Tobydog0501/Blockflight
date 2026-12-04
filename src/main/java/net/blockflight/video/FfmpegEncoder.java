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
 * Pipes raw RGBA frames into an ffmpeg process, which encodes them live (H.264 .mp4 by default; see
 * {@link HwEncoder} for the hardware encoders). ffmpeg runs at below-normal priority so it yields to the game.
 * If the game dies, ffmpeg sees the end of its input and still finishes the file.
 */
public final class FfmpegEncoder extends VideoEncoder<byte[]> {
	/** Software (libx264) output options, used when there is no working hardware encoder. */
	public static final String DEFAULT_ARGS = "-c:v libx264 -preset veryfast -crf 18 -pix_fmt yuv420p -movflags +faststart";

	private final Process process;
	private final OutputStream stdin;
	private final long finishTimeoutMs;

	public FfmpegEncoder(String ffmpeg, String args, int width, int height, int fps, Path file, Path log, long finishTimeoutMs,
		Consumer<byte[]> recycle) throws IOException {
		super(width, height, fps, file, recycle, 4, null);
		this.finishTimeoutMs = finishTimeoutMs;
		ProcessBuilder pb = new ProcessBuilder(command(ffmpeg, args, width, height, fps, file));
		pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
		pb.redirectError(ProcessBuilder.Redirect.to(log.toFile()));
		this.process = pb.start();
		ProcessPriority.lower(process);
		this.stdin = new BufferedOutputStream(process.getOutputStream(), 1 << 20);
		start();
	}

	public static List<String> command(String ffmpeg, String args, int width, int height, int fps, Path file) {
		List<String> cmd = new ArrayList<>();
		cmd.add(ffmpeg);
		cmd.add("-hide_banner");
		cmd.add("-y");
		cmd.add("-f");
		cmd.add("rawvideo");
		cmd.add("-pix_fmt");
		cmd.add("rgba");
		cmd.add("-video_size");
		cmd.add(width + "x" + height);
		cmd.add("-framerate");
		cmd.add(Integer.toString(fps));
		cmd.add("-i");
		cmd.add("-");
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
	protected byte[] prepare(byte[] rgba) {
		return rgba;
	}

	@Override
	protected void write(byte[] rgba, int slots) throws IOException {
		if (!process.isAlive()) {
			throw new IOException("ffmpeg exited with code " + process.exitValue());
		}
		for (int i = 0; i < slots; i++) {
			stdin.write(rgba);
		}
	}

	@Override
	protected void release(byte[] rgba) {
		recycle.accept(rgba);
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
