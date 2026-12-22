package net.blockflight.client.session;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.blockflight.block.RfBlocks;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * What each block does to the video signal: its material ({@link RfMaterial}) times how much of the block it fills
 * (a slab half, a door a fifth, a flower nothing), plus the water in it, which costs what the server's rule says.
 * See {@link RfBlocks} for how blocks are told apart. Cached per block state; client thread only.
 */
public final class SignalBlocks {
	/** Loss per block for the 400 mW VTX: the non-metal part (better VTXs lose less) and the metal part. */
	private record Rf(double dielectric, double conductor) {
	}

	private static final Rf NOTHING = new Rf(0, 0);
	private static final Reference2ObjectOpenHashMap<BlockState, Rf> CACHE = new Reference2ObjectOpenHashMap<>();
	private static int waterLossPercent = RfMaterial.DEFAULT_WATER_LOSS_PERCENT;

	private SignalBlocks() {
	}

	/** The server's water rule: signal the 400 mW VTX loses per block of water (0..100 %). */
	public static void setWaterLossPercent(int percent) {
		int p = Math.max(0, Math.min(100, percent));
		if (p != waterLossPercent) {
			waterLossPercent = p;
			CACHE.clear();
		}
	}

	public static int waterLossPercent() {
		return waterLossPercent;
	}

	/** Back to the default water rule (left a server, or the server doesn't send one). */
	public static void resetRules() {
		setWaterLossPercent(RfMaterial.DEFAULT_WATER_LOSS_PERCENT);
	}

	/** Forget the cached blocks (tags may have changed since: a new world, a reload). */
	public static void clearCache() {
		CACHE.clear();
	}

	/** The world as the signal sees it. Below the bottom of the world counts as stone, so no path sneaks under it. */
	public static SignalPaths.Field field(Level level) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int minY = level.getMinY();
		return (x, y, z, vtx) -> {
			if (y < minY) {
				return vtx.blockLoss(RfMaterial.STONE.loss, 0);
			}
			BlockState state = level.getBlockState(pos.set(x, y, z));
			if (state.isAir()) {
				return 0;
			}
			Rf rf = rf(state);
			return rf == NOTHING ? 0 : vtx.blockLoss(rf.dielectric, rf.conductor);
		};
	}

	/** Signal {@code vtx} loses per block of path through this block (for tests and debugging). */
	public static double loss(BlockState state, Vtx vtx) {
		Rf rf = rf(state);
		return vtx.blockLoss(rf.dielectric, rf.conductor);
	}

	private static Rf rf(BlockState state) {
		Rf rf = CACHE.get(state);
		if (rf == null) {
			rf = compute(state);
			CACHE.put(state, rf);
		}
		return rf;
	}

	private static Rf compute(BlockState state) {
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
