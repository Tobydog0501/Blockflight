package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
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
import org.jspecify.annotations.Nullable;

/**
 * An HE, thermal or AP warhead, crafted with 1 to 8 TNT ({@link ModComponents#TNT}). Right-click a 5", 7" or 10"
 * drone to mount it (a kamikaze), or load it into the drone's dropper.
 */
public class WarheadItem extends Item {
	private final WarheadType type;

	public WarheadItem(Properties properties, WarheadType type) {
		super(properties);
		this.type = type;
	}

	public WarheadType type() {
		return type;
	}

	/** The warhead an item stands for (a warhead or a Creative Warhead), or null. */
	public static @Nullable Warhead of(ItemStack stack) {
		if (stack.getItem() instanceof WarheadItem w) {
			return Warhead.of(w.type, ItemData.getOrDefault(stack, ModComponents.TNT, Warhead.MIN_TNT));
		}
		if (stack.getItem() instanceof CreativeWarheadItem) {
			return CreativeWarheadItem.warhead(stack);
		}
		return null;
	}

	/** One item for a warhead: the type's warhead with its TNT, or a Creative Warhead with its setting. */
	public static ItemStack stack(Warhead warhead) {
		if (warhead.isCreative()) {
			ItemStack s = new ItemStack(ModItems.CREATIVE_WARHEAD);
			ItemData.set(s, ModComponents.WARHEAD, warhead);
			return s;
		}
		// Always with its TNT, like the crafted ones, so they stack.
		ItemStack s = new ItemStack(ModItems.warhead(warhead.type()));
		ItemData.set(s, ModComponents.TNT, warhead.tnt());
		return s;
	}

	/** "HE warhead, 3 TNT (900 g, blast 6)". */
	public static Component describe(Warhead w) {
		Component name = Component.translatable("warhead.blockflight." + w.type().id);
		if (w.isCreative()) {
			return Component.translatable("tooltip.blockflight.warhead.creative_describe", name, Math.round(w.grams()), w.power());
		}
		return Component.translatable("tooltip.blockflight.warhead.describe", name, w.tnt(), Math.round(w.grams()), w.power());
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		Warhead w = of(stack);
		builder.accept(Component.translatable("tooltip.blockflight.warhead.stats", w.tnt(), Math.round(w.grams()), w.power())
			.withStyle(ChatFormatting.RED));
		builder.accept(Component.translatable("tooltip.blockflight.warhead." + type.id).withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("tooltip.blockflight.warhead.use").withStyle(ChatFormatting.DARK_GRAY));
	}
}
