package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if <1.21.11 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}
import net.minecraft.world.level.Level;

/**
 * Creative-only (no recipe): a warhead of any type with a blast power from 1 to 500, set by right-clicking it in the
 * air (a type selector, a slider and a number box). It always weighs {@link Warhead#CREATIVE_GRAMS} and fits any drone
 * that carries payloads, whatever the weight limit.
 */
public class CreativeWarheadItem extends Item {
	/** Set by the client entrypoint: opens the warhead screen for the item in this hand. */
	public static Consumer<InteractionHand> openScreen = hand -> {
	};

	public CreativeWarheadItem(Properties properties) {
		super(properties);
	}

	/** The setting stored on a stack (HE, power 10 if it has none). */
	public static Warhead warhead(ItemStack stack) {
		Warhead w = ItemData.get(stack, ModComponents.WARHEAD);
		return w != null && w.isCreative() ? w : Warhead.creative(WarheadType.HE, Warhead.CREATIVE_DEFAULT_POWER);
	}

	@Override
	//? if >=1.21.11 {
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
	//?} else {
	/*public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
	*///?}
		if (level.isClientSide()) {
			openScreen.accept(hand);
		}
		//? if >=1.21.11 {
		return InteractionResult.SUCCESS;
		//?} else {
		/*return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
		*///?}
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		Warhead w = warhead(stack);
		builder.accept(WarheadItem.describe(w).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
		builder.accept(Component.translatable("tooltip.blockflight.warhead." + w.type().id).withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("tooltip.blockflight.creative_warhead.set").withStyle(ChatFormatting.GRAY));
	}

	/** Server: the player set the Creative Warhead in their hand. Anything else in that hand is left alone. */
	public static void set(ServerPlayer player, InteractionHand hand, WarheadType type, int power) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(ModItems.CREATIVE_WARHEAD)) {
			return;
		}
		Warhead w = Warhead.creative(type, power);
		ItemData.set(stack, ModComponents.WARHEAD, w);
		Blockflight.overlay(player, Component.translatable("message.blockflight.creative_warhead_set",
			Component.translatable("warhead.blockflight." + type.id), w.power()));
	}
}
