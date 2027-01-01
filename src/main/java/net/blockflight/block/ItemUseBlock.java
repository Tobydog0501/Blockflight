package net.blockflight.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if >=1.20.5 && <1.21.2 {
/*import net.minecraft.world.ItemInteractionResult;
*///?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A block that something in the hand is used on: a map is linked to a radar, a radio to an antenna mast, a missile goes into an interceptor. The block does it and
 * not the item, because in adventure mode Minecraft asks no item what it does to a block.
 */
public abstract class ItemUseBlock extends Block {
	protected ItemUseBlock(Properties properties) {
		super(properties);
	}

	/**
	 * A player right-clicked it with {@code stack}, which may be empty, in either hand (not while sneaking: that places a block against it).
	 * Whether that was for this block; the client has to come to the same answer as the server.
	 */
	protected abstract boolean useItem(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player);

	//? if >=1.21.2 {
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return useItem(stack, level, pos, state, player) ? InteractionResult.SUCCESS : super.useItemOn(stack, state, level, pos, player, hand, hit);
	}
	//?} elif >=1.20.5 {
	/*@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return useItem(stack, level, pos, state, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide()) : super.useItemOn(stack, state, level, pos, player, hand, hit);
	}
	*///?} else {
	/*@Override
	public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (useItem(player.getItemInHand(hand), level, pos, state, player)) {
			return InteractionResult.sidedSuccess(level.isClientSide());
		}
		return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
	}

	// Newer versions have this one themselves.
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return InteractionResult.PASS;
	}
	*///?}
}
