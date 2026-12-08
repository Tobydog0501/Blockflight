package net.blockflight.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Anti-drone jammer you aim: while right-click is held it jams every drone in a cone in front of you (see
 * Jamming). Wears out with use; repair it with redstone in an anvil.
 */
public class HandheldJammerItem extends Item {
	/** Ticks of jamming per point of durability. */
	public static final int TICKS_PER_DAMAGE = 10;

	public HandheldJammerItem(Properties properties) {
		super(properties);
	}

	/** Whether this entity is jamming right now. */
	public static boolean isJamming(LivingEntity entity) {
		return entity.isUsingItem() && entity.getUseItem().getItem() instanceof HandheldJammerItem;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.BOW;
	}

	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
		if (!(level instanceof ServerLevel)) {
			return;
		}
		int used = getUseDuration(stack, entity) - remaining;
		if (used % 20 == 0) {
			level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8F, 1.8F);
		}
		if (used > 0 && used % TICKS_PER_DAMAGE == 0) {
			EquipmentSlot slot = entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(1, entity, slot);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(Component.translatable("tooltip.blockflight.handheld_jammer").withStyle(ChatFormatting.GRAY));
	}
}
