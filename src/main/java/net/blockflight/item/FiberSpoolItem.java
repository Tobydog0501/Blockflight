package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}

/** A spool of glass fiber for a drone. How much is left stays with it when it's taken off; the bar shows it. */
public class FiberSpoolItem extends HintItem {
	public FiberSpoolItem(Properties properties) {
		super(properties, "tooltip.blockflight.fiber_spool");
	}

	/** How much fiber is on it, 0..1 of a new one. */
	public static float left(ItemStack stack) {
		return ItemData.getOrDefault(stack, ModComponents.FIBER_LEFT, 1F);
	}

	public static ItemStack stack(float left) {
		ItemStack stack = new ItemStack(ModItems.FIBER_SPOOL);
		if (left < 1F) {
			ItemData.set(stack, ModComponents.FIBER_LEFT, left);
		}
		return stack;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return left(stack) < 1F;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(13F * left(stack));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return Mth.hsvToRgb(left(stack) / 3F, 1F, 1F);
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		super.appendHoverText(stack, context, display, builder, flag);
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		Consumer<Component> builder = lines::add;
	*///?}
		if (left(stack) < 1F) {
			builder.accept(Component.translatable("tooltip.blockflight.fiber_left", Mth.ceil(left(stack) * 100)).withStyle(ChatFormatting.YELLOW));
		}
	}
}
