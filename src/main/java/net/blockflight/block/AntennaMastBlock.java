package net.blockflight.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Antenna Mast: a second antenna for the goggles of whoever links their radio to it ({@link net.blockflight.item.RadioItem}), as long as they stay near it. The
 * video then comes in over whichever of the two gets it better: from a hilltop or a roof it still sees a drone that the pilot behind the hill or in the house
 * doesn't.
 */
public class AntennaMastBlock extends Block {
	/** How many blocks from the mast the pilot can be. */
	public static final int REACH = 32;
	private static final VoxelShape SHAPE = Shapes.or(Block.box(2, 0, 2, 14, 2, 14), Block.box(6, 2, 6, 10, 12, 10), Block.box(2, 12, 6, 14, 16, 10));

	public AntennaMastBlock(Properties properties) {
		super(properties);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** Where the antennas of a mast at {@code pos} are. */
	public static Vec3 antenna(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY() + 0.94, pos.getZ() + 0.5);
	}
}
