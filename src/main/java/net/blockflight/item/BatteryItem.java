package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}

/**
 * A LiPo pack for one frame size. Right-click a drone of that size to put it in (or swap it for the drone's pack);
 * craft it with redstone dust to recharge it. The bar shows its charge.
 */
public class BatteryItem extends Item {
	private final Frame frame;

	public BatteryItem(Properties properties, Frame frame) {
		super(properties);
		this.frame = frame;
	}

	/** The frame size it fits. */
	public Frame frame() {
		return frame;
	}

	public static float charge(ItemStack stack) {
		return ItemData.getOrDefault(stack, ModComponents.BATTERY_CHARGE, 1F);
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return charge(stack) < 1F;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(13F * charge(stack));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		// Red when flat, through yellow, to green when full.
		return Mth.hsvToRgb(charge(stack) / 3F, 1F, 1F);
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		int percent = Math.round(charge(stack) * 100);
		builder.accept(Component.translatable("tooltip.blockflight.battery.charge", percent)
			.withStyle(percent > 50 ? ChatFormatting.GREEN : percent > 20 ? ChatFormatting.YELLOW : ChatFormatting.RED));
		builder.accept(Component.translatable("tooltip.blockflight.battery.fits", frame.packName(), frame.label).withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("tooltip.blockflight.battery").withStyle(ChatFormatting.GRAY));
	}
}
