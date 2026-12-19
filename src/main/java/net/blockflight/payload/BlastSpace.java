package net.blockflight.payload;

/**
 * The world as an HE blast ({@link HighExplosive}) or an AP charge ({@link ApJet}) sees it. The server reads it from the
 * level; tests build their own.
 */
public interface BlastSpace {
	/** Nothing here stops a blast ray, a jet or a fragment: air, plants, torches... */
	boolean open(int x, int y, int z);

	/**
	 * The block's blast resistance: {@link Float#NaN} where there's no block at all (air), infinity if nothing can break
	 * it (bedrock, barriers).
	 */
	float resistance(int x, int y, int z);
}
