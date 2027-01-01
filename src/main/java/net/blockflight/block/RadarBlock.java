package net.blockflight.block;

import net.blockflight.Blockflight;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.item.RadarLink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Drone Radar. Tracks the drones flying above it (see {@link RadarBlockEntity}) and gives a full redstone signal while
 * one of them is an enemy. Those are the drones that belong neither to its owner nor to someone in their scoreboard team; with an
 * empty hand its owner can switch it to every drone, and back.
 */
public class RadarBlock extends ItemUseBlock implements EntityBlock {
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	private static final VoxelShape SHAPE = Shapes.or(
		Block.box(1, 0, 1, 15, 4, 15), Block.box(6, 4, 6, 10, 9, 10), Block.box(1, 9, 5, 15, 16, 11));

	public RadarBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** Whoever places it owns it: their drones and their team's are friends. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (placer instanceof Player player && level.getBlockEntity(pos) instanceof RadarBlockEntity radar) {
			radar.setOwner(player.getUUID());
		}
	}

	/** A map, a screen, an alarm or an interceptor in the hand gets linked to it. */
	@Override
	protected boolean useItem(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
		if (!RadarLink.links(stack)) {
			return false;
		}
		if (!level.isClientSide()) {
			RadarLink.link(stack, level, pos, player, GlobalPos.of(level.dimension(), pos.immutable()));
		}
		return true;
	}

	/** The switch: are the drones of its owner and their team friends, or is every drone an enemy? */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		// Minecraft asks this with something in the hand too, before that's used: it may be about to be linked or placed here.
		if (!player.getMainHandItem().isEmpty() || RadarLink.links(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof RadarBlockEntity radar) {
			if (!player.getUUID().equals(radar.owner())) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.radar_not_yours"));
			} else {
				radar.setEveryoneIsEnemy(!radar.everyoneIsEnemy());
				Blockflight.overlay(player, Component.translatable(
					radar.everyoneIsEnemy() ? "message.blockflight.radar_all_enemies" : "message.blockflight.radar_friends"));
				level.playSound(null, pos, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.4F, radar.everyoneIsEnemy() ? 0.55F : 0.5F);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isSignalSource(BlockState state) {
		return true;
	}

	@Override
	public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
		return state.getValue(POWERED) ? 15 : 0;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new RadarBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : (l, pos, s, be) -> {
			if (be instanceof RadarBlockEntity radar) {
				radar.serverTick((ServerLevel) l, pos, s);
			}
		};
	}
}
