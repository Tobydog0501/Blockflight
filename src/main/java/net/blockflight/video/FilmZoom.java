package net.blockflight.video;

/**
 * The zoom of the line-of-sight video, like somebody on the ground filming the drone: the farther away it is, the more the camera zooms in, so that the drone
 * stays as big in the picture. When something hides it for a moment, the camera zooms out to find it again.
 */
public final class FilmZoom {
	/** How many drones wide the picture is. In a 1080p video, a drone is 48 pixels wide then. */
	public static final double WIDTHS = 40;
	/** The strongest zoom: the smallest vertical field of view (degrees), about 30x. A 5" stays as big up to 160 blocks away. */
	public static final double LEAST_FOV = 2.4;
	/** How long it takes to make up 63 % of a change (s). */
	static final double SECONDS = 0.5;
	/** The drone has to be hidden this long (s) before the camera zooms out, so that a tree in between doesn't make it pump. */
	static final double HIDDEN_SECONDS = 0.7;

	/** Half the height of the picture, one block in front of the camera. 0: before the first picture. */
	private double half;
	private double hiddenFor;

	/**
	 * Moves on to the next picture.
	 *
	 * @param usualFov the vertical field of view (degrees) without zoom
	 * @param aspect the picture's width / height
	 * @param distance from the camera to the drone (blocks)
	 * @param width how wide the drone is (blocks)
	 * @param hidden something is in between
	 * @param dt since the last picture (s)
	 * @return the vertical field of view (degrees), never more than the usual one
	 */
	public double next(double usualFov, double aspect, double distance, double width, boolean hidden, double dt) {
		hiddenFor = hidden ? hiddenFor + dt : 0;
		double most = Math.tan(Math.toRadians(usualFov) / 2);
		double least = Math.tan(Math.toRadians(LEAST_FOV) / 2);
		double wanted = hiddenFor > HIDDEN_SECONDS ? most : Math.max(least, Math.min(most, WIDTHS * width / 2 / aspect / Math.max(0.01, distance)));
		// (A recording doesn't start with a zoom-in.)
		half = half == 0 ? wanted : half * Math.pow(wanted / half, 1 - Math.exp(-dt / SECONDS));
		return fov(usualFov);
	}

	/** The vertical field of view (degrees) of the last picture, or the usual one if that's smaller or there hasn't been any. */
	public double fov(double usualFov) {
		return half == 0 ? usualFov : Math.min(usualFov, Math.toDegrees(2 * Math.atan(half)));
	}
}
