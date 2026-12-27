package net.blockflight.block;

import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroppedWarheadEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Anti-Drone Net: a sheet of netting in the middle of the block, upright or level. Only drones and the warheads they drop hit it, and it holds the drones
 * ({@link net.blockflight.entity.LevelCollider#holds}); people, animals, arrows and bullets go through as if it weren't there. To everything that asks for its
 * shape without saying for whom, it's there: that's how the drones' physics ask.
 */
public class DroneNetBlock extends Block {
	/** Which way the sheet faces: y = it lies flat, a roof. */
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
	private static final VoxelShape FACING_X = Block.box(7.5, 0, 0, 8.5, 16, 16);
	private static final VoxelShape FACING_Y = Block.box(0, 7.5, 0, 16, 8.5, 16);
	private static final VoxelShape FACING_Z = Block.box(0, 0, 7.5, 16, 16, 8.5);
	/** How thick that is, in blocks. */
	public static final double THICKNESS = 1 / 16.0;

	public DroneNetBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(AXIS)) {
			case X -> FACING_X;
			case Y -> FACING_Y;
			case Z -> FACING_Z;
		};
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		Entity who = context instanceof EntityCollisionContext c ? c.getEntity() : null;
		return who == null || who instanceof DroneEntity || who instanceof DroppedWarheadEntity ? getShape(state, level, pos, context) : Shapes.empty();
	}

	/** Into the same sheet as the net it's placed against. Otherwise it faces the player, or lies flat if they look up or down. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState beside = context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
		boolean goesOn = beside.is(this) && !context.isSecondaryUseActive();
		return defaultBlockState().setValue(AXIS, goesOn ? beside.getValue(AXIS) : context.getNearestLookingDirection().getAxis());
	}

	/** Which neighbour in the same sheet a click on it was nearest to. at: where, from the middle of the block. */
	public static Direction nearestSide(BlockState state, Vec3 at) {
		Direction.Axis best = null;
		for (Direction.Axis axis : Direction.Axis.values()) {
			if (axis != state.getValue(AXIS) && (best == null || Math.abs(at.get(axis)) > Math.abs(at.get(best)))) best = axis;
		}
		return Direction.fromAxisAndDirection(best, at.get(best) < 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
		return switch (state.getValue(AXIS)) {
			case X -> state.setValue(AXIS, quarter ? Direction.Axis.Z : Direction.Axis.X);
			case Z -> state.setValue(AXIS, quarter ? Direction.Axis.X : Direction.Axis.Z);
			case Y -> state;
		};
	}
}
