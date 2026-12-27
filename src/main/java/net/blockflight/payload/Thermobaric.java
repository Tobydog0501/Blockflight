package net.blockflight.payload;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The maths of a thermal (thermobaric) warhead: a pressure wave on the block grid.
 *
 * <p>The fuel cloud goes off and its pressure spreads through open blocks as a wave (the acoustic wave equation, one
 * cell per block). Walls throw {@link #WALL_REFLECTION 70 %} of it back, and the echoes add up. In the open the wave
 * runs off and is gone. In a room, bunker or tunnel it bounces around, and while the room stays closed the pressure
 * stays up. That's what makes a thermobaric charge deadly indoors, so there's no separate "how enclosed" score: the
 * {@linkplain Result#impulse impulse} (pressure over time) each block feels already says it. A window or door the drone
 * came in through lets some of it out. Glass, doors and other weak blocks blow out when the pressure on them is high
 * enough, and then they vent too.
 *
 * <p>Use: {@link #capture} the world around the blast (on the server thread), {@link Grid#watch} the blocks the victims
 * stand in, then {@link Grid#solve} (any thread). For each watched block it gives the {@linkplain Pulse pulses} that hit
 * it: the first wave and each echo, with the push of the air at that moment.
 */
public final class Thermobaric {
	/** The largest fill radius (blocks), so huge creative blasts stay cheap. */
	public static final double MAX_RADIUS = 16;
	/** Blocks at least this blast-resistant (stone and up) never break; weaker ones can. */
	public static final float UNBREAKABLE_RESISTANCE = 6;
	/** The most pulses (the first wave and its echoes) one victim feels. */
	public static final int MAX_PULSES = 8;
	/** The most knockback one pulse gives, in blocks per tick. */
	public static final double MAX_KNOCKBACK = 3;

	/** Blocks of wave-absorbing border outside the radius, so open air acts as open, not as the inside of a box. */
	static final int SPONGE = 4;
	/** The time step, as the share of a block a wave crosses in it (stable up to 1/√3). */
	static final float COURANT = 0.5F;
	/** How much of the pressure a wall throws back. */
	static final float WALL_REFLECTION = 0.7F;
	/** How long the wave runs, in radii crossed. */
	static final float DURATION = 3;
	/** A block breaks when power × this × the pressure beside it reaches its blast resistance. */
	public static final double BREAK = 2.0;
	/** Damage = power × this × I / (1 + I), I being the impulse. */
	static final double DAMAGE = 5.35;
	/** Knockback (blocks per tick) per unit of push (see {@link Pulse}) and power. */
	static final double KNOCKBACK = 0.52;
	/** An echo counts as a pulse of its own when it rises this share of the strongest pulse above the last dip. */
	static final double PULSE_RISE = 0.15;

	private Thermobaric() {
	}

	/** How far the wave reaches, in blocks: 6 + power / 2, at most {@link #MAX_RADIUS}. */
	public static double radius(double power) {
		return Math.min(MAX_RADIUS, 6 + Math.max(0, power) / 2);
	}

	/**
	 * Damage to something that felt this {@code impulse}, {@code distance} blocks (along the furthest axis) from the
	 * blast: power × 5.35 × I / (1 + I), so a closed room hurts about 3.4 times as much as the open, fading to nothing
	 * over the last 2 blocks of the radius.
	 */
	public static double damage(double power, double impulse, double distance, double radius) {
		if (!(impulse > 0) || !(radius > 0)) return 0;
		double fade = Math.max(0, Math.min(1, (radius - distance) / 2));
		return power * DAMAGE * impulse / (1 + impulse) * fade;
	}

	/** How long something that felt this impulse burns (ticks): 2 s at the least, 8 s at the most. */
	public static int fireTicks(double impulse) {
		return (int) Math.round(Math.max(40, Math.min(160, 40 + 40 * Math.max(0, impulse))));
	}

	/** The chance that a block of floor the wave went over catches fire. */
	public static double fireChance(double impulse) {
		return Math.min(0.38, 0.05 + 0.11 * Math.max(0, impulse));
	}

	/** Knockback (blocks per tick) per unit of a {@link Pulse}'s push. */
	public static double knockback(double power) {
		return Math.max(0, power) * KNOCKBACK;
	}

	/** The world as the wave sees it. */
	public interface Space {
		/** The wave can flow through this block (nothing to collide with). */
		boolean open(int x, int y, int z);

		/**
		 * What it takes to break this (not open) block: its blast resistance, or infinity if the wave can't break it
		 * (too strong, unbreakable, or block damage is off).
		 */
		float resistance(int x, int y, int z);
	}

	/**
	 * Reads the blocks around a blast in block (x, y, z) of this power: every open block the wave could get to, also
	 * behind blocks it could break, and the walls around them. The start block counts as open.
	 */
	public static Grid capture(Space space, int x, int y, int z, double power) {
		return new Grid(space, x, y, z, power);
	}

	/**
	 * One hit on a victim: the first wave or an echo. {@code share} is its part of the impulse (a victim's pulses add up
	 * to 1); {@code air} is its push: the way its energy flowed past. A victim's pushes add up to the square root of all
	 * the energy that flowed past it, so they fade with distance like the pressure.
	 */
	public record Pulse(double share, double airX, double airY, double airZ) {
	}

	private static final byte UNREAD = 0;
	private static final byte WALL = 1;
	private static final byte BREAKABLE = 2;
	private static final byte AIR = 3;
	private static final byte ACTIVE = 4;

	/** The blocks around a blast, ready to {@link #solve}. */
	public static final class Grid {
		public final int originX;
		public final int originY;
		public final int originZ;
		public final double power;
		public final double radius;
		/** Half the side of the cube, sponge included. */
		private final int half;
		/** The radius in whole blocks, where the sponge starts. */
		private final int inner;
		/** The side of the stored cube: the simulated cube plus a wall of one cell all round. */
		private final int side;
		private final int strideX;
		private final int strideY;
		private final byte[] kind;
		private final float[] resistance;
		private final List<Integer> watched = new ArrayList<>();
		private boolean solved;

		Grid(Space space, int x, int y, int z, double power) {
			this.originX = x;
			this.originY = y;
			this.originZ = z;
			this.power = power;
			this.radius = radius(power);
			this.inner = (int) Math.ceil(radius);
			this.half = inner + SPONGE;
			this.side = 2 * half + 3;
			this.strideY = side;
			this.strideX = side * side;
			this.kind = new byte[side * side * side];
			this.resistance = new float[kind.length];
			read(space);
		}

		private int index(int dx, int dy, int dz) {
			return (dx + half + 1) * strideX + (dy + half + 1) * strideY + (dz + half + 1);
		}

		private boolean inside(int dx, int dy, int dz) {
			return Math.abs(dx) <= half && Math.abs(dy) <= half && Math.abs(dz) <= half;
		}

		/** Floods out from the start through open and breakable blocks, reading each block it touches once. */
		private void read(Space space) {
			int[] queue = new int[3 * 64];
			int head = 0;
			int tail = 0;
			kind[index(0, 0, 0)] = AIR;
			queue[tail++] = 0;
			queue[tail++] = 0;
			queue[tail++] = 0;
			while (head < tail) {
				int dx = queue[head++];
				int dy = queue[head++];
				int dz = queue[head++];
				for (int[] f : FACES) {
					int nx = dx + f[0];
					int ny = dy + f[1];
					int nz = dz + f[2];
					if (!inside(nx, ny, nz)) continue;
					int j = index(nx, ny, nz);
					if (kind[j] != UNREAD) continue;
					if (space.open(originX + nx, originY + ny, originZ + nz)) {
						kind[j] = AIR;
					} else {
						float r = space.resistance(originX + nx, originY + ny, originZ + nz);
						if (r >= 0 && r < UNBREAKABLE_RESISTANCE) {
							kind[j] = BREAKABLE;
							resistance[j] = r;
						} else {
							kind[j] = WALL;
							continue;
						}
					}
					if (tail + 3 > queue.length) queue = Arrays.copyOf(queue, queue.length * 2);
					queue[tail++] = nx;
					queue[tail++] = ny;
					queue[tail++] = nz;
				}
			}
		}

		/**
		 * Asks for the pulses that hit block (x, y, z) (world coordinates). Returns the id to look them up in the
		 * {@link Result} by, or -1 if the block is outside the grid. Call before {@link #solve}.
		 */
		public int watch(int x, int y, int z) {
			int dx = x - originX;
			int dy = y - originY;
			int dz = z - originZ;
			if (!inside(dx, dy, dz)) return -1;
			watched.add(index(dx, dy, dz));
			return watched.size() - 1;
		}

		/** Runs the wave. Once only; any thread, but nothing else may touch the grid meanwhile. */
		public Result solve() {
			if (solved) throw new IllegalStateException("already solved");
			solved = true;
			return new Solver(this).run();
		}
	}

	private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	/** The time-stepped wave over a {@link Grid}. */
	private static final class Solver {
		private final Grid g;
		private final byte[] kind;
		/** Open neighbours of each simulated cell. */
		private final byte[] open;
		private float[] p;
		private float[] prev;
		private final float[] impulse;
		private final float[] peak;
		/** The simulated cells, and how much of their pressure each keeps per step (less than 1 in the sponge). */
		private int[] cells = new int[256];
		private float[] keep = new float[256];
		private int count;
		/** Breakable blocks touching the simulated air. */
		private int[] frontier = new int[64];
		private int frontierSize;
		private final boolean[] onFrontier;
		private int[] broken = new int[16];
		private int brokenSize;
		private final int[] offsets;

		Solver(Grid g) {
			this.g = g;
			this.kind = g.kind.clone();
			int n = kind.length;
			this.open = new byte[n];
			this.p = new float[n];
			this.prev = new float[n];
			this.impulse = new float[n];
			this.peak = new float[n];
			this.onFrontier = new boolean[n];
			this.offsets = new int[] {g.strideX, -g.strideX, g.strideY, -g.strideY, 1, -1};
		}

		/** Makes an air cell part of the wave, with everything open it connects to. */
		private void flood(int start) {
			int[] stack = new int[64];
			int top = 0;
			activate(start);
			stack[top++] = start;
			while (top > 0) {
				int i = stack[--top];
				for (int o : offsets) {
					int j = i + o;
					if (kind[j] == AIR) {
						activate(j);
						if (top == stack.length) stack = Arrays.copyOf(stack, top * 2);
						stack[top++] = j;
					} else if (kind[j] == BREAKABLE && !onFrontier[j]) {
						onFrontier[j] = true;
						if (frontierSize == frontier.length) frontier = Arrays.copyOf(frontier, frontierSize * 2);
						frontier[frontierSize++] = j;
					}
				}
			}
		}

		private void activate(int i) {
			kind[i] = ACTIVE;
			int k = 0;
			for (int o : offsets) {
				if (kind[i + o] == ACTIVE) {
					k++;
					open[i + o]++;
				}
			}
			open[i] = (byte) k;
			if (count == cells.length) {
				cells = Arrays.copyOf(cells, count * 2);
				keep = Arrays.copyOf(keep, count * 2);
			}
			int depth = chebyshev(i) - g.inner;
			keep[count] = depth <= 0 ? 1F : (float) (1 - 0.25 * (depth / (double) SPONGE) * (depth / (double) SPONGE));
			cells[count++] = i;
		}

		/** Distance from the blast cell along the furthest axis. */
		private int chebyshev(int i) {
			int c = g.half + 1;
			int dx = i / g.strideX - c;
			int dy = i / g.strideY % g.side - c;
			int dz = i % g.side - c;
			return Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
		}

		Result run() {
			int origin = g.index(0, 0, 0);
			flood(origin);
			// The fuel cloud: about a block and a half across, at rest.
			for (int a = 0; a < count; a++) {
				int i = cells[a];
				int c = g.half + 1;
				int dx = i / g.strideX - c;
				int dy = i / g.strideY % g.side - c;
				int dz = i % g.side - c;
				float v = (float) Math.exp(-(dx * dx + dy * dy + dz * dz) / 2.0);
				p[i] = v;
				prev[i] = v;
			}
			float l = COURANT;
			float l2 = l * l;
			float beta = (1 - WALL_REFLECTION) / (1 + WALL_REFLECTION);
			float[] loss = new float[7];
			for (int w = 0; w <= 6; w++) loss[w] = l * beta * w / 2;
			int steps = (int) (DURATION * g.inner / l);

			int watches = g.watched.size();
			int[] watchCell = new int[watches];
			for (int w = 0; w < watches; w++) watchCell[w] = g.watched.get(w);
			// Per watched cell: pressure at each sample (0 before the blast, the cloud, then after each step) and the
			// air speed with it.
			float[][] series = new float[watches][steps + 2];
			float[][] air = new float[watches][3 * (steps + 2)];
			float[][] speed = new float[watches][3];
			for (int w = 0; w < watches; w++) series[w][1] = p[watchCell[w]];

			int sX = g.strideX;
			int sY = g.strideY;
			for (int s = 0; s < steps; s++) {
				float[] cur = p;
				float[] old = prev;
				for (int a = 0; a < count; a++) {
					int i = cells[a];
					float pi = cur[i];
					float sum = cur[i + 1] + cur[i - 1] + cur[i + sY] + cur[i - sY] + cur[i + sX] + cur[i - sX];
					int k = open[i];
					float b = loss[6 - k];
					float v = ((2 - k * l2) * pi + l2 * sum - (1 - b) * old[i]) / (1 + b) * keep[a];
					old[i] = v;
					if (v > peak[i]) peak[i] = v;
					if (v > 0) impulse[i] += v * l;
				}
				// What was current is the previous step now: the sponge soaks it too.
				for (int a = 0; a < count; a++) {
					if (keep[a] < 1) cur[cells[a]] *= keep[a];
				}
				p = old;
				prev = cur;

				for (int w = 0; w < watches; w++) {
					int i = watchCell[w];
					if (kind[i] != ACTIVE) continue;
					float[] u = speed[w];
					for (int axis = 0; axis < 3; axis++) {
						int o = offsets[2 * axis];
						float ahead = kind[i + o] == ACTIVE ? p[i + o] : p[i];
						float behind = kind[i - o] == ACTIVE ? p[i - o] : p[i];
						u[axis] -= l * (ahead - behind) / 2;
						air[w][3 * (s + 2) + axis] = u[axis];
					}
					series[w][s + 2] = p[i];
				}

				breakBlocks();
			}
			return new Result(g, kind, impulse, peak, Arrays.copyOf(broken, brokenSize), pulses(series, air, steps), steps, count);
		}

		/** Blows out each breakable block the pressure beside it is now too much for; the air behind joins the wave. */
		private void breakBlocks() {
			int size = frontierSize;
			for (int b = 0; b < size; b++) {
				int f = frontier[b];
				if (kind[f] != BREAKABLE) continue;
				float most = 0;
				for (int o : offsets) {
					if (kind[f + o] == ACTIVE && p[f + o] > most) most = p[f + o];
				}
				if (g.power * BREAK * most >= g.resistance[f]) {
					if (brokenSize == broken.length) broken = Arrays.copyOf(broken, brokenSize * 2);
					broken[brokenSize++] = f;
					kind[f] = AIR;
					p[f] = 0;
					prev[f] = 0;
					flood(f);
				}
			}
		}

		/**
		 * Splits each watched cell's pressure into pulses: each peak that rises {@link #PULSE_RISE} of the strongest
		 * above the dip before it starts a pulse, which runs to the lowest point before the next one.
		 */
		private static List<List<Pulse>> pulses(float[][] series, float[][] air, int steps) {
			List<List<Pulse>> out = new ArrayList<>(series.length);
			for (int w = 0; w < series.length; w++) {
				float[] s = series[w];
				int last = s.length - 1;
				float top = 0;
				for (float v : s) top = Math.max(top, v);
				List<Integer> peaks = new ArrayList<>();
				if (top > 0) {
					float dip = 0;
					for (int t = 1; t <= last; t++) {
						boolean max = s[t] > s[t - 1] && (t == last || s[t] >= s[t + 1]);
						if (max && s[t] - dip >= PULSE_RISE * top) {
							peaks.add(t);
							dip = s[t];
						}
						dip = Math.min(dip, s[t]);
					}
				}
				// Impulse is counted from the first step on, like Result.impulse.
				double total = 0;
				for (int t = 2; t <= last; t++) total += Math.max(0, s[t]) * COURANT;
				if (peaks.isEmpty() || total <= 0) {
					out.add(List.of());
					continue;
				}
				if (peaks.size() > MAX_PULSES) peaks = peaks.subList(0, MAX_PULSES);
				List<Pulse> pulses = new ArrayList<>(peaks.size());
				int from = 2;
				for (int k = 0; k < peaks.size(); k++) {
					int to = last + 1;
					if (k + 1 < peaks.size()) {
						// The lowest point between this peak and the next.
						int lowest = peaks.get(k);
						for (int t = peaks.get(k); t < peaks.get(k + 1); t++) {
							if (s[t] < s[lowest]) lowest = t;
						}
						to = lowest;
					}
					// Its share of the impulse, and which way its energy went: ∫ p·u dt, outward for a passing wave
					// whether it presses or pulls, next to nothing for one just bouncing to and fro.
					double part = 0;
					double ax = 0;
					double ay = 0;
					double az = 0;
					for (int t = from; t < to; t++) {
						part += Math.max(0, s[t]) * COURANT;
						ax += s[t] * air[w][3 * t] * COURANT;
						ay += s[t] * air[w][3 * t + 1] * COURANT;
						az += s[t] * air[w][3 * t + 2] * COURANT;
					}
					pulses.add(new Pulse(part / total, ax, ay, az));
					from = Math.max(from, to);
				}
				// The pushes, as strong as the square root of all the energy that went past, so they fade like the
				// pressure does; each pulse gets its part.
				double flow = 0;
				for (Pulse p : pulses) flow += Math.sqrt(p.airX * p.airX + p.airY * p.airY + p.airZ * p.airZ);
				double scale = flow > 0 ? Math.sqrt(flow) / flow : 0;
				pulses.replaceAll(p -> new Pulse(p.share, p.airX * scale, p.airY * scale, p.airZ * scale));
				out.add(pulses);
			}
			return out;
		}
	}

	/** What the wave did: the impulse and peak pressure at each block, the pulses at the watched ones, what broke. */
	public static final class Result {
		private final Grid g;
		private final byte[] kind;
		private final float[] impulse;
		private final float[] peak;
		private final int[] broken;
		private final List<List<Pulse>> pulses;
		/** How many steps the wave ran, and over how many blocks at the end (for the log). */
		public final int steps;
		public final int cells;

		Result(Grid g, byte[] kind, float[] impulse, float[] peak, int[] broken, List<List<Pulse>> pulses, int steps, int cells) {
			this.g = g;
			this.kind = kind;
			this.impulse = impulse;
			this.peak = peak;
			this.broken = broken;
			this.pulses = pulses;
			this.steps = steps;
			this.cells = cells;
		}

		private int cell(int x, int y, int z) {
			int dx = x - g.originX;
			int dy = y - g.originY;
			int dz = z - g.originZ;
			return g.inside(dx, dy, dz) ? g.index(dx, dy, dz) : -1;
		}

		/** The pressure over time at block (x, y, z): 0 where the wave never got. What damage and fire go by. */
		public double impulse(int x, int y, int z) {
			int i = cell(x, y, z);
			return i < 0 ? 0 : impulse[i];
		}

		/** The highest pressure at block (x, y, z). */
		public double peak(int x, int y, int z) {
			int i = cell(x, y, z);
			return i < 0 ? 0 : peak[i];
		}

		/** Distance from the blast block to (x, y, z) along the furthest axis. */
		public int distance(int x, int y, int z) {
			return Math.max(Math.abs(x - g.originX), Math.max(Math.abs(y - g.originY), Math.abs(z - g.originZ)));
		}

		/** The pulses that hit watched block {@code id} ({@link Grid#watch}), in order; empty if none. */
		public List<Pulse> pulses(int id) {
			return id < 0 || id >= pulses.size() ? List.of() : pulses.get(id);
		}

		/** The impulse at watched block {@code id}. */
		public double watchedImpulse(int id) {
			return id < 0 || id >= g.watched.size() ? 0 : impulse[g.watched.get(id)];
		}

		/** How many blocks blew out. */
		public int brokenCount() {
			return broken.length;
		}

		/** Calls {@code visit} for each block that blew out, in the order they went. */
		public void forEachBroken(BlockVisitor visit) {
			for (int i : broken) visitCell(i, visit);
		}

		/** Calls {@code visit} for every open block the wave went through. */
		public void forEachCell(BlockVisitor visit) {
			for (int i = 0; i < kind.length; i++) {
				if (kind[i] == ACTIVE) visitCell(i, visit);
			}
		}

		private void visitCell(int i, BlockVisitor visit) {
			int c = g.half + 1;
			int x = g.originX + i / g.strideX - c;
			int y = g.originY + i / g.strideY % g.side - c;
			int z = g.originZ + i % g.side - c;
			visit.accept(x, y, z, impulse[i]);
		}

		public interface BlockVisitor {
			void accept(int x, int y, int z, double impulse);
		}
	}
}
