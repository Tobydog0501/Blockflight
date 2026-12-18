package net.blockflight.payload;

/**
 * An armour-piercing (shaped charge) warhead's jet: it goes through {@link #depth} blocks' worth of material. Each
 * block it pierces uses up {@link #cost 1 + blast resistance / 6} of that (2 for stone, about 1 for dirt or glass), and
 * anything as tough as obsidian ({@link #STOP_RESISTANCE}) stops it.
 */
public final class ApJet {
	public static final double STOP_RESISTANCE = 600;
	/** The deepest a jet goes, so huge creative warheads stay sane (blocks of cost 1). */
	public static final double MAX_DEPTH = 48;
	/** How far (blocks) the jet still hurts behind the last block it pierced. */
	public static final double REACH_PAST_EXIT = 4;
	/** How close (blocks) to the jet's line something must be to be hit. */
	public static final double HIT_RADIUS = 0.6;

	private double left;

	public ApJet(double power) {
		left = depth(power);
	}

	/** Penetration for a blast power: 2 + 0.75 per power point (2 + 1.5 per TNT), at most {@link #MAX_DEPTH}. */
	public static double depth(double power) {
		return Math.min(MAX_DEPTH, 2 + 0.75 * Math.max(0, power));
	}

	/** How much depth a block of this blast resistance uses up. */
	public static double cost(double resistance) {
		return 1 + Math.max(0, resistance) / 6;
	}

	public static boolean stops(double resistance) {
		return resistance >= STOP_RESISTANCE;
	}

	/** Tries to go through a block: true (and the depth is used up) if it does; false stops the jet for good. */
	public boolean pierce(double resistance) {
		if (left <= 0 || stops(resistance)) {
			left = 0;
			return false;
		}
		double c = cost(resistance);
		if (c > left + 1e-9) {
			left = 0;
			return false;
		}
		left -= c;
		return true;
	}

	/** Depth left. */
	public double left() {
		return left;
	}

	/** Damage to everything on the jet's line, cover or not: 5 × power. */
	public static double damage(double power) {
		return 5 * power;
	}
}
