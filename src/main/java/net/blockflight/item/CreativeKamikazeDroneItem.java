package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.physics.KamikazePayload;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}
import net.minecraft.world.level.Level;

/**
 * The creative-only kamikaze: a fixed 1.2 kg payload whose blast power (1..500) is set by right-clicking the item in the
 * air, which opens a slider and a number box. Placed on a block like any drone.
 */
public class CreativeKamikazeDroneItem extends DroneItem {
	/** Set by the client entrypoint: opens the blast power screen for the item in this hand. */
	public static Consumer<InteractionHand> openBlastPowerScreen = hand -> {
	};

	public CreativeKamikazeDroneItem(Properties properties) {
		super(properties, () -> ModEntities.CREATIVE_KAMIKAZE_DRONE);
	}

	/** The blast power stored on a stack. */
	public static int blastPower(ItemStack stack) {
		return KamikazePayload.clamp(ItemData.getOrDefault(stack, ModComponents.KAMIKAZE_PAYLOAD, KamikazePayload.CREATIVE_DEFAULT_POWER),
			KamikazePayload.CREATIVE_MAX_POWER);
	}

	@Override
	//? if >=1.21.11 {
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
	//?} else {
	/*public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
	*///?}
		if (level.isClientSide()) {
			openBlastPowerScreen.accept(hand);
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
		builder.accept(Component.translatable("tooltip.blockflight.creative_kamikaze_drone.payload",
			(int) KamikazePayload.CREATIVE_PAYLOAD_GRAMS, blastPower(stack)).withStyle(ChatFormatting.RED));
		builder.accept(Component.translatable("tooltip.blockflight.kamikaze_drone").withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("tooltip.blockflight.creative_kamikaze_drone.set_power").withStyle(ChatFormatting.GRAY));
		appendWear(stack, builder);
	}

	/** Server: the player set the blast power of the Creative Kamikaze Drone in their hand. Anything else is ignored. */
	public static void setBlastPower(ServerPlayer player, InteractionHand hand, int power) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(ModItems.CREATIVE_KAMIKAZE_DRONE)) {
			return;
		}
		int p = KamikazePayload.clamp(power, KamikazePayload.CREATIVE_MAX_POWER);
		ItemData.set(stack, ModComponents.KAMIKAZE_PAYLOAD, p);
		Blockflight.overlay(player, Component.translatable("message.blockflight.blast_power_set", p));
	}
}
