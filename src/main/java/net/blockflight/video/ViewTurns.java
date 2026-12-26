package net.blockflight.video;

import java.util.Arrays;

/**
 * Whose turn it is to be filmed. A recording can film several views at once, and each one the screen doesn't show has to be drawn for it, which
 * costs about as much as the screen's own picture. Before every screen frame, this says which of them get a picture now.
 *
 * <p>Normally each view gets one for every frame of its video. If that makes the screen too slow to fly with, the videos give way: from then on
 * each view gets at most {@link #LESS_FPS} pictures a second, evenly spaced, and there's never more than one to draw per screen frame.
 *
 * <p>Times are in seconds since the recording started.
 */
public final class ViewTurns {
	/** The pictures a second that each view still gets once the screen was too slow. */
	public static final int LESS_FPS = 30;
	/** More frames a second than this aren't needed on the screen to fly well. */
	private static final double ENOUGH_FPS = 60;
	/** The screen is too slow below this part of what it could have (50 of 60)... */
	private static final double SLOW = 5 / 6.0;
	/** ...on average over this long (s). */
	static final double SLOW_SECONDS = 2;
	/** How long the start of a recording doesn't count (s): getting the encoders going makes the game stumble. */
	static final double SETTLE_SECONDS = 1;
	/** A frame that took longer than this (s) is a hitch, like a world loading or a window being dragged, and says nothing about the frame rate. */
	static final double HITCH_SECONDS = 0.5;
	/** How much a new frame's time counts in the average. */
	private static final double AVERAGE_RATIO = 0.1;

	private final int fps;
	private final double screenFps;
	/** The video frame that each view last got a picture for, or -1. */
	private final long[] lastSlot;
	private boolean less;
	private double lastFrame = Double.NaN;
	/** How long a screen frame takes, on average (s). */
	private double frameTime = 1 / 60.0;
	/** The stretch of time that's being judged: since when, and how many frames the screen has had in it. */
	private double judgedSince;
	private int judgedFrames;

	/**
	 * @param views how many views are filmed
	 * @param fps the frame rate of their videos
	 * @param screenFps the most frames a second that the screen can have: the player may have limited them. That isn't slow.
	 */
	public ViewTurns(int views, int fps, double screenFps) {
		this.fps = fps;
		this.screenFps = screenFps;
		lastSlot = new long[views];
		Arrays.fill(lastSlot, -1);
	}

	/** Goes on with some of the views only, because the others can't be filmed any more. What gave way stays that way. */
	public ViewTurns keep(boolean[] views) {
		int n = 0;
		long[] slots = new long[views.length];
		for (int i = 0; i < views.length; i++) {
			if (views[i]) slots[n++] = lastSlot[i];
		}
		ViewTurns rest = new ViewTurns(n, fps, screenFps);
		System.arraycopy(slots, 0, rest.lastSlot, 0, n);
		rest.less = less;
		rest.lastFrame = lastFrame;
		rest.frameTime = frameTime;
		rest.judgedSince = judgedSince;
		rest.judgedFrames = judgedFrames;
		return rest;
	}

	/** The videos have given way: the views get fewer pictures than their video has frames. */
	public boolean reduced() {
		return less && fps > LESS_FPS;
	}

	/**
	 * The views that get a picture now, the one that has waited longest first. Call it once before every screen frame, and {@link #drew} for each
	 * of them that was drawn.
	 *
	 * @param now seconds since the recording started
	 * @param needed for each view, whether it has to be drawn for the video (false: the screen shows it anyway)
	 */
	public int[] next(double now, boolean[] needed) {
		int drawn = 0;
		for (boolean b : needed) {
			if (b) drawn++;
		}
		judge(now, drawn > 0);

		long slot = (long) Math.floor(now * fps);
		int step = less ? Math.max(1, fps / LESS_FPS) : 1;
		int[] due = new int[drawn];
		int n = 0;
		for (int i = 0; i < needed.length; i++) {
			// With a step of 2, one view has its turn on even frames and the next one on odd ones.
			if (!needed[i] || Math.floorDiv(slot + i, step) <= Math.floorDiv(lastSlot[i] + i, step)) continue;
			int at = n++;
			for (; at > 0 && lastSlot[due[at - 1]] > lastSlot[i]; at--) due[at] = due[at - 1];
			due[at] = i;
		}
		// All of them have to be done before the next video frame is due. If the screen has several frames until then, they share the work.
		int framesPerSlot = Math.max(1, (int) (1 / (fps * frameTime) + 0.05));
		int most = less ? 1 : (drawn + framesPerSlot - 1) / framesPerSlot;
		return Arrays.copyOf(due, Math.min(n, most));
	}

	/** A view got its picture. {@code now}: when it was taken, which is a little later for every further one of a screen frame. */
	public void drew(int view, double now) {
		lastSlot[view] = (long) Math.floor(now * fps);
	}

	/** Looks at how fast the screen is. Only frames with something extra to draw count: otherwise the videos aren't what slows it down. */
	private void judge(double now, boolean drawing) {
		double dt = now - lastFrame;
		lastFrame = now;
		boolean usual = dt > 0 && dt <= HITCH_SECONDS; // (false for the first frame)
		if (usual) frameTime += (dt - frameTime) * AVERAGE_RATIO;
		if (less || !usual || !drawing || now < SETTLE_SECONDS) {
			judgedSince = now;
			judgedFrames = 0;
			return;
		}
		judgedFrames++;
		double judged = now - judgedSince;
		if (judged >= SLOW_SECONDS) {
			less = judgedFrames / judged < SLOW * Math.min(ENOUGH_FPS, screenFps);
			judgedSince = now;
			judgedFrames = 0;
		}
	}
}
