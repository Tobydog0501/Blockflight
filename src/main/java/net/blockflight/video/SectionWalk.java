package net.blockflight.video;

import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Finds the chunk sections (cubes of 16 blocks) that a camera can see, for the extra pictures of a recording: Minecraft only keeps track of them for the
 * one camera of the screen.
 *
 * <p>It walks from the camera's own section to its neighbours and on from there, through sides you can see through, never back towards the camera
 * and never out of the picture. What's behind solid ground is never reached, so caves aren't drawn. Unlike Minecraft, which spreads this over
 * several frames on another thread, it remembers nothing: the camera can be somewhere else every time.
 *
 * <p>Sides are numbered like Minecraft's directions: down, up, north (-z), south (+z), west (-x), east (+x), so the opposite of {@code s} is {@code s ^ 1}.
 * Not thread safe.
 *
 * @param <S> a section
 */
public final class SectionWalk<S> {
	private static final int[] DX = {0, 0, 0, 0, -1, 1};
	private static final int[] DY = {-1, 1, 0, 0, 0, 0};
	private static final int[] DZ = {0, 0, -1, 1, 0, 0};

	/** The sections there are. */
	public interface World<S> {
		/** The section at these section coordinates, or null if there is none. */
		@Nullable S section(int x, int y, int z);

		/** Whether you can see through it, from one of its sides out of another. */
		boolean seeThrough(S section, int from, int to);

		/** Whether any of it is in the picture. */
		boolean inPicture(S section);
	}

	// A box of sections around the camera, reused for every walk.
	private int width;
	private int height;
	/** The walk that last came to each section (they're counted, so nothing has to be cleared). */
	private int[] seen = {};
	/** The directions the walk came into each section by, and those it has gone on its way there, as bits. */
	private byte[] cameBy = {};
	private byte[] gone = {};
	/** What's there; null: nothing, or out of the picture. */
	private Object[] sections = {};
	private int[] queue = {};
	private int walk;
	private int queued;

	/**
	 * Adds the sections that can be seen to {@code out}, the nearest first.
	 *
	 * @param cx the camera's section (also cy, cz); it may be above, below or beside the world's
	 * @param radius how many sections to go to each side
	 * @param minY the world's lowest section
	 * @param maxY its highest
	 */
	public void find(World<S> world, int cx, int cy, int cz, int radius, int minY, int maxY, List<S> out) {
		begin(2 * radius + 1, maxY - minY + 1);
		S own = cy < minY || cy > maxY ? null : world.section(cx, cy, cz);
		if (own != null) {
			add(index(radius, cy - minY, radius), own, 0, 0);
		} else {
			startOutside(world, cx, cy, cz, radius, minY, maxY);
		}
		for (int head = 0; head < queued; head++) {
			int i = queue[head];
			@SuppressWarnings("unchecked")
			S section = (S) sections[i];
			out.add(section);
			int y = i % height;
			int z = i / height % width;
			int x = i / height / width;
			for (int side = 0; side < 6; side++) {
				if ((gone[i] & 1 << (side ^ 1)) != 0) continue; // that would be back towards the camera
				int nx = x + DX[side];
				int ny = y + DY[side];
				int nz = z + DZ[side];
				if (nx < 0 || nx >= width || ny < 0 || ny >= height || nz < 0 || nz >= width || !leadsOn(world, section, cameBy[i], side)) continue;
				int n = index(nx, ny, nz);
				if (seen[n] == walk) {
					cameBy[n] |= (byte) (1 << side); // one more way in (if its turn is still to come)
					continue;
				}
				S next = world.section(cx - radius + nx, minY + ny, cz - radius + nz);
				if (next != null && world.inPicture(next)) {
					add(n, next, 1 << side, gone[i] | 1 << side);
				} else {
					seen[n] = walk;
				}
			}
		}
		for (int k = 0; k < queued; k++) sections[queue[k]] = null; // don't keep an old world's sections alive
	}

	/** Whether you see out of this side of a section, having come into it by any of these directions (0: the camera is in it, or it's where the walk starts). */
	private static <S> boolean leadsOn(World<S> world, S section, int cameBy, int side) {
		if (cameBy == 0) return true;
		for (int d = 0; d < 6; d++) {
			if ((cameBy & 1 << d) != 0 && world.seeThrough(section, d ^ 1, side)) return true;
		}
		return false;
	}

	/** The camera isn't in any section: starts at all those in the picture with nothing in front of them, seen from the camera. */
	private void startOutside(World<S> world, int cx, int cy, int cz, int radius, int minY, int maxY) {
		// Above or below the world (and not beside it) that's only its top or bottom layer.
		int layer = Math.max(minY, Math.min(maxY, cy));
		boolean beside = world.section(cx, layer, cz) == null;
		int from = beside ? minY : layer;
		int to = beside ? maxY : layer;
		long[] starts = new long[64];
		int n = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				for (int y = from; y <= to; y++) {
					int dy = y - cy;
					S s = world.section(cx + dx, y, cz + dz);
					if (s == null || facing(world, cx, cy, cz, dx, dy, dz, minY, maxY) == 0 || !world.inPicture(s)) continue;
					if (n == starts.length) starts = Arrays.copyOf(starts, n * 2);
					starts[n++] = (long) (dx * dx + dy * dy + dz * dz) << 32 | index(dx + radius, y - minY, dz + radius);
				}
			}
		}
		Arrays.sort(starts, 0, n);
		for (int k = 0; k < n; k++) {
			int i = (int) starts[k];
			int y = i % height + minY;
			int dz = i / height % width - radius;
			int dx = i / height / width - radius;
			int dy = y - cy;
			int away = (dy < 0 ? 1 : dy > 0 ? 2 : 0) | (dz < 0 ? 4 : dz > 0 ? 8 : 0) | (dx < 0 ? 16 : dx > 0 ? 32 : 0);
			S s = world.section(cx + dx, y, cz + dz);
			if (s != null) add(i, s, facing(world, cx, cy, cz, dx, dy, dz, minY, maxY), away);
		}
	}

	/** The directions, as bits, in which the camera looks at a section with no other section in front of it. */
	private static <S> int facing(World<S> world, int cx, int cy, int cz, int dx, int dy, int dz, int minY, int maxY) {
		int x = cx + dx;
		int y = cy + dy;
		int z = cz + dz;
		int bits = 0;
		if (dy < 0 && (y == maxY || world.section(x, y + 1, z) == null)) bits |= 1;
		if (dy > 0 && (y == minY || world.section(x, y - 1, z) == null)) bits |= 2;
		if (dz < 0 && world.section(x, y, z + 1) == null) bits |= 4;
		if (dz > 0 && world.section(x, y, z - 1) == null) bits |= 8;
		if (dx < 0 && world.section(x + 1, y, z) == null) bits |= 16;
		if (dx > 0 && world.section(x - 1, y, z) == null) bits |= 32;
		return bits;
	}

	private void begin(int width, int height) {
		this.width = width;
		this.height = height;
		int volume = width * width * height;
		if (seen.length < volume) {
			seen = new int[volume];
			cameBy = new byte[volume];
			gone = new byte[volume];
			sections = new Object[volume];
			queue = new int[volume];
			walk = 0;
		}
		walk++;
		queued = 0;
	}

	private int index(int x, int y, int z) {
		return (x * width + z) * height + y;
	}

	private void add(int i, S section, int cameBy, int gone) {
		seen[i] = walk;
		sections[i] = section;
		this.cameBy[i] = (byte) cameBy;
		this.gone[i] = (byte) gone;
		queue[queued++] = i;
	}
}
