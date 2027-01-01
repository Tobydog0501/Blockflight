package net.blockflight.block;

import net.blockflight.block.entity.RadarLinkedBlockEntity;
import net.blockflight.item.RadarLink;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** A block that listens to the Drone Radar its item was linked to (the Radar Screen, the Drone Alarm and the Drone Interceptor). */
public abstract class RadarLinkedBlock extends ItemUseBlock implements EntityBlock {
	protected RadarLinkedBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof RadarLinkedBlockEntity linked) {
			linked.setLink(ItemData.get(stack, ModComponents.LINKED_RADAR));
		}
	}

	/** A map in the hand gets linked to the radar this one listens to. */
	@Override
	protected boolean useItem(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
		if (!stack.is(ModItems.RADAR_MAP)) {
			return false;
		}
		if (!level.isClientSide()) {
			RadarLink.link(stack, level, pos, player, level.getBlockEntity(pos) instanceof RadarLinkedBlockEntity linked ? linked.link() : null);
		}
		return true;
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : (l, pos, s, be) -> {
			if (be instanceof RadarLinkedBlockEntity linked) {
				linked.serverTick((ServerLevel) l, pos, s);
			}
		};
	}
}
