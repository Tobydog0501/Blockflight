package net.blockflight.item;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import java.util.List;
*///?}
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/** A block that's linked to a Drone Radar before it's placed: a Radar Screen, a Drone Alarm or a Drone Interceptor. */
public class RadarLinkedBlockItem extends BlockItem {
	private final String hint;

	public RadarLinkedBlockItem(Block block, Properties properties, String hint) {
		super(block, properties);
		this.hint = hint;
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
		RadarLink.describe(stack, hint, builder);
	}
}
