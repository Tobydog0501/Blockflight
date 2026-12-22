package net.blockflight.block;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * Reads the blocks along a radar's or a jammer's beam. Never loads a chunk: blocks in chunks that aren't loaded count as
 * nothing. Quick for blocks next to each other, as it remembers the last chunk and skips sections of air. Make a new one
 * each tick; server thread only.
 */
public final class LoadedBlocks {
	private final ServerLevel level;
	private long key = Long.MIN_VALUE;
	private @Nullable LevelChunk chunk;

	public LoadedBlocks(ServerLevel level) {
		this.level = level;
	}

	/** The block here, or null for air (and where nothing is loaded). */
	public @Nullable BlockState get(int x, int y, int z) {
		long k = ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL);
		if (k != key) {
			key = k;
			chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		}
		LevelChunk c = chunk;
		if (c == null) {
			return null;
		}
		LevelChunkSection[] sections = c.getSections();
		int section = c.getSectionIndex(y);
		if (section < 0 || section >= sections.length || sections[section].hasOnlyAir()) {
			return null; // most of the way, usually
		}
		BlockState state = sections[section].getBlockState(x & 15, y & 15, z & 15);
		return state.isAir() ? null : state;
	}
}
