package net.blockflight.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if <1.21.11 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.11 {
import net.minecraft.world.item.ItemUseAnimation;
//?} else {
/*import net.minecraft.world.item.UseAnim;
*///?}
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}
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
	//? if >=1.21.11 {
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
	//?} else {
	/*public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
	*///?}
		player.startUsingItem(hand);
		//? if >=1.21.11 {
		return InteractionResult.CONSUME;
		//?} else {
		/*return InteractionResultHolder.consume(player.getItemInHand(hand));
		*///?}
	}

	//? if <1.21.11 {
	/*// Mended with redstone dust in an anvil (newer versions: the repairable component).
	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
		return repair.is(net.minecraft.world.item.Items.REDSTONE);
	}

	*///?}
	@Override
	//? if >=1.21 {
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
	//?} else {
	/*public int getUseDuration(ItemStack stack) {
	*///?}
		return 72000;
	}

	@Override
	//? if >=1.21.11 {
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.BOW;
	//?} else {
	/*public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.BOW;
	*///?}
	}

	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
		if (!(level instanceof ServerLevel)) {
			return;
		}
		//? if >=1.21 {
		int used = getUseDuration(stack, entity) - remaining;
		//?} else {
		/*int used = getUseDuration(stack) - remaining;
		*///?}
		if (used % 20 == 0) {
			level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8F, 1.8F);
		}
		if (used > 0 && used % TICKS_PER_DAMAGE == 0) {
			EquipmentSlot slot = entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			//? if >=1.20.5 {
			stack.hurtAndBreak(1, entity, slot);
			//?} else {
			/*stack.hurtAndBreak(1, entity, e -> e.broadcastBreakEvent(slot));
			*///?}
		}
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		builder.accept(Component.translatable("tooltip.blockflight.handheld_jammer").withStyle(ChatFormatting.GRAY));
	}
}
