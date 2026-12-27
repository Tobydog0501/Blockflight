package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.block.AntennaMastBlock;
import net.blockflight.entity.DroneEntity;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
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
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The pilot's transmitter. Right-click a drone to link it, and an Antenna Mast to have it as the goggles' second antenna. */
public class RadioItem extends Item {
	public RadioItem(Properties properties) {
		super(properties);
	}

	/** Links a radio to a drone, remembering whether it carries a payload. */
	public static void link(ItemStack radio, DroneEntity drone) {
		ItemData.set(radio, ModComponents.LINKED_DRONE, drone.getUUID());
		markArmed(radio, drone);
	}

	private static void markArmed(ItemStack radio, DroneEntity drone) {
		if (drone.hasPayload()) {
			ItemData.set(radio, ModComponents.LINKED_ARMED, Unit.INSTANCE);
		} else {
			ItemData.remove(radio, ModComponents.LINKED_ARMED);
		}
	}

	/** A payload was added to or taken off the drone: update the player's radios linked to it. */
	public static void payloadChanged(Player player, DroneEntity drone) {
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.is(ModItems.RADIO) && drone.getUUID().equals(ItemData.get(s, ModComponents.LINKED_DRONE))) {
				markArmed(s, drone);
			}
		}
	}

	/** Forgets a drone that no longer exists (e.g. a detonated kamikaze) on all of the player's radios. */
	public static void unlinkAll(Player player, java.util.UUID drone) {
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.is(ModItems.RADIO) && drone.equals(ItemData.get(s, ModComponents.LINKED_DRONE))) {
				ItemData.remove(s, ModComponents.LINKED_DRONE);
				ItemData.remove(s, ModComponents.LINKED_ARMED);
			}
		}
	}

	/** The radio a player flies with: the first linked one, else the first one. Same choice on server and client. */
	public static @Nullable ItemStack activeRadio(Player player) {
		var inv = player.getInventory();
		ItemStack any = null;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.is(ModItems.RADIO)) {
				if (ItemData.has(s, ModComponents.LINKED_DRONE)) return s;
				if (any == null) any = s;
			}
		}
		return any;
	}

	/** Links the radio to the Antenna Mast that was clicked. */
	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (!level.getBlockState(pos).is(ModBlocks.ANTENNA_MAST)) {
			return super.useOn(context);
		}
		if (!level.isClientSide()) {
			ItemData.set(context.getItemInHand(), ModComponents.LINKED_ANTENNA, GlobalPos.of(level.dimension(), pos.immutable()));
			if (context.getPlayer() != null) {
				Blockflight.overlay(context.getPlayer(), Component.translatable("message.blockflight.mast_linked", AntennaMastBlock.REACH));
			}
			level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		if (ItemData.has(stack, ModComponents.LINKED_ARMED)) {
			builder.accept(Component.translatable("tooltip.blockflight.radio.linked_kamikaze").withStyle(ChatFormatting.RED));
		} else if (ItemData.has(stack, ModComponents.LINKED_DRONE)) {
			builder.accept(Component.translatable("tooltip.blockflight.radio.linked").withStyle(ChatFormatting.GREEN));
		} else {
			builder.accept(Component.translatable("tooltip.blockflight.radio.unlinked").withStyle(ChatFormatting.GRAY));
		}
		GlobalPos mast = ItemData.get(stack, ModComponents.LINKED_ANTENNA);
		if (mast != null) {
			BlockPos p = mast.pos();
			builder.accept(Component.translatable("tooltip.blockflight.radio.mast", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.GREEN));
		}
	}
}
