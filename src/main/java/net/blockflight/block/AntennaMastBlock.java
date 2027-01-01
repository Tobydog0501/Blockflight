package net.blockflight.block;

import net.blockflight.Blockflight;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Antenna Mast: a second antenna for the goggles of whoever links their radio to it ({@link net.blockflight.item.RadioItem}), as long as they stay near it. The
 * video then comes in over whichever of the two gets it better: from a hilltop or a roof it still sees a drone that the pilot behind the hill or in the house
 * doesn't. Their radio sends from it too: a {@link net.blockflight.server.DirectionFinder Direction Finder} leads to the mast, not to them.
 */
public class AntennaMastBlock extends ItemUseBlock {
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

	/** A radio in the hand gets linked to it. */
	@Override
	protected boolean useItem(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
		if (!stack.is(ModItems.RADIO)) {
			return false;
		}
		if (!level.isClientSide()) {
			ItemData.set(stack, ModComponents.LINKED_ANTENNA, GlobalPos.of(level.dimension(), pos.immutable()));
			Blockflight.overlay(player, Component.translatable("message.blockflight.mast_linked", REACH));
			level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
		}
		return true;
	}

	/** The antennas of the mast this radio is linked to, or null: none linked, too far from its pilot's eye, in another dimension, or gone. */
	public static @Nullable Vec3 linked(Level level, @Nullable ItemStack radio, Vec3 eye) {
		GlobalPos mast = radio != null ? ItemData.get(radio, ModComponents.LINKED_ANTENNA) : null;
		if (mast == null || !mast.dimension().equals(level.dimension())) return null;
		Vec3 at = antenna(mast.pos());
		return at.distanceTo(eye) <= REACH && level.isLoaded(mast.pos()) && level.getBlockState(mast.pos()).is(ModBlocks.ANTENNA_MAST) ? at : null;
	}

	/** Where the antennas of a mast at {@code pos} are. */
	public static Vec3 antenna(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY() + 0.94, pos.getZ() + 0.5);
	}
}
