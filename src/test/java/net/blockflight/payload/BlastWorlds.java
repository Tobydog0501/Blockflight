package net.blockflight.payload;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Little test worlds for {@link HighExplosive} and {@link ApJet}, and vanilla's explosion to compare with. */
final class BlastWorlds {
	static final float AIR = Float.NaN;
	static final float DIRT = 0.5F;
	static final float GLASS = 0.3F;
	static final float PLANKS = 3;
	static final float STONE = 6;
	static final float OBSIDIAN = 1200;
	/** To an AP charge (vanilla: blast resistance 6 like stone, hardness 5). */
	static final float IRON = ApJet.toughness(6, 5);
	static final float WATER = Float.POSITIVE_INFINITY;

	private BlastWorlds() {
	}

	/** CPU time of this thread, to check that something is quick: other programs and tests running don't count. */
	static long cpuNanos() {
		return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	/** A world of blocks, each with its blast resistance; open ones are listed separately (plants). Air elsewhere. */
	static class World implements BlastSpace {
		final Map<Long, Float> blocks = new HashMap<>();
		final Set<Long> open = new HashSet<>();
		/** Blocks matching this are {@code fill} (cheap infinite ground / walls). */
		final Region region;
		final float fill;

		World(Region region, float fill) {
			this.region = region;
			this.fill = fill;
		}

		static long key(int x, int y, int z) {
			return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
		}

		World set(int x, int y, int z, float resistance) {
			blocks.put(key(x, y, z), resistance);
			return this;
		}

		World plant(int x, int y, int z) {
			blocks.put(key(x, y, z), 0F);
			open.add(key(x, y, z));
			return this;
		}

		@Override
		public boolean open(int x, int y, int z) {
			return Float.isNaN(resistance(x, y, z)) || open.contains(key(x, y, z));
		}

		@Override
		public float resistance(int x, int y, int z) {
			Float r = blocks.get(key(x, y, z));
			if (r != null) return r;
			return region.contains(x, y, z) ? fill : AIR;
		}
	}

	interface Region {
		boolean contains(int x, int y, int z);
	}

	/** Ground of this material below y = 0. */
	static World ground(float material) {
		return new World((x, y, z) -> y < 0, material);
	}

	/** A wall of this material from x = 0 on, {@code thick} blocks thick (0 = endless). */
	static World wall(float material, int thick) {
		return new World((x, y, z) -> x >= 0 && (thick == 0 || x < thick), material);
	}

	/**
	 * Vanilla's explosion rays (Explosion/ServerExplosion#calculateExplodedPositions) with the random strength at its
	 * mean (1.0), counting the blocks it would break.
	 */
	static int vanilla(BlastSpace space, double x, double y, double z, double power) {
		return vanillaSet(space, x, y, z, power).size();
	}

	static Set<Long> vanillaSet(BlastSpace space, double x, double y, double z, double power) {
		Set<Long> hit = new HashSet<>();
		for (int i = 0; i < 16; i++) {
			for (int j = 0; j < 16; j++) {
				for (int k = 0; k < 16; k++) {
					if (i != 0 && i != 15 && j != 0 && j != 15 && k != 0 && k != 15) continue;
					double dx = i / 15.0 * 2 - 1;
					double dy = j / 15.0 * 2 - 1;
					double dz = k / 15.0 * 2 - 1;
					double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
					dx /= len;
					dy /= len;
					dz /= len;
					double f = power;
					double px = x;
					double py = y;
					double pz = z;
					while (f > 0) {
						int bx = (int) Math.floor(px);
						int by = (int) Math.floor(py);
						int bz = (int) Math.floor(pz);
						float r = space.resistance(bx, by, bz);
						if (!Float.isNaN(r)) {
							f -= (Math.min(r, 3600000) + 0.3) * 0.3;
						}
						if (f > 0 && !Float.isNaN(r) && r < 3600000) hit.add(World.key(bx, by, bz));
						px += dx * 0.3;
						py += dy * 0.3;
						pz += dz * 0.3;
						f -= 0.22500001;
					}
				}
			}
		}
		return hit;
	}
}
