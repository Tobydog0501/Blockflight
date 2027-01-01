package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Linking an item (the Portable Radar Map, a Radar Screen, a Drone Alarm, a Drone Interceptor) to a Drone Radar by right-clicking the radar. A map also takes the link of a
 * screen, an alarm or an interceptor it's used on, for a radar that's out of reach.
 */
public final class RadarLink {
	private RadarLink() {
	}

	/** Whether right-clicking a radar with this links it. */
	public static boolean links(ItemStack stack) {
		return stack.getItem() instanceof RadarMapItem || stack.getItem() instanceof RadarLinkedBlockItem;
	}

	/**
	 * On the server: links the item to a radar, and tells the player. They clicked the block at {@code clicked}: the radar itself, or for a map also something that's linked to
	 * one ({@code radar} is null if it isn't).
	 */
	public static void link(ItemStack stack, Level level, BlockPos clicked, Player player, @Nullable GlobalPos radar) {
		if (radar == null) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.radar_no_link"));
			return;
		}
		ItemData.set(stack, ModComponents.LINKED_RADAR, radar);
		BlockPos p = radar.pos();
		Blockflight.overlay(player, Component.translatable("message.blockflight.radar_linked", p.getX(), p.getY(), p.getZ()));
		level.playSound(null, clicked, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
	}

	/** Which radar the item is linked to, or {@code unlinked}, how to link it; then what it's for. */
	public static void describe(ItemStack stack, String unlinked, String hint, Consumer<Component> lines) {
		GlobalPos link = ItemData.get(stack, ModComponents.LINKED_RADAR);
		if (link != null) {
			BlockPos p = link.pos();
			lines.accept(Component.translatable("tooltip.blockflight.radar.linked", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.GREEN));
		} else {
			lines.accept(Component.translatable(unlinked).withStyle(ChatFormatting.YELLOW));
		}
		lines.accept(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
	}
}
