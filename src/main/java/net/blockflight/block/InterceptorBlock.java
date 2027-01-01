package net.blockflight.block;

import net.blockflight.Blockflight;
import net.blockflight.block.entity.InterceptorBlockEntity;
import net.blockflight.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
//? if >=1.21.11 {
import net.minecraft.util.RandomSource;
//?}
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
//? if >=1.21.11 {
import net.minecraft.world.level.ScheduledTickAccess;
//?}
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
//? if <1.21.11 {
/*import net.minecraft.world.level.block.state.properties.DirectionProperty;
*///?}
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
//? if >=1.21.11 {
import net.minecraft.world.level.redstone.Orientation;
//?}
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Drone Interceptor: a box of four tubes on a stand, two blocks high. Linked to a Drone Radar and switched on by redstone, it shoots
 * down the enemies its radar tracks ({@link InterceptorBlockEntity}), a missile for each.
 *
 * <p>The lower half has the block entity. Both halves have the same state otherwise (each copies what changes in the other, as a
 * door's do): how many missiles are loaded, which the upper one shows, and whether it's switched on.
 */
public class InterceptorBlock extends RadarLinkedBlock implements WorldlyContainerHolder {
	/** How many missiles fit in it. */
	public static final int TUBES = 4;
	//? if >=1.21.11 {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	//?} else {
	/*public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
	*///?}
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
	public static final IntegerProperty MISSILES = IntegerProperty.create("missiles", 0, TUBES);
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	private static final VoxelShape STAND = Shapes.or(Block.box(1, 0, 1, 15, 3, 15), Block.box(4, 3, 4, 12, 16, 12));
	/** The tubes, facing north or south, and east or west. */
	private static final VoxelShape BOX_Z = Block.box(2, 0, 0, 14, 16, 16);
	private static final VoxelShape BOX_X = Block.box(0, 0, 2, 16, 16, 14);

	public InterceptorBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(MISSILES, 0)
			.setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, HALF, MISSILES, POWERED);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.getValue(HALF) == DoubleBlockHalf.LOWER) return STAND;
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? BOX_Z : BOX_X;
	}

	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	public BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	// ------------------------------------------------------------------ two halves

	private static BlockPos otherHalf(BlockPos pos, BlockState state) {
		return state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
	}

	/** Facing the way whoever places it looks. It needs room for its upper half. */
	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		Level level = context.getLevel();
		//? if >=1.21.11 {
		int top = level.getMaxY();
		//?} else {
		/*int top = level.getMaxBuildHeight() - 1;
		*///?}
		if (pos.getY() >= top || !level.getBlockState(pos.above()).canBeReplaced(context)) {
			return null;
		}
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection())
			.setValue(POWERED, level.hasNeighborSignal(pos) || level.hasNeighborSignal(pos.above()));
	}

	/** Whoever places it gets the kills. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (placer instanceof Player player && level.getBlockEntity(pos) instanceof InterceptorBlockEntity interceptor) {
			interceptor.setOwner(player.getUUID());
		}
		level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return state.getValue(HALF) == DoubleBlockHalf.LOWER || level.getBlockState(pos.below()).is(this);
	}

	/** One half follows the other, and goes when that goes. */
	@Override
	//? if >=1.21.11 {
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos neighborPos,
		BlockState neighbor, RandomSource random) {
	//?} else {
	/*public BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
	*///?}
		if (!neighborPos.equals(otherHalf(pos, state))) {
			return state;
		}
		DoubleBlockHalf half = state.getValue(HALF);
		return neighbor.is(this) && neighbor.getValue(HALF) != half ? neighbor.setValue(HALF, half) : Blocks.AIR.defaultBlockState();
	}

	/** Breaking the upper half breaks the lower one, which drops the item. It must not where breaking the lower one itself wouldn't. */
	@Override
	//? if >=1.20.5 {
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
	//?} else {
	/*public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
	*///?}
		if (!level.isClientSide() && state.getValue(HALF) == DoubleBlockHalf.UPPER && (player.isCreative() || !player.hasCorrectToolForDrops(state))) {
			BlockPos below = pos.below();
			BlockState lower = level.getBlockState(below);
			if (lower.is(this) && lower.getValue(HALF) == DoubleBlockHalf.LOWER) {
				level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
				level.levelEvent(player, 2001, below, Block.getId(lower)); // the cracking noise and bits of it
			}
		}
		//? if >=1.20.5 {
		return super.playerWillDestroy(level, pos, state, player);
		//?} else {
		/*super.playerWillDestroy(level, pos, state, player);
		*///?}
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new InterceptorBlockEntity(pos, state) : null;
	}

	/** Redstone at either half switches it on. */
	@Override
	//? if >=1.21.11 {
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
	//?} else {
	/*public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean movedByPiston) {
	*///?}
		if (level.isClientSide()) {
			return;
		}
		boolean powered = level.hasNeighborSignal(pos) || level.hasNeighborSignal(otherHalf(pos, state));
		if (powered != state.getValue(POWERED)) {
			level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
		}
	}

	// ------------------------------------------------------------------ missiles

	/** How many are loaded, as either half says. */
	public static void setMissiles(LevelAccessor level, BlockPos pos, BlockState state, int missiles) {
		level.setBlock(pos, state.setValue(MISSILES, missiles), Block.UPDATE_CLIENTS);
	}

	/** Puts a missile into an empty tube of the interceptor that either half of is at {@code pos}. False if there's none. */
	public static boolean load(LevelAccessor level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof InterceptorBlock) || state.getValue(MISSILES) >= TUBES) {
			return false;
		}
		setMissiles(level, pos, state, state.getValue(MISSILES) + 1);
		level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5F, 1.5F);
		return true;
	}

	/** A missile in the hand goes into an empty tube, and a map gets linked to its radar. */
	@Override
	protected boolean useItem(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
		if (!stack.is(ModItems.INTERCEPTOR_MISSILE)) {
			return super.useItem(stack, level, state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below(), state, player);
		}
		if (!level.isClientSide()) {
			boolean loaded = load(level, pos);
			if (loaded && !player.getAbilities().instabuild) {
				stack.shrink(1);
			}
			Blockflight.overlay(player, loaded
				? Component.translatable("message.blockflight.interceptor_loaded", level.getBlockState(pos).getValue(MISSILES), TUBES)
				: Component.translatable("message.blockflight.interceptor_full"));
		}
		return true;
	}

	/** An empty hand takes one out. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		// Minecraft asks this with something in the hand too, before that's used: a missile to load or a map to link (in either hand), or a block to place here.
		ItemStack other = player.getOffhandItem();
		if (!player.getMainHandItem().isEmpty() || other.is(ModItems.INTERCEPTOR_MISSILE) || other.is(ModItems.RADAR_MAP)) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide()) {
			int missiles = state.getValue(MISSILES);
			if (missiles == 0) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.interceptor_empty"));
				return InteractionResult.SUCCESS;
			}
			setMissiles(level, pos, state, missiles - 1);
			ItemStack missile = new ItemStack(ModItems.INTERCEPTOR_MISSILE);
			if (!player.getInventory().add(missile)) {
				popResource(level, pos, missile);
			}
			Blockflight.overlay(player, Component.translatable("message.blockflight.interceptor_loaded", missiles - 1, TUBES));
			level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5F, 1.2F);
		}
		return InteractionResult.SUCCESS;
	}

	/** Broken: what's loaded falls out, whatever broke it, as from a dispenser. */
	public static void dropMissiles(Level level, BlockPos pos, BlockState state) {
		if (!level.isClientSide() && state.getValue(HALF) == DoubleBlockHalf.LOWER && state.getValue(MISSILES) > 0) {
			Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(ModItems.INTERCEPTOR_MISSILE, state.getValue(MISSILES)));
		}
	}

	//? if <1.21.11 {
	/*// Newer versions ask the block entity (preRemoveSideEffects).
	@Override
	public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (!newState.is(this)) dropMissiles(level, pos, state);
		super.onRemove(state, level, pos, newState, movedByPiston);
	}
	*///?}

	/** What hoppers and droppers find here: a slot that takes a missile while a tube is empty. Nothing can be pulled out. */
	@Override
	public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
		return new Intake(level, pos, state.getValue(MISSILES) < TUBES);
	}

	/** Made anew for each item, like a composter's: what's put into it goes straight into a tube. */
	private static final class Intake extends SimpleContainer implements WorldlyContainer {
		private final LevelAccessor level;
		private final BlockPos pos;
		private boolean free;

		private Intake(LevelAccessor level, BlockPos pos, boolean free) {
			super(1);
			this.level = level;
			this.pos = pos;
			this.free = free;
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public int[] getSlotsForFace(Direction side) {
			return new int[] {0};
		}

		@Override
		public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
			return free && stack.is(ModItems.INTERCEPTOR_MISSILE);
		}

		@Override
		public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
			return false;
		}

		@Override
		public void setChanged() {
			if (!getItem(0).isEmpty()) {
				free = false;
				load(level, pos);
				removeItemNoUpdate(0);
			}
		}
	}
}
