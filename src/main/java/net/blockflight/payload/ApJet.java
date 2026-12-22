package net.blockflight.payload;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.blockflight.physics.VoxelWalk;

/**
 * An armour-piercing (shaped charge) warhead, the way a real one works:
 * <ol>
 * <li>The charge's blast digs a shallow <b>bowl crater</b> where it hits ({@link #craterRadius}).</li>
 * <li>Its metal <b>jet</b> drills a narrow hole straight on along the axis: {@link #depth} blocks' worth of material,
 * each block using up {@link #cost 1 + toughness / 6} (4.3 for iron, 2 for stone, about 1 for dirt or glass); anything as
 * tough as obsidian ({@link #STOP_RESISTANCE}) stops it.</li>
 * <li>Where the jet comes out of a wall it knocks a <b>scab</b> out of the back face.</li>
 * <li>Behind the wall a <b>cone of spall</b> ({@link #SPALL_HALF_ANGLE} either side of the axis) sprays on: it breaks
 * weaker blocks it hits (weaker ones further out) and hurts whatever is in it, most on the axis. Glass doesn't stop
 * it.</li>
 * </ol>
 * Tougher blocks shrink the craters and the hole ({@link #craterRadius} / √cost), and obsidian shields what's behind it.
 *
 * <p>How tough a block is comes from its blast resistance and its hardness ({@link #toughness}): by blast resistance
 * alone, vanilla's iron blocks are no better than stone. The {@link BlastSpace} given to {@link #fire} answers with that.
 */
public final class ApJet {
	public static final double STOP_RESISTANCE = 600;
	/** Up to this depth (blocks of cost 1) every power point adds the same; past it depth grows with the cube root. */
	static final double LINEAR_DEPTH = 48;
	/** Stone's hardness: harder blocks are tougher than their blast resistance says. */
	static final double STONE_HARDNESS = 1.5;
	/** How far (blocks) the jet still hurts behind the last block it pierced. */
	public static final double REACH_PAST_EXIT = 4;
	/** How close (blocks) to the jet's line something must be to be hit. */
	public static final double HIT_RADIUS = 0.6;
	/** The spall cone's half-angle. */
	public static final double SPALL_HALF_ANGLE = Math.toRadians(30);
	/** How close (blocks) to a spall ray something must be to be hit. */
	public static final double SPALL_HIT_RADIUS = 0.3;
	/** Damage from spall, × power × strength (1 on the axis at the wall, see {@link Spall#strengthAt}). */
	public static final double SPALL_DAMAGE = 5;
	/** Spall breaks blocks weaker than this (stone and tougher hold). */
	public static final float SPALL_MAX_RESISTANCE = 6;
	/** What spall can break, × the cube root of the power × strength. */
	static final double SPALL_BREAK = 1.5;
	/** The back-face scab, as a share of the entry crater. */
	static final double SCAB = 1.0;
	/** The jet's hole: this × cbrt(power) / √cost wide (radius) where it goes in, narrowing as the jet is used up. */
	static final double CHANNEL = 0.95;
	/** The hole is widened this far (blocks) along the axis either side of each block the jet went through. */
	static final double CHANNEL_SLICE = 1;
	/** How narrow the hole gets (share of its width) where the jet is spent. */
	static final double CHANNEL_END = 0.7;
	/** The widest the hole gets (radius, in material of cost 1), however big the charge. */
	static final double MAX_CHANNEL = 6;
	/** Each wall after the first gets this much of the spall the one before did. */
	static final double SPALL_PER_WALL = 0.6;
	/** The strongest crafted warhead (8 TNT). Bigger, creative charges dig craters that grow faster. */
	static final double CRAFTED_POWER = 16;
	static final double BIG_CRATER = 0.7;
	static final double MAX_SPALL_LENGTH = 12;
	/** Spall rays are at most this far apart at the end of the cone. */
	static final double SPALL_SPACING = 0.4;
	private static final double[] NO_PANES = {};
	static final int MIN_SPALL_RAYS = 64;
	static final int MAX_SPALL_RAYS = 800;

	private double left;

	public ApJet(double power) {
		left = depth(power);
	}

	/**
	 * Penetration for a blast power: 2 + 0.75 per power point (2 + 1.5 per TNT). Past {@link #LINEAR_DEPTH} (power 61) it
	 * grows with the cube root of the charge, like a real one's: 97 at power 500.
	 */
	public static double depth(double power) {
		double linear = 2 + 0.75 * Math.max(0, power);
		if (linear <= LINEAR_DEPTH) return linear;
		return LINEAR_DEPTH * Math.cbrt(power / ((LINEAR_DEPTH - 2) / 0.75));
	}

	/**
	 * How tough a block is against a jet: its blast resistance, times how much harder it is than stone (never less than
	 * once). Stone 6, cobblestone 8, deepslate 12, iron and diamond blocks 20; dirt and glass as their blast resistance.
	 */
	public static float toughness(float resistance, float hardness) {
		return resistance * (float) Math.max(1, hardness / STONE_HARDNESS);
	}

	/** How much depth a block of this {@link #toughness} uses up. */
	public static double cost(double toughness) {
		return 1 + (toughness > 0 ? toughness : 0) / 6;
	}

	public static boolean stops(double toughness) {
		return toughness >= STOP_RESISTANCE;
	}

	/** Tries to go through a block: true (and the depth is used up) if it does; false stops the jet for good. */
	public boolean pierce(double toughness) {
		if (left <= 0 || stops(toughness)) {
			left = 0;
			return false;
		}
		double c = cost(toughness);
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

	/**
	 * The entry crater's radius (blocks) in material of cost 1: 1.2 + cbrt(power) / 2, and for charges bigger than any
	 * crafted one more on top (9 at power 500).
	 */
	public static double craterRadius(double power) {
		double c = Math.cbrt(Math.max(0, power));
		return 1.2 + 0.5 * c + BIG_CRATER * Math.max(0, c - Math.cbrt(CRAFTED_POWER));
	}

	/** The hole's radius (blocks) where the jet goes in, in material of cost 1. */
	public static double channelRadius(double power) {
		return Math.min(MAX_CHANNEL, CHANNEL * Math.cbrt(Math.max(0, power)));
	}

	/** How far (blocks) the spall flies behind a wall: 3 + 1.5 × cbrt(power), at most {@link #MAX_SPALL_LENGTH}. */
	public static double spallLength(double power) {
		return Math.min(MAX_SPALL_LENGTH, 3 + 1.5 * Math.cbrt(Math.max(0, power)));
	}

	/**
	 * Fires a charge of {@code power} from (cx, cy, cz) along the unit axis (ax, ay, az). Works out what it breaks and
	 * where its jet and spall go; changes nothing.
	 */
	public static Shot fire(BlastSpace space, double cx, double cy, double cz, double ax, double ay, double az, double power) {
		Shot shot = new Shot(power);
		ApJet jet = new ApJet(power);
		double start = jet.left;
		List<double[]> exits = new ArrayList<>();
		List<double[]> along = new ArrayList<>();
		double entry = -1;
		double lastExit = 0;
		double end = -1;
		boolean inside = false;
		double maxTravel = start + 2 * REACH_PAST_EXIT + 8;
		VoxelWalk w = new VoxelWalk(cx, cy, cz, ax, ay, az);
		while (w.enter < maxTravel) {
			// Done once it's this far past the last block (or never met one).
			if (w.enter > lastExit + REACH_PAST_EXIT && (entry >= 0 || w.enter > REACH_PAST_EXIT * 2)) {
				end = lastExit + REACH_PAST_EXIT;
				break;
			}
			if (!space.open(w.x, w.y, w.z)) {
				float r = space.resistance(w.x, w.y, w.z);
				if (entry < 0) entry = w.enter;
				if (!jet.pierce(Float.isNaN(r) ? 0 : r)) {
					end = w.enter;
					break;
				}
				shot.jet.add(w.x, w.y, w.z);
				// How much jet was left going into this block.
				along.add(new double[] {w.x, w.y, w.z, (jet.left + cost(Float.isNaN(r) ? 0 : r)) / start});
				lastExit = w.exit;
				inside = true;
			} else if (inside) {
				// Out of a wall, and on.
				exits.add(new double[] {lastExit, jet.left / start});
				inside = false;
			}
			w.next();
		}
		if (end < 0) end = Math.min(w.enter, maxTravel);
		shot.entry = entry;
		shot.end = end;
		shot.lastExit = shot.jet.isEmpty() ? -1 : lastExit;
		if (entry < 0) return shot;

		double crater = craterRadius(power);
		// Not past where the jet got to: a crater on obsidian doesn't eat what's behind it.
		bowl(space, cx + ax * entry, cy + ay * entry, cz + az * entry, ax, ay, az, crater, end - entry + 0.5, shot.crater);
		channel(space, shot, along, cx, cy, cz, ax, ay, az);
		Basis basis = new Basis(ax, ay, az);
		double share = 1;
		for (double[] exit : exits) {
			double t = exit[0];
			double ox = cx + ax * t;
			double oy = cy + ay * t;
			double oz = cz + az * t;
			bowl(space, ox, oy, oz, ax, ay, az, crater * SCAB, 0, shot.scab);
			spall(space, shot, basis, ox + ax * 1e-4, oy + ay * 1e-4, oz + az * 1e-4, share);
			share *= SPALL_PER_WALL;
		}
		return shot;
	}

	/**
	 * Adds the solid, breakable blocks whose centres are within {@code radius / √cost} of (x, y, z) and less than
	 * {@code before} blocks on from it along the axis, except those behind obsidian or the like.
	 */
	private static void bowl(BlastSpace space, double x, double y, double z, double ax, double ay, double az, double radius, double before,
		BlockSet out) {
		int reach = (int) Math.ceil(radius) + 1;
		int bx = (int) Math.floor(x);
		int by = (int) Math.floor(y);
		int bz = (int) Math.floor(z);
		for (int i = bx - reach; i <= bx + reach; i++) {
			for (int j = by - reach; j <= by + reach; j++) {
				for (int k = bz - reach; k <= bz + reach; k++) {
					double dx = i + 0.5 - x;
					double dy = j + 0.5 - y;
					double dz = k + 0.5 - z;
					if (dx * ax + dy * ay + dz * az >= before) continue;
					double d2 = dx * dx + dy * dy + dz * dz;
					if (d2 > radius * radius || space.open(i, j, k)) continue;
					float r = space.resistance(i, j, k);
					if (Float.isNaN(r) || stops(r)) continue;
					if (d2 * cost(r) <= radius * radius && !shielded(space, x, y, z, i, j, k)) out.add(i, j, k);
				}
			}
		}
	}

	/** Whether a block that stops jets lies between (x, y, z) and the middle of block (i, j, k). */
	private static boolean shielded(BlastSpace space, double x, double y, double z, int i, int j, int k) {
		double dx = i + 0.5 - x;
		double dy = j + 0.5 - y;
		double dz = k + 0.5 - z;
		double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (d < 1e-6) return false;
		VoxelWalk w = new VoxelWalk(x, y, z, dx / d, dy / d, dz / d);
		while (w.enter < d && !(w.x == i && w.y == j && w.z == k)) {
			float r = space.resistance(w.x, w.y, w.z);
			if (!Float.isNaN(r) && stops(r) && !space.open(w.x, w.y, w.z)) return true;
			w.next();
		}
		return false;
	}

	/**
	 * Widens the jet's hole around each block it went through: blocks beside it (within {@link #CHANNEL_SLICE} along the
	 * axis, so the floor in front of a wall stays) whose centres are within the hole's radius of the axis, and no further
	 * along it than the jet got. Softer blocks give a wider hole; it narrows as the jet is used up.
	 */
	private static void channel(BlastSpace space, Shot shot, List<double[]> along, double cx, double cy, double cz, double ax, double ay,
		double az) {
		if (along.isEmpty()) return;
		double width = channelRadius(shot.power);
		double last = shot.lastExit;
		for (double[] b : along) {
			double radius = width * (CHANNEL_END + (1 - CHANNEL_END) * b[3]);
			int reach = (int) Math.ceil(radius);
			double at = (b[0] + 0.5 - cx) * ax + (b[1] + 0.5 - cy) * ay + (b[2] + 0.5 - cz) * az;
			for (int i = (int) b[0] - reach; i <= (int) b[0] + reach; i++) {
				for (int j = (int) b[1] - reach; j <= (int) b[1] + reach; j++) {
					for (int k = (int) b[2] - reach; k <= (int) b[2] + reach; k++) {
						double dx = i + 0.5 - cx;
						double dy = j + 0.5 - cy;
						double dz = k + 0.5 - cz;
						double t = dx * ax + dy * ay + dz * az;
						if (t > last || Math.abs(t - at) > CHANNEL_SLICE) continue;
						double ox = dx - ax * t;
						double oy = dy - ay * t;
						double oz = dz - az * t;
						double off2 = ox * ox + oy * oy + oz * oz;
						if (off2 > radius * radius || shot.jet.contains(i, j, k) || shot.channel.contains(i, j, k)) continue;
						if (space.open(i, j, k)) continue;
						float r = space.resistance(i, j, k);
						if (Float.isNaN(r) || stops(r) || off2 * cost(r) > radius * radius) continue;
						if (!shielded(space, cx + ax * t, cy + ay * t, cz + az * t, i, j, k)) shot.channel.add(i, j, k);
					}
				}
			}
		}
	}

	/**
	 * The spall cone from an exit: rays spread evenly over the cone, each stopping at the first block it meets, except
	 * glass and the like, which it breaks and flies on through ({@link HighExplosive#MAX_PANES}).
	 */
	private static void spall(BlastSpace space, Shot shot, Basis basis, double ox, double oy, double oz, double share) {
		double length = shot.spallLength;
		double cosMax = Math.cos(SPALL_HALF_ANGLE);
		double base = length * Math.tan(SPALL_HALF_ANGLE);
		int n = (int) Math.max(MIN_SPALL_RAYS, Math.min(MAX_SPALL_RAYS, Math.ceil(Math.PI * base * base / (SPALL_SPACING * SPALL_SPACING))));
		double golden = Math.PI * (3 - Math.sqrt(5));
		double breaks = SPALL_BREAK * Math.cbrt(shot.power);
		for (int i = 0; i < n; i++) {
			// Even over the spherical cap (Vogel spiral).
			double cos = 1 - (1 - cosMax) * (i + 0.5) / n;
			double sin = Math.sqrt(Math.max(0, 1 - cos * cos));
			double phi = golden * i;
			double u = sin * Math.cos(phi);
			double v = sin * Math.sin(phi);
			double dx = basis.ax * cos + basis.ux * u + basis.vx * v;
			double dy = basis.ay * cos + basis.uy * u + basis.vy * v;
			double dz = basis.az * cos + basis.uz * u + basis.vz * v;
			double angle = Math.acos(Math.min(1, cos)) / SPALL_HALF_ANGLE;
			double strength = (1 - 0.5 * angle * angle) * share;
			double reach = length;
			double[] panes = NO_PANES;
			VoxelWalk w = new VoxelWalk(ox, oy, oz, dx, dy, dz);
			while (w.enter < length) {
				if (!space.open(w.x, w.y, w.z)) {
					float r = space.resistance(w.x, w.y, w.z);
					double here = strength * HighExplosive.pastPanes(panes.length) * (1 - w.enter / length);
					if (!Float.isNaN(r) && r < SPALL_MAX_RESISTANCE && r < breaks * here) {
						shot.spalled.add(w.x, w.y, w.z);
					}
					if (!(r <= HighExplosive.FRAGILE) || panes.length == HighExplosive.MAX_PANES) {
						reach = w.enter;
						break;
					}
					panes = Arrays.copyOf(panes, panes.length + 1);
					panes[panes.length - 1] = w.enter;
				}
				w.next();
			}
			shot.spall.add(new Spall(ox, oy, oz, dx, dy, dz, reach, strength, panes));
		}
	}

	/** The axis and two directions square to it. */
	private static final class Basis {
		final double ax, ay, az, ux, uy, uz, vx, vy, vz;

		Basis(double ax, double ay, double az) {
			this.ax = ax;
			this.ay = ay;
			this.az = az;
			// Any direction not along the axis, crossed with it.
			double hx = Math.abs(ax) < 0.9 ? 1 : 0;
			double hy = Math.abs(ax) < 0.9 ? 0 : 1;
			double x = hy * az;
			double y = -hx * az;
			double z = hx * ay - hy * ax;
			double len = Math.sqrt(x * x + y * y + z * z);
			ux = x / len;
			uy = y / len;
			uz = z / len;
			vx = ay * uz - az * uy;
			vy = az * ux - ax * uz;
			vz = ax * uy - ay * ux;
		}
	}

	/**
	 * One spall ray: from (x, y, z) along unit (dx, dy, dz), as far as {@code reach} (where it hit a block, or the end of
	 * the cone). {@code strength} is 1 on the axis behind the first wall, less off it and behind later walls. {@code panes}
	 * is how far along it went through each glass-weak block.
	 */
	public record Spall(double x, double y, double z, double dx, double dy, double dz, double reach, double strength, double[] panes) {
		/** Its strength {@code d} blocks along: fading to nothing at the end of the cone, and less behind glass. */
		public double strengthAt(double d, double length) {
			int behind = 0;
			while (behind < panes.length && panes[behind] < d) behind++;
			return strength * HighExplosive.pastPanes(behind) * Math.max(0, 1 - d / length);
		}
	}

	/** What a charge does: the blocks it breaks, by part, and where its jet and spall go. */
	public static final class Shot {
		public final double power;
		public final double spallLength;
		public final BlockSet jet = new BlockSet();
		/** Around the jet's blocks, where the hole is wider than one block. */
		public final BlockSet channel = new BlockSet();
		public final BlockSet crater = new BlockSet();
		public final BlockSet scab = new BlockSet();
		public final BlockSet spalled = new BlockSet();
		public final List<Spall> spall = new ArrayList<>();
		/** How far along the axis the first block is, or -1 if the jet met none. */
		public double entry;
		/** How far along the axis the jet still hurts. */
		public double end;
		/** How far along the axis the last block it went through ends, or -1 if it went through none. */
		public double lastExit;

		Shot(double power) {
			this.power = power;
			this.spallLength = spallLength(power);
		}

		/** Every block it breaks. */
		public BlockSet broken() {
			BlockSet all = new BlockSet();
			all.addAll(jet);
			all.addAll(channel);
			all.addAll(crater);
			all.addAll(scab);
			all.addAll(spalled);
			return all;
		}
	}
}
