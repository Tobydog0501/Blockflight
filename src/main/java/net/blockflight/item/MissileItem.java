package net.blockflight.item;

import net.blockflight.Blockflight;
import net.blockflight.block.InterceptorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Interceptor Missile: right-click a Drone Interceptor to load it. */
public class MissileItem extends HintItem {
	public MissileItem(Properties properties) {
		super(properties, "tooltip.blockflight.interceptor_missile");
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (!(level.getBlockState(pos).getBlock() instanceof InterceptorBlock)) {
			return super.useOn(context);
		}
		if (!level.isClientSide()) {
			Player player = context.getPlayer();
			boolean loaded = InterceptorBlock.load(level, pos);
			if (loaded && (player == null || !player.getAbilities().instabuild)) {
				context.getItemInHand().shrink(1);
			}
			if (player != null) {
				Blockflight.overlay(player, loaded
					? Component.translatable("message.blockflight.interceptor_loaded", level.getBlockState(pos).getValue(InterceptorBlock.MISSILES), InterceptorBlock.TUBES)
					: Component.translatable("message.blockflight.interceptor_full"));
			}
		}
		return InteractionResult.SUCCESS;
	}
}
