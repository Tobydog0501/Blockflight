package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}
import net.minecraft.world.item.context.UseOnContext;

/** Portable Radar Map: linked to a Drone Radar, it shows the radar's scope while it's held. */
public class RadarMapItem extends Item {
	public RadarMapItem(Properties properties) {
		super(properties);
	}

	/** The map the player reads: the one in the main hand, else the one in the other, else an empty stack. */
	public static ItemStack held(Player player) {
		ItemStack main = player.getMainHandItem();
		if (main.is(ModItems.RADAR_MAP)) return main;
		ItemStack off = player.getOffhandItem();
		return off.is(ModItems.RADAR_MAP) ? off : ItemStack.EMPTY;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		return RadarLink.tryLink(context) ? InteractionResult.SUCCESS : super.useOn(context);
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		RadarLink.describe(stack, "tooltip.blockflight.radar_map", builder);
	}
}
