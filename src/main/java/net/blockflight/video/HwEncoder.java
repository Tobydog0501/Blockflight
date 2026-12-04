package net.blockflight.video;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hardware H.264 encoders that ffmpeg can drive. They run on the graphics card's video engine, so recording costs
 * almost no CPU (libx264 keeps several cores busy at 1080p60). {@link FfmpegLocator} picks the first one whose test
 * encode works. Each one gets NV12 input (ffmpeg converts the RGBA), which they all accept.
 */
public enum HwEncoder {
	NVENC("NVENC", "h264_nvenc", "-c:v h264_nvenc -preset p5 -tune hq -rc vbr -cq 19 -b:v 0 -pix_fmt nv12"),
	AMF("AMF", "h264_amf", "-c:v h264_amf -quality quality -rc cqp -qp_i 18 -qp_p 20 -pix_fmt nv12"),
	QSV("QuickSync", "h264_qsv", "-c:v h264_qsv -preset medium -global_quality 20 -pix_fmt nv12"),
	VIDEOTOOLBOX("VideoToolbox", "h264_videotoolbox", "-c:v h264_videotoolbox -b:v 20M -pix_fmt nv12");

	private static final String CONTAINER_ARGS = " -movflags +faststart";

	public final String displayName;
	/** ffmpeg's name for the encoder, as listed by {@code ffmpeg -encoders}. */
	public final String codec;
	/** Output options for a recording (what {@link FfmpegEncoder#DEFAULT_ARGS} is for libx264). */
	public final String args;
	private final String codecArgs;

	HwEncoder(String displayName, String codec, String codecArgs) {
		this.displayName = displayName;
		this.codec = codec;
		this.codecArgs = codecArgs;
		this.args = codecArgs + CONTAINER_ARGS;
	}

	/** The encoders named in the output of {@code ffmpeg -encoders}, in order of preference. */
	public static List<HwEncoder> listed(String encodersOutput) {
		List<HwEncoder> out = new ArrayList<>();
		for (HwEncoder e : values()) {
			for (String line : encodersOutput.split("\\R")) {
				String[] cols = line.trim().split("\\s+");
				// " V....D h264_nvenc   NVIDIA NVENC H.264 encoder (codec h264)"
				if (cols.length >= 2 && cols[0].toUpperCase(Locale.ROOT).startsWith("V") && cols[1].equals(e.codec)) {
					out.add(e);
					break;
				}
			}
		}
		return out;
	}

	/** A short test encode with this encoder's settings; exits 0 only if the hardware is really there. */
	public List<String> testCommand(String ffmpeg) {
		List<String> cmd = new ArrayList<>(List.of(ffmpeg, "-hide_banner", "-nostdin", "-loglevel", "error",
			"-f", "lavfi", "-i", "color=c=black:s=256x256:r=30", "-frames:v", "3"));
		cmd.addAll(FfmpegEncoder.splitArgs(codecArgs));
		cmd.addAll(List.of("-f", "null", "-"));
		return cmd;
	}
}
