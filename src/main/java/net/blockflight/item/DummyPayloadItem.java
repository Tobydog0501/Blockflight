package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.payload.DummyPayload;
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

/** Dummy Payload: crafted with 1 to 8 sand ({@link ModComponents#DUMMY}). Right-click a 5", 7" or 10" drone to mount it in the warhead's place. */
public class DummyPayloadItem extends Item {
	public DummyPayloadItem(Properties properties) {
		super(properties);
	}

	/** How much sand is in it, or 0 if it's something else. */
	public static int sand(ItemStack stack) {
		return stack.getItem() instanceof DummyPayloadItem ? DummyPayload.clamp(ItemData.getOrDefault(stack, ModComponents.DUMMY, DummyPayload.MIN_SAND)) : 0;
	}

	public static ItemStack stack(int sand) {
		ItemStack s = new ItemStack(ModItems.DUMMY_PAYLOAD);
		ItemData.set(s, ModComponents.DUMMY, DummyPayload.clamp(sand)); // always there, like on the crafted ones, so they stack
		return s;
	}

	/** "Dummy payload (900 g)". */
	public static Component describe(int sand) {
		return Component.translatable("tooltip.blockflight.dummy_payload.describe", Math.round(DummyPayload.grams(sand)));
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		int sand = sand(stack);
		builder.accept(Component.translatable("tooltip.blockflight.dummy_payload.stats", sand, Math.round(DummyPayload.grams(sand))).withStyle(ChatFormatting.BLUE));
		builder.accept(Component.translatable("tooltip.blockflight.dummy_payload").withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("tooltip.blockflight.dummy_payload.use").withStyle(ChatFormatting.DARK_GRAY));
	}
}
