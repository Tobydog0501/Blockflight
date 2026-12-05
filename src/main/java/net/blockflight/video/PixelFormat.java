package net.blockflight.video;

/** Layout of the raw frames a {@link VideoEncoder} is fed. Rows are always top-down, without padding. */
public enum PixelFormat {
	/** 4 bytes per pixel: R, G, B, A. */
	RGBA("rgba"),
	/**
	 * YUV 4:2:0, BT.709 limited range: a full-size Y plane, then one half-size plane of interleaved U/V pairs.
	 * 1.5 bytes per pixel, and what hardware H.264 encoders take directly. Width and height must be even.
	 */
	NV12("nv12");

	/** ffmpeg's name for it ({@code -pix_fmt}). */
	public final String ffmpegName;

	PixelFormat(String ffmpegName) {
		this.ffmpegName = ffmpegName;
	}

	public int frameBytes(int width, int height) {
		return switch (this) {
			case RGBA -> width * height * 4;
			case NV12 -> width * height + width * (height / 2);
		};
	}
}
