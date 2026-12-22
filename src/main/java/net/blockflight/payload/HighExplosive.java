package net.blockflight.payload;

import java.util.SplittableRandom;
import net.blockflight.physics.VoxelWalk;

/**
 * What an HE warhead does to blocks: a small crater, and fragments that shatter glass.
 *
 * <p><b>Crater.</b> Rays go out from the blast point evenly in every direction. Close in, a blast's pressure falls with
 * the cube of the distance, so the pressure at a block is power × T / d³, d being the distance to the block's centre and
 * T what's left of the ray after the blocks it already broke ({@link #ABSORB} each). The block breaks if that's at least
 * {@link #K} × (blast resistance + {@link #R0})<sup>{@link #TOUGHNESS 1.3}</sup>; a block that holds stops the ray, and
 * so does a liquid (like TNT, an HE charge under water leaves the blocks alone). Plants, torches and the like break if the pressure is enough but never
 * stop a ray. So the crater grows with the cube root of the charge (8 TNT digs about twice as wide as 1 TNT), and
 * stone only cracks where the warhead touches it.
 *
 * <p><b>Fragments.</b> {@link #fragments The casing's fragments} fly out in every direction and stop at the first solid
 * block. Blocks as weak as glass ({@link #FRAGILE}: glass, panes, leaves) don't stop them: they shatter and the fragment
 * flies on, through up to {@link #MAX_PANES}. There are only so many of them, so windows close by go and further away
 * only a few panes.
 *
 * <p><b>People.</b> Like every explosive, the reach grows with the cube root of the charge, not the charge itself:
 * {@link #lethalRadius} is how far an unarmoured player in the open dies (4.5 blocks at 3 TNT, 6.2 at 8). The blast
 * falls with the cube of the distance and is cut by cover ({@link #blastDamage}, scaled by how much of the victim the
 * blast point sees); the fragments, with the square, but only reach those in plain sight ({@link #fragmentDamage}).
 * Glass is hardly any cover from either ({@link #pastPanes}).
 */
public final class HighExplosive {
	/** The pressure (power / d³) it takes to break a block: K × (blast resistance + R0)^TOUGHNESS. */
	static final double K = 0.45;
	/** Added to every block's blast resistance: even a flower needs some pressure. */
	static final double R0 = 0.1;
	/** Tougher blocks need more than their share, so stone holds while dirt goes. */
	static final double TOUGHNESS = 1.3;
	/** How much of a ray's pressure goes on past a block it broke. */
	static final double ABSORB = 0.8;
	/** Distances closer than this count as this (the charge isn't a point). */
	static final double MIN_DISTANCE = 0.5;
	/** The crater's rays are at most this far apart where they end. */
	static final double RAY_SPACING = 0.5;
	static final int MIN_RAYS = 256;
	static final int MAX_RAYS = 8000;
	/** Fragments break blocks at most this blast-resistant (glass and panes are 0.3, leaves 0.2). */
	public static final float FRAGILE = 0.3F;
	/** Fragments (and the blast) get through this many glass-weak blocks in a row, not more. */
	public static final int MAX_PANES = 4;
	/** What's left of a fragment's punch after each of them. */
	static final double PANE_KEEP = 0.85;
	/** How far fragments fly at most, whatever the power. */
	public static final double MAX_FRAGMENT_RADIUS = 64;

	/** Lethal radius (unarmoured, in the open) of a 3 TNT (power 6) charge, blocks. */
	public static final double LETHAL_RADIUS_AT_6 = 4.5;
	/** At the lethal radius in the open, the blast does this much and the fragments the rest of 20 (a player's health). */
	static final double BLAST_AT_LETHAL = 14;
	static final double FRAGMENTS_AT_LETHAL = 6;
	/** The strongest push (blocks per tick). */
	public static final double MAX_KNOCKBACK = 1.5;
	/** The push at the lethal radius in the open (blocks per tick). */
	static final double KNOCKBACK_AT_LETHAL = 0.6;

	private HighExplosive() {
	}

	/** How far an unarmoured player in the open dies (blast plus fragments): grows with the cube root of the charge. */
	public static double lethalRadius(double power) {
		return LETHAL_RADIUS_AT_6 * Math.cbrt(Math.max(0, power) / 6);
	}

	/** How far the blast and fragments hurt anyone at all (about 1 point at the edge). */
	public static double hurtRadius(double power) {
		return Math.min(MAX_FRAGMENT_RADIUS, 2.5 * lethalRadius(power));
	}

	/** The blast's damage at {@code distance}, for a victim the blast point sees {@code exposure} (0..1) of. */
	public static double blastDamage(double power, double distance, double exposure) {
		if (power <= 0 || distance >= hurtRadius(power)) return 0;
		double r = lethalRadius(power) / Math.max(MIN_DISTANCE, distance);
		return BLAST_AT_LETHAL * r * r * r * Math.max(0, Math.min(1, exposure));
	}

	/** The fragments' damage at {@code distance}, for a victim in plain sight of the blast point. */
	public static double fragmentDamage(double power, double distance) {
		if (power <= 0 || distance >= hurtRadius(power)) return 0;
		double r = lethalRadius(power) / Math.max(MIN_DISTANCE, distance);
		return FRAGMENTS_AT_LETHAL * r * r;
	}

	/** The share (0..1) of the fragments' or the blast's punch left behind this many glass-weak blocks. */
	public static double pastPanes(int panes) {
		return panes > MAX_PANES ? 0 : Math.pow(PANE_KEEP, panes);
	}

	/** How hard the blast throws a victim at {@code distance} (blocks per tick, away from the blast point). */
	public static double knockback(double power, double distance, double exposure) {
		if (power <= 0 || distance >= hurtRadius(power)) return 0;
		double r = lethalRadius(power) / Math.max(MIN_DISTANCE, distance);
		return Math.min(MAX_KNOCKBACK, KNOCKBACK_AT_LETHAL * r * r) * Math.max(0, Math.min(1, exposure));
	}

	/** How far fragments fly (and hurt): 2.5 × power, at most {@link #MAX_FRAGMENT_RADIUS}. */
	public static double fragmentRadius(double power) {
		return Math.min(MAX_FRAGMENT_RADIUS, 2.5 * Math.max(0, power));
	}

	/** How many fragments the casing makes: 50 per power point, 100 to 1500. */
	public static int fragments(double power) {
		return (int) Math.max(100, Math.min(1500, 50 * Math.max(0, power)));
	}

	/** The pressure it takes to break a block of this blast resistance. */
	static double strength(double resistance) {
		return K * Math.pow(Math.max(0, resistance) + R0, TOUGHNESS);
	}

	/** How far from the blast point any block can break (one with no blast resistance, in the open). */
	public static double reach(double power) {
		return Math.cbrt(Math.max(0, power) / strength(0));
	}

	/**
	 * Roughly how far (blocks) the crater reaches into ground of this blast resistance: the radius at which the blast,
	 * less what the blocks before soak up, no longer breaks it.
	 */
	public static double craterRadius(double power, double resistance) {
		double need = strength(resistance);
		double best = 0;
		for (double d = MIN_DISTANCE; d <= reach(power) + 1; d += 0.01) {
			// The ray has gone through about d - 0.5 blocks of ground before it gets to this block's centre.
			double before = Math.pow(ABSORB, Math.max(0, Math.round(d - MIN_DISTANCE)));
			if (power * before / (d * d * d) >= need) best = d;
		}
		return best;
	}

	/** The blocks an HE blast of {@code power} at (x, y, z) breaks. {@code seed} spreads the fragments. */
	public static Result blast(BlastSpace space, double x, double y, double z, double power, long seed) {
		BlockSet crater = new BlockSet();
		BlockSet shattered = new BlockSet();
		if (power <= 0) return new Result(crater, shattered);
		double reach = reach(power);
		int n = (int) Math.max(MIN_RAYS, Math.min(MAX_RAYS, Math.ceil(4 * Math.PI * reach * reach / (RAY_SPACING * RAY_SPACING))));
		double[] dirs = VoxelWalk.sphere(n);
		for (int i = 0; i < n; i++) {
			craterRay(space, x, y, z, dirs[3 * i], dirs[3 * i + 1], dirs[3 * i + 2], power, reach, crater);
		}

		int f = fragments(power);
		double range = fragmentRadius(power);
		double[] frags = VoxelWalk.sphere(f);
		double[] m = randomRotation(new SplittableRandom(seed));
		for (int i = 0; i < f; i++) {
			double ax = frags[3 * i];
			double ay = frags[3 * i + 1];
			double az = frags[3 * i + 2];
			fragment(space, x, y, z, m[0] * ax + m[1] * ay + m[2] * az, m[3] * ax + m[4] * ay + m[5] * az,
				m[6] * ax + m[7] * ay + m[8] * az, range, crater, shattered);
		}
		return new Result(crater, shattered);
	}

	private static void craterRay(BlastSpace space, double x, double y, double z, double dx, double dy, double dz, double power, double reach,
		BlockSet crater) {
		VoxelWalk w = new VoxelWalk(x, y, z, dx, dy, dz);
		double left = 1;
		while (w.enter < reach) {
			double enter = Math.max(MIN_DISTANCE, w.enter);
			// Past this, not even a flower would break.
			if (power * left / (enter * enter * enter) < strength(0)) return;
			float r = space.resistance(w.x, w.y, w.z);
			if (!Float.isNaN(r)) {
				boolean open = space.open(w.x, w.y, w.z);
				double cx = w.x + 0.5 - x;
				double cy = w.y + 0.5 - y;
				double cz = w.z + 0.5 - z;
				double d = Math.max(MIN_DISTANCE, Math.sqrt(cx * cx + cy * cy + cz * cz));
				if (r < Float.POSITIVE_INFINITY && power * left / (d * d * d) >= strength(r)) {
					crater.add(w.x, w.y, w.z);
					if (!open) left *= ABSORB;
				} else if (!open) {
					return;
				}
			}
			w.next();
		}
	}

	private static void fragment(BlastSpace space, double x, double y, double z, double dx, double dy, double dz, double range,
		BlockSet crater, BlockSet shattered) {
		VoxelWalk w = new VoxelWalk(x, y, z, dx, dy, dz);
		int panes = 0;
		while (w.enter < range) {
			// Blocks the blast just took away don't stop them.
			if (!space.open(w.x, w.y, w.z) && !crater.contains(w.x, w.y, w.z)) {
				if (!(space.resistance(w.x, w.y, w.z) <= FRAGILE)) return;
				shattered.add(w.x, w.y, w.z);
				if (++panes > MAX_PANES) return;
			}
			w.next();
		}
	}

	/** A uniformly random rotation matrix (row-major), from a random unit quaternion (Shoemake). */
	private static double[] randomRotation(SplittableRandom random) {
		double u1 = random.nextDouble();
		double u2 = random.nextDouble() * 2 * Math.PI;
		double u3 = random.nextDouble() * 2 * Math.PI;
		double a = Math.sqrt(1 - u1);
		double b = Math.sqrt(u1);
		double qx = a * Math.sin(u2);
		double qy = a * Math.cos(u2);
		double qz = b * Math.sin(u3);
		double qw = b * Math.cos(u3);
		return new double[] {
			1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy - qz * qw), 2 * (qx * qz + qy * qw),
			2 * (qx * qy + qz * qw), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz - qx * qw),
			2 * (qx * qz - qy * qw), 2 * (qy * qz + qx * qw), 1 - 2 * (qx * qx + qy * qy),
		};
	}

	/** What an HE blast breaks: the crater, and the glass its fragments shattered (outside the crater). */
	public record Result(BlockSet crater, BlockSet shattered) {
		/** Everything it breaks. */
		public BlockSet all() {
			BlockSet all = new BlockSet();
			all.addAll(crater);
			all.addAll(shattered);
			return all;
		}
	}
}
