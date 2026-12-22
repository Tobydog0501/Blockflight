package net.blockflight.payload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The thermobaric pressure wave, in little voxel worlds. */
class ThermobaricTest {
	/** Solid blocks in a set, everything else open; a solid block breaks only if it has a resistance here. */
	private static final class World implements Thermobaric.Space {
		final Set<Long> solid = new HashSet<>();
		final Map<Long, Float> resistance = new HashMap<>();

		World box(int x0, int y0, int z0, int x1, int y1, int z1) {
			for (int x = x0; x <= x1; x++)
				for (int y = y0; y <= y1; y++)
					for (int z = z0; z <= z1; z++)
						solid.add(key(x, y, z));
			return this;
		}

		World clear(int x0, int y0, int z0, int x1, int y1, int z1) {
			for (int x = x0; x <= x1; x++)
				for (int y = y0; y <= y1; y++)
					for (int z = z0; z <= z1; z++) {
						solid.remove(key(x, y, z));
						resistance.remove(key(x, y, z));
					}
			return this;
		}

		/** A solid block the wave can break, as strong as {@code r}. */
		World breakable(int x, int y, int z, float r) {
			solid.add(key(x, y, z));
			resistance.put(key(x, y, z), r);
			return this;
		}

		@Override
		public boolean open(int x, int y, int z) {
			return !solid.contains(key(x, y, z));
		}

		@Override
		public float resistance(int x, int y, int z) {
			return resistance.getOrDefault(key(x, y, z), Float.POSITIVE_INFINITY);
		}

		private static long key(int x, int y, int z) {
			return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
		}
	}

	/** A blast of {@code power} in block {@code at}, watching the given blocks (watch ids 0, 1, ... in order). */
	private record Blast(Thermobaric.Result result, double power, double radius) {
		static Blast of(World w, int[] at, double power, int[]... watch) {
			Thermobaric.Grid grid = Thermobaric.capture(w, at[0], at[1], at[2], power);
			for (int[] b : watch) grid.watch(b[0], b[1], b[2]);
			return new Blast(grid.solve(), power, grid.radius);
		}

		double impulse(int[] b) {
			return result.impulse(b[0], b[1], b[2]);
		}

		double damage(int[] b) {
			return Thermobaric.damage(power, impulse(b), result.distance(b[0], b[1], b[2]), radius);
		}

		/** The sum of the pushes of the pulses at watched block {@code id}. */
		double[] push(int id) {
			double[] sum = new double[3];
			for (Thermobaric.Pulse p : result.pulses(id)) {
				sum[0] += p.airX();
				sum[1] += p.airY();
				sum[2] += p.airZ();
			}
			return sum;
		}
	}

	private static int[] at(int x, int y, int z) {
		return new int[] {x, y, z};
	}

	/** A floor at y = -1. */
	private static World ground() {
		return new World().box(-24, -1, -24, 24, -1, 24);
	}

	/** A room with an inside of 5×3×5 (x 0..4, y 0..2, z 0..4), stone walls and roof one block thick, no openings. */
	private static World sealedRoom() {
		return ground().box(-1, -1, -1, 5, 3, 5).clear(0, 0, 0, 4, 2, 4);
	}

	/** {@link #sealedRoom} with a 1×2 window in the x = 5 wall at z = 2, y = 1..2. */
	private static World roomWithWindow() {
		return sealedRoom().clear(5, 1, 2, 5, 2, 2);
	}

	private static World tunnel() {
		return new World().box(-24, -1, -2, 24, 3, 2).clear(-24, 0, -1, 24, 2, 1);
	}

	private static final int[] ROOM_BLAST = at(2, 1, 2);
	/** 2 blocks from the room blast, by the far wall from the window. */
	private static final int[] ROOM_SPOT = at(2, 1, 4);

	/** Damage 2 blocks from a power-6 blast on open ground: what the gains are measured against. */
	private static double openDamage() {
		return Blast.of(ground(), at(0, 0, 0), 6).damage(at(2, 0, 0));
	}

	@Test
	void openGroundHurtsLikeBefore() {
		Blast open = Blast.of(ground(), at(0, 0, 0), 6);
		double d2 = open.damage(at(2, 0, 0));
		double d4 = open.damage(at(4, 0, 0));
		System.out.printf("open ground, power 6: d2 %.2f d4 %.2f d6 %.2f d8 %.2f%n", d2, d4, open.damage(at(6, 0, 0)), open.damage(at(8, 0, 0)));
		assertEquals(7, d2, 7 * 0.25, "2 blocks away");
		assertEquals(5, d4, 5 * 0.25, "4 blocks away");
		assertEquals(0, open.damage(at(9, 0, 0)), 1e-9, "at the radius");
		assertEquals(0, open.damage(at(0, 0, 20)), 1e-9, "outside the grid");
	}

	@Test
	void confinementMultipliesTheDamage() {
		double open = openDamage();
		double sealed = Blast.of(sealedRoom(), ROOM_BLAST, 6).damage(ROOM_SPOT) / open;
		double window = Blast.of(roomWithWindow(), ROOM_BLAST, 6).damage(ROOM_SPOT) / open;
		double door = Blast.of(sealedRoom().clear(5, 0, 1, 5, 1, 3), ROOM_BLAST, 6).damage(ROOM_SPOT) / open;
		double tunnel = Blast.of(tunnel(), at(0, 1, 0), 6).damage(at(2, 1, 0)) / open;
		World trenchWorld = new World().box(-24, -4, -24, 24, -1, 24).clear(-24, -3, -1, 24, -1, 1);
		double trench = Blast.of(trenchWorld, at(0, -3, 0), 6).damage(at(2, -3, 0)) / open;
		double wall = Blast.of(ground().box(1, 0, -24, 1, 6, 24), at(0, 0, 0), 6).damage(at(0, 0, 2)) / open;
		World yardWorld = sealedRoom().clear(-1, 3, -1, 5, 3, 5);
		double yard = Blast.of(yardWorld, ROOM_BLAST, 6).damage(ROOM_SPOT) / open;
		System.out.printf("gain over open ground at 2 blocks: sealed %.2f window %.2f door %.2f tunnel %.2f trench %.2f roofless %.2f beside a wall %.2f%n",
			sealed, window, door, tunnel, trench, yard, wall);
		assertTrue(sealed >= 2.8, "sealed room: " + sealed);
		assertTrue(window >= 2.3, "room with a window: " + window);
		assertTrue(tunnel >= 2.2, "tunnel: " + tunnel);
		assertTrue(door >= 1.8, "room with a 3x2 door: " + door);
		assertTrue(trench <= 2, "trench: " + trench);
		assertTrue(yard < window, "four walls without a roof are less than a room: " + yard);
		assertTrue(wall <= 1.5, "beside a wall: " + wall);
		assertTrue(sealed > window && window > door, "the bigger the opening, the less it holds");
	}

	@Test
	void outsideTheWindowIsSpared() {
		Blast b = Blast.of(roomWithWindow(), ROOM_BLAST, 6);
		double inside = b.damage(ROOM_SPOT);
		double outside = b.damage(at(7, 1, 2));
		System.out.printf("room with a window: inside %.2f, outside the window %.2f%n", inside, outside);
		assertTrue(outside > 0, "some gets out");
		assertTrue(outside < inside / 4, "outside " + outside + " vs inside " + inside);
	}

	@Test
	void goesAroundAPillarButNotThroughAWall() {
		World w = roomWithWindow().box(2, 0, 3, 2, 2, 3);
		Blast b = Blast.of(w, at(2, 1, 1), 6);
		double inside = b.damage(at(4, 1, 1));
		double behindPillar = b.damage(at(2, 1, 4));
		double behindWall = b.damage(at(-2, 1, 2));
		System.out.printf("pillar room: inside %.2f, behind the pillar %.2f, behind the wall %.2f%n", inside, behindPillar, behindWall);
		assertTrue(behindPillar > inside / 2, "behind the pillar is hurt: " + behindPillar);
		assertTrue(behindWall < inside / 10, "the wall shields: " + behindWall);
		assertEquals(0, b.impulse(at(2, 1, 3)), 1e-9, "never inside a block");
	}

	@Test
	void reflectionsAddUpInACorner() {
		double corner = Blast.of(sealedRoom(), ROOM_BLAST, 6).result.peak(4, 0, 4);
		double open = Blast.of(ground(), at(0, 0, 0), 6).result.peak(3, 0, 0);
		System.out.printf("peak 3 blocks away: room corner %.3f, open ground %.3f%n", corner, open);
		assertTrue(corner > 1.3 * open, "corner " + corner + " vs open " + open);
	}

	@Test
	void eachEchoIsAPulse() {
		Blast sealed = Blast.of(sealedRoom(), ROOM_BLAST, 6, at(4, 1, 2));
		Blast open = Blast.of(ground(), at(0, 0, 0), 6, at(2, 0, 0));
		List<Thermobaric.Pulse> room = sealed.result.pulses(0);
		List<Thermobaric.Pulse> field = open.result.pulses(0);
		System.out.println("pulses: sealed room " + room.size() + ", open ground " + field.size());
		assertTrue(room.size() >= 3, "sealed room: " + room);
		assertTrue(field.size() >= 1 && field.size() <= 2, "open ground: " + field);
		assertTrue(room.size() <= Thermobaric.MAX_PULSES);
		assertEquals(1, room.stream().mapToDouble(Thermobaric.Pulse::share).sum(), 1e-6, "the shares add up");
		assertEquals(1, field.stream().mapToDouble(Thermobaric.Pulse::share).sum(), 1e-6, "the shares add up");
	}

	@Test
	void theWavePushesTheWayItGoes() {
		Blast open = Blast.of(ground(), at(0, 0, 0), 6, at(4, 0, 0), at(0, 0, -3));
		double[] east = open.push(0);
		double[] north = open.push(1);
		assertTrue(east[0] > 0 && east[0] > Math.abs(east[2]), "away from the blast: " + str(east));
		assertTrue(north[2] < 0 && -north[2] > Math.abs(north[0]), "away from the blast: " + str(north));
		Blast tunnel = Blast.of(tunnel(), at(0, 1, 0), 6, at(5, 1, 1));
		double[] along = tunnel.push(0);
		assertTrue(along[0] > 0 && along[0] > Math.abs(along[2]), "along the tunnel: " + str(along));
		Blast room = Blast.of(roomWithWindow(), ROOM_BLAST, 6, at(5, 1, 2));
		double[] out = room.push(0);
		assertTrue(out[0] > 0 && out[0] > Math.abs(out[2]), "out through the window: " + str(out));
		double k = Thermobaric.knockback(6);
		Blast near = Blast.of(ground(), at(0, 0, 0), 6, at(2, 0, 0));
		double close = Math.hypot(near.push(0)[0], near.push(0)[2]) * k;
		double further = Math.hypot(east[0], east[2]) * k;
		System.out.printf("knockback, power 6: open ground 2 blocks %.2f b/t, 4 blocks %.2f; tunnel 5 blocks %.2f; in the window %.2f%n",
			close, further, along[0] * k, out[0] * k);
		assertTrue(close > 0.5 && close < 1.2, "about TNT's push 2 blocks out: " + close);
		assertTrue(further < close, "less further out");
		assertTrue(along[0] * k > further, "a tunnel channels it");
	}

	private static String str(double[] v) {
		return String.format("(%.3f, %.3f, %.3f)", v[0], v[1], v[2]);
	}

	@Test
	void glassBlowsOutAndVents() {
		World glass = sealedRoom().breakable(5, 1, 2, 0.3F).breakable(5, 2, 2, 0.3F);
		Blast blown = Blast.of(glass, ROOM_BLAST, 4);
		assertEquals(2, blown.result.brokenCount(), "both panes of the window");
		List<int[]> broken = new java.util.ArrayList<>();
		blown.result.forEachBroken((x, y, z, i) -> broken.add(at(x, y, z)));
		assertTrue(broken.stream().allMatch(b -> b[0] == 5 && b[2] == 2), "only the window");
		Blast held = Blast.of(sealedRoom(), ROOM_BLAST, 4);
		assertEquals(0, held.result.brokenCount(), "stone holds");
		double vented = blown.impulse(ROOM_SPOT);
		double sealed = held.impulse(ROOM_SPOT);
		System.out.printf("power 4 room: glass window blown %.2f, sealed %.2f; outside after the glass went %.3f%n", vented, sealed,
			blown.impulse(at(7, 1, 2)));
		assertTrue(vented < sealed, "the broken window lets pressure out");
		assertTrue(blown.impulse(at(7, 1, 2)) > 0, "and the wave gets outside");
		// A wooden door (3) needs a bigger charge closer by.
		World door = sealedRoom().breakable(5, 0, 2, 3).breakable(5, 1, 2, 3);
		assertEquals(0, Blast.of(door, at(1, 1, 2), 2).result.brokenCount(), "a small charge across the room leaves the door");
		assertTrue(Blast.of(door, at(4, 1, 2), 16).result.brokenCount() > 0, "a big one beside it blows it off");
	}

	@Test
	void aBigChargeIsQuickEnough() {
		long start = BlastWorlds.cpuNanos();
		Blast big = Blast.of(ground(), at(0, 0, 0), 500, at(3, 0, 0));
		long ms = (BlastWorlds.cpuNanos() - start) / 1_000_000;
		System.out.println("power 500 on open ground: " + big.result.cells + " cells x " + big.result.steps + " steps in " + ms + " ms");
		assertTrue(ms < 1000, ms + " ms");
		assertEquals(16, big.radius, 1e-9);
	}

	@Test
	void fireAndRadius() {
		assertEquals(9, Thermobaric.radius(6), 1e-9);
		assertEquals(16, Thermobaric.radius(500), 1e-9);
		assertEquals(40, Thermobaric.fireTicks(0));
		assertEquals(160, Thermobaric.fireTicks(10));
		assertTrue(Thermobaric.fireChance(0.28) > 0.07 && Thermobaric.fireChance(0.28) < 0.09, "open ground stays about as before");
		assertEquals(0.38, Thermobaric.fireChance(10), 1e-9);
	}
}
