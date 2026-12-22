package net.blockflight.client.session;

import net.blockflight.block.SignalLoss;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What the blocks of the client's world do to the video signal ({@link SignalLoss}). Client thread only. */
public final class SignalBlocks {
	private static final SignalLoss LOSS = new SignalLoss();

	private SignalBlocks() {
	}

	/** The server's water rule: signal the 400 mW VTX loses per block of water (0..100 %). */
	public static void setWaterLossPercent(int percent) {
		LOSS.setWaterLossPercent(percent);
	}

	public static int waterLossPercent() {
		return LOSS.waterLossPercent();
	}

	/** Back to the default water rule (left a server, or the server doesn't send one). */
	public static void resetRules() {
		setWaterLossPercent(RfMaterial.DEFAULT_WATER_LOSS_PERCENT);
	}

	/** Forget the known blocks (tags may have changed since: a new world, a reload). */
	public static void clearCache() {
		LOSS.clear();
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
			return state.isAir() ? 0 : LOSS.loss(state, vtx);
		};
	}

	/** Signal {@code vtx} loses per block of path through this block (for tests and debugging). */
	public static double loss(BlockState state, Vtx vtx) {
		return LOSS.loss(state, vtx);
	}
}
