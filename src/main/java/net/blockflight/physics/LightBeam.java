package net.blockflight.physics;

import org.jspecify.annotations.Nullable;

/**
 * The drone's flashlight as Minecraft can show it. Its light has no direction, so a beam is made of up to
 * {@link #LIGHTS} light sources along the way the camera looks: the <b>spot</b> (number 0) right in front of the first
 * surface the beam meets, and a dim <b>trail</b> up to it that grows brighter, and so wider, with the distance. That
 * lights what's ahead (also the ground a level beam only skims over) and hardly anything behind the drone.
 */
public final class LightBeam {
	/** How far (blocks) the beam reaches. */
	public static final double RANGE = 24;
	/** Lights in a beam, at most. */
	public static final int LIGHTS = 3;
	/** The brightest a light source gets. */
	static final int MAX_LEVEL = 15;
	/** The spot is this far (blocks) in front of the surface: in the free block touching it. */
	static final double OFF_SURFACE = 0.5;
	/** The spot's level right at a surface; one more for every two blocks further, so up close it stays smaller. */
	static final int NEAR_LEVEL = 13;
	/** Where the spot goes when the beam meets nothing, and its level there. */
	static final double OPEN_DISTANCE = 20;
	static final int OPEN_LEVEL = 15;
	private static final double[] TRAIL_DISTANCE = {5, 12};
	private static final int[] TRAIL_LEVEL = {7, 12};
	/** A trail light closer than this (blocks) to the surface is left out: the spot lights that already. */
	static final double TRAIL_GAP = 5;

	private LightBeam() {
	}

	/** One light source: how far along the beam, and its light level (1..15). */
	public record Light(double distance, int level) {
	}

	/**
	 * Light number {@code index} of a beam that meets its first surface after {@code hit} blocks (infinity: none within
	 * {@link #RANGE}), or null if the beam doesn't have it. {@code brightness} (0..15) is the server's rule: 15 = full,
	 * 0 = no lights.
	 */
	public static @Nullable Light light(int index, double hit, int brightness) {
		if (brightness <= 0 || index < 0 || index >= LIGHTS) {
			return null;
		}
		if (index == 0) {
			return hit > RANGE ? of(OPEN_DISTANCE, OPEN_LEVEL, brightness)
				: of(Math.max(0, hit - OFF_SURFACE), Math.min(MAX_LEVEL, NEAR_LEVEL + (int) (Math.max(0, hit) / 2)), brightness);
		}
		double distance = TRAIL_DISTANCE[index - 1];
		return distance > hit - TRAIL_GAP ? null : of(distance, TRAIL_LEVEL[index - 1], brightness);
	}

	private static Light of(double distance, int level, int brightness) {
		return new Light(distance, Math.max(1, Math.round(level * Math.min(MAX_LEVEL, brightness) / (float) MAX_LEVEL)));
	}
}
