package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Linking an item (the Portable Radar Map, a Radar Screen, a Drone Alarm, a Drone Interceptor) to a Drone Radar by right-clicking the radar. */
public final class RadarLink {
	private RadarLink() {
	}

	/** Whether right-clicking a radar with this links it. */
	public static boolean links(ItemStack stack) {
		return stack.getItem() instanceof RadarMapItem || stack.getItem() instanceof RadarLinkedBlockItem;
	}

	/** Links the item if a radar was clicked (not while sneaking, which places a block against it). Whether it was. */
	public static boolean tryLink(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (context.isSecondaryUseActive() || !level.getBlockState(pos).is(ModBlocks.DRONE_RADAR)) {
			return false;
		}
		if (!level.isClientSide()) {
			ItemData.set(context.getItemInHand(), ModComponents.LINKED_RADAR, GlobalPos.of(level.dimension(), pos.immutable()));
			if (context.getPlayer() != null) {
				Blockflight.overlay(context.getPlayer(), Component.translatable("message.blockflight.radar_linked", pos.getX(), pos.getY(), pos.getZ()));
			}
			level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
		}
		return true;
	}

	/** Which radar the item is linked to, or how to link it; then what it's for. */
	public static void describe(ItemStack stack, String hint, Consumer<Component> lines) {
		GlobalPos link = ItemData.get(stack, ModComponents.LINKED_RADAR);
		if (link != null) {
			BlockPos p = link.pos();
			lines.accept(Component.translatable("tooltip.blockflight.radar.linked", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.GREEN));
		} else {
			lines.accept(Component.translatable("tooltip.blockflight.radar.unlinked").withStyle(ChatFormatting.YELLOW));
		}
		lines.accept(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
	}
}
