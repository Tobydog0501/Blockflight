package net.blockflight.physics;

/**
 * The Doppler effect, which makes a drone flying past sound the way it does: higher while it comes at you, lower once it
 * goes away. Minecraft's sounds don't have it, so the motor sound changes its pitch by this. One per sound.
 */
public final class Doppler {
	/** Metres (blocks) per second. */
	public static final double SPEED_OF_SOUND = 343;
	/** A bigger change of distance (blocks) in one tick isn't flying: a reset, or another camera view. */
	static final double MAX_STEP = 5;
	private static final double TICKS_PER_SECOND = 20;

	private double distance = Double.NaN;
	/** How fast it goes away (m/s, negative: comes closer), smoothed over a few ticks. */
	private double receding;

	/** Call every tick with the distance (blocks) from the listener. Returns what to multiply the pitch by. */
	public double tick(double distance) {
		double step = distance - this.distance;
		this.distance = distance;
		if (Math.abs(step) <= MAX_STEP) { // false the first time too (NaN)
			receding += (step * TICKS_PER_SECOND - receding) * 0.5;
		}
		return pitch(receding);
	}

	/** The pitch of something that moves away at this speed (m/s, negative: comes closer), 1 = as if it stood still. */
	public static double pitch(double recedingSpeed) {
		return SPEED_OF_SOUND / (SPEED_OF_SOUND + recedingSpeed);
	}
}
