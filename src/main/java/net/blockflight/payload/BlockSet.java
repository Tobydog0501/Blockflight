package net.blockflight.payload;

import java.util.LinkedHashSet;

/** Block positions, each once, in the order they were added. */
public final class BlockSet {
	private final LinkedHashSet<Long> blocks = new LinkedHashSet<>();

	private static long pack(int x, int y, int z) {
		return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
	}

	/** True if it wasn't in yet. */
	public boolean add(int x, int y, int z) {
		return blocks.add(pack(x, y, z));
	}

	public void addAll(BlockSet other) {
		blocks.addAll(other.blocks);
	}

	public boolean contains(int x, int y, int z) {
		return blocks.contains(pack(x, y, z));
	}

	public int size() {
		return blocks.size();
	}

	public boolean isEmpty() {
		return blocks.isEmpty();
	}

	public void forEach(Visitor visit) {
		for (long b : blocks) {
			visit.visit((int) (b >> 38), (int) (b << 52 >> 52), (int) (b << 26 >> 38));
		}
	}

	public interface Visitor {
		void visit(int x, int y, int z);
	}
}
