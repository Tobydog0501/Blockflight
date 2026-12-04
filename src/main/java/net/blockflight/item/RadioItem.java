package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** The pilot's transmitter. Right-click a drone to link it. */
public class RadioItem extends Item {
	public RadioItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		if (stack.has(ModComponents.LINKED_DRONE)) {
			builder.accept(Component.translatable("tooltip.blockflight.radio.linked").withStyle(ChatFormatting.GREEN));
		} else {
			builder.accept(Component.translatable("tooltip.blockflight.radio.unlinked").withStyle(ChatFormatting.GRAY));
		}
	}
}
