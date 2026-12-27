package net.blockflight.item;

import net.blockflight.block.DroneNetBlock;
import net.blockflight.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Anti-Drone Nets. A net is hard to hit at its thin edge, so a click anywhere on one adds the next to the same sheet, on the side that the click was nearest to, and
 * past the nets that are there already. Sneaking places it against the net, as with other blocks.
 */
public class DroneNetItem extends HintBlockItem {
	/** How many nets in a row a click carries on past. */
	private static final int PAST = 7;

	public DroneNetItem(Block block, Properties properties, String hint) {
		super(block, properties, hint);
	}

	@Override
	public @Nullable BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos clicked = context.getClickedPos().relative(context.getClickedFace().getOpposite());
		BlockState net = level.getBlockState(clicked);
		if (context.isSecondaryUseActive() || !net.is(ModBlocks.DRONE_NET)) {
			return context;
		}
		Direction side = DroneNetBlock.nearestSide(net, context.getClickLocation().subtract(Vec3.atCenterOf(clicked)));
		for (int i = 1; i <= PAST + 1; i++) {
			BlockPos next = clicked.relative(side, i);
			BlockState there = level.getBlockState(next);
			if (there == net) continue;
			return level.isInWorldBounds(next) && there.canBeReplaced(context) ? BlockPlaceContext.at(context, next, side) : null;
		}
		return null;
	}
}
