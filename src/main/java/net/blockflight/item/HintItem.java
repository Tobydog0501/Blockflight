package net.blockflight.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}

/** A plain item with one line of "how to use it" in its tooltip (tooltip.blockflight.&lt;item&gt;). */
public class HintItem extends Item {
	private final String hint;

	public HintItem(Properties properties, String hint) {
		super(properties);
		this.hint = hint;
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		builder.accept(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
	}
}
