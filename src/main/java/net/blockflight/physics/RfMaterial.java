package net.blockflight.physics;

/**
 * What a block is made of, as far as the video link is concerned: how much of a 400 mW 5.8 GHz VTX's signal one full
 * block of it takes ({@link #loss}). A better VTX loses less ({@link Vtx#wallLoss}), except to metal: a conductor
 * reflects the signal whatever the transmitter, so a one-block metal shell is a Faraday cage for every VTX. Water's
 * loss is a server rule, not a constant here.
 */
public enum RfMaterial {
	NONE(0, false),
	/** Glass, panes, ice: hardly anything. */
	GLASS(0.004, false),
	/** Leaves, plants, wool, snow, hay, sponge, moss. */
	PLANT(0.005, false),
	/** Logs, planks and other wooden things. */
	WOOD(0.015, false),
	/** Dirt, grass blocks, sand, gravel, clay, mud. */
	SOIL(0.025, false),
	/** Stone, ores, bricks, concrete, terracotta, obsidian, and anything solid we don't recognise. */
	STONE(0.035, false),
	/** Iron, gold, copper, netherite and other metal blocks: nothing gets through. */
	METAL(1.0, true);

	/** The default server rule for water: two blocks of water and a 400 mW VTX has no picture left (5.8 GHz dies in ~30 cm). */
	public static final int DEFAULT_WATER_LOSS_PERCENT = 50;

	/** Signal a 400 mW VTX loses per block of path through a full block of this (0..1). */
	public final double loss;
	/** Blocks every VTX the same: frequency and power don't help against a conductor. */
	public final boolean conductor;

	RfMaterial(double loss, boolean conductor) {
		this.loss = loss;
		this.conductor = conductor;
	}
}
