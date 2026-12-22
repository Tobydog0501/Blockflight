package net.blockflight.block;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.Vtx;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * What each block does to a 5.8 GHz signal, the drones' video or a jammer's noise: its material ({@link RfMaterial}) times
 * how much of the block it fills (a slab half, a door a fifth, a flower nothing), plus the water in it, which costs what
 * the server's rule says. See {@link RfBlocks} for how blocks are told apart. Remembers each block state, so every thread
 * needs its own.
 */
public final class SignalLoss {
	/** Loss per block for the 400 mW VTX: the non-metal part (better VTXs lose less) and the metal part. */
	private record Rf(double dielectric, double conductor) {
	}

	private static final Rf NOTHING = new Rf(0, 0);
	private final Reference2ObjectOpenHashMap<BlockState, Rf> cache = new Reference2ObjectOpenHashMap<>();
	private int waterLossPercent = RfMaterial.DEFAULT_WATER_LOSS_PERCENT;

	/** The server's water rule: signal the 400 mW VTX loses per block of water (0..100 %). */
	public void setWaterLossPercent(int percent) {
		int p = Math.max(0, Math.min(100, percent));
		if (p != waterLossPercent) {
			waterLossPercent = p;
			cache.clear();
		}
	}

	public int waterLossPercent() {
		return waterLossPercent;
	}

	/** Forget the known blocks (tags may have changed since: a new world, a reload). */
	public void clear() {
		cache.clear();
	}

	/** Signal {@code vtx} loses per block of path through this block. */
	public double loss(BlockState state, Vtx vtx) {
		Rf rf = cache.get(state);
		if (rf == null) {
			rf = compute(state);
			cache.put(state, rf);
		}
		return rf == NOTHING ? 0 : vtx.blockLoss(rf.dielectric, rf.conductor);
	}

	private Rf compute(BlockState state) {
		double fill = RfBlocks.fill(state);
		RfMaterial m = fill > 0 ? RfBlocks.material(state) : RfMaterial.NONE;
		double dielectric = m.conductor ? 0 : m.loss * fill;
		double conductor = m.conductor ? m.loss * fill : 0;
		FluidState fluid = state.getFluidState();
		if (!fluid.isEmpty()) {
			if (fluid.is(FluidTags.WATER)) {
				dielectric += waterLossPercent / 100.0 * (1 - fill);
			} else if (fluid.is(FluidTags.LAVA)) {
				dielectric += RfMaterial.STONE.loss * (1 - fill);
			}
		}
		return dielectric == 0 && conductor == 0 ? NOTHING : new Rf(dielectric, conductor);
	}
}
