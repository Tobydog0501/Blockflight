package net.blockflight.item;

import java.util.List;
import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.Warhead;
import net.blockflight.physics.Frame;
import net.blockflight.physics.Vtx;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A drone of one frame size. Placed on the clicked block, owned by (and linked to the radio of) the placing player.
 * It keeps its parts as item data: the pack ({@link ModComponents#BATTERY_CHARGE}, missing = no pack), the props, and
 * a warhead or a dropper.
 *
 * <p>The legacy Kamikaze Drone and Creative Kamikaze Drone items (before 0.6.0) are drone items too: placed, they
 * become a 5" drone with a pack and an HE warhead.
 */
public class DroneItem extends Item {
	private final Frame frame;
	private final boolean legacy;

	public DroneItem(Properties properties, Frame frame) {
		this(properties, frame, false);
	}

	public DroneItem(Properties properties, Frame frame, boolean legacy) {
		super(properties);
		this.frame = frame;
		this.legacy = legacy;
	}

	public Frame frame() {
		return frame;
	}

	/** The pack's charge, or null if the drone has no pack. Legacy kamikaze items always had one. */
	public static @Nullable Float batteryCharge(ItemStack stack) {
		Float charge = ItemData.get(stack, ModComponents.BATTERY_CHARGE);
		if (charge == null && stack.getItem() instanceof DroneItem d && d.legacy) {
			return 1F;
		}
		return charge;
	}

	/** The warhead the item carries: its own, or a legacy kamikaze item's payload as an HE warhead. */
	public static @Nullable Warhead warhead(ItemStack stack) {
		Warhead w = ItemData.get(stack, ModComponents.WARHEAD);
		if (w != null) return w;
		if (stack.is(ModItems.KAMIKAZE_DRONE)) {
			// 2 power per TNT; kamikazes from before 0.3.4 had no value and carried 3 TNT.
			return Warhead.of(net.blockflight.payload.WarheadType.HE, ItemData.getOrDefault(stack, ModComponents.KAMIKAZE_PAYLOAD, 6) / 2);
		}
		if (stack.is(ModItems.CREATIVE_KAMIKAZE_DRONE)) {
			return Warhead.creative(net.blockflight.payload.WarheadType.HE,
				ItemData.getOrDefault(stack, ModComponents.KAMIKAZE_PAYLOAD, Warhead.CREATIVE_DEFAULT_POWER));
		}
		return null;
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		if (legacy) {
			builder.accept(Component.translatable("tooltip.blockflight.legacy_drone").withStyle(ChatFormatting.GOLD));
		}
		appendParts(stack, frame, builder);
	}

	/** The pack, props and payload of a drone item, one line each. */
	public static void appendParts(ItemStack stack, Frame frame, Consumer<Component> builder) {
		Float charge = batteryCharge(stack);
		if (charge == null) {
			builder.accept(Component.translatable("tooltip.blockflight.drone.no_battery", frame.packName()).withStyle(ChatFormatting.YELLOW));
		} else {
			int percent = Math.round(charge * 100);
			builder.accept(Component.translatable("tooltip.blockflight.drone.battery", frame.packName(), percent)
				.withStyle(percent > 20 ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
		}
		List<Float> props = ItemData.get(stack, ModComponents.PROP_HEALTH);
		if (props != null) {
			int intact = 0;
			for (Float p : props) {
				if (p != null && p >= 0.5F) intact++;
			}
			builder.accept(Component.translatable("tooltip.blockflight.drone.props", intact)
				.withStyle(intact == 4 ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
		}
		Vtx vtx = Vtx.byId(ItemData.get(stack, ModComponents.VTX), null);
		builder.accept(vtx != null
			? Component.translatable("tooltip.blockflight.drone.vtx", vtx.label).withStyle(ChatFormatting.AQUA)
			: Component.translatable("tooltip.blockflight.drone.vtx_stock", frame.vtx().label).withStyle(ChatFormatting.GRAY));
		Warhead warhead = warhead(stack);
		List<Warhead> dropper = ItemData.get(stack, ModComponents.DROPPER);
		if (warhead != null) {
			builder.accept(Component.translatable("tooltip.blockflight.drone.warhead", WarheadItem.describe(warhead)).withStyle(ChatFormatting.RED));
		} else if (dropper != null) {
			builder.accept(Component.translatable("tooltip.blockflight.drone.dropper", dropper.size()).withStyle(ChatFormatting.RED));
			for (Warhead w : dropper) {
				builder.accept(Component.literal("  ").append(WarheadItem.describe(w)).withStyle(ChatFormatting.DARK_RED));
			}
		} else if (frame.carriesPayload()) {
			builder.accept(Component.translatable("tooltip.blockflight.drone.payload_capacity", Math.round(frame.maxPayloadGrams()))
				.withStyle(ChatFormatting.DARK_GRAY));
		} else {
			builder.accept(Component.translatable("tooltip.blockflight.drone.no_payload").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		Player player = context.getPlayer();
		BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
		Vec3 hit = context.getClickLocation();
		double x = context.getClickedFace().getAxis().isHorizontal() ? pos.getX() + 0.5 : hit.x;
		double z = context.getClickedFace().getAxis().isHorizontal() ? pos.getZ() + 0.5 : hit.z;
		double y = context.getClickedFace() == net.minecraft.core.Direction.UP ? hit.y : pos.getY();

		// Looked up on use: on Forge the items are registered before the entity types.
		//? if >=1.21.11 {
		DroneEntity drone = ModEntities.DRONE.create(level, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
		//?} else {
		/*DroneEntity drone = ModEntities.DRONE.create(level);
		*///?}
		if (drone == null) {
			return InteractionResult.FAIL;
		}
		drone.copyFromStack(context.getItemInHand());
		drone.setPos(x, y, z);
		float yaw = player != null ? player.getYRot() : 0;
		drone.setInitialYaw(yaw);
		if (!level.noCollision(drone, drone.getBoundingBox())) {
			return InteractionResult.FAIL;
		}
		if (player != null) {
			drone.setOwner(player.getUUID());
			linkRadio(player, drone);
		}
		level.addFreshEntity(drone);
		level.playSound(null, x, y, z, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 0.7F, 1.4F);
		//? if >=1.20.5 {
		context.getItemInHand().consume(1, player);
		//?} else {
		/*if (player == null || !player.getAbilities().instabuild) context.getItemInHand().shrink(1);
		*///?}
		return InteractionResult.SUCCESS;
	}

	/** Links the player's first radio (preferring an unlinked one) to the drone. */
	static void linkRadio(Player player, DroneEntity drone) {
		ItemStack fallback = null;
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(ModItems.RADIO)) continue;
			if (!ItemData.has(s, ModComponents.LINKED_DRONE)) {
				fallback = s;
				break;
			}
			if (fallback == null) fallback = s;
		}
		if (fallback != null) {
			RadioItem.link(fallback, drone);
			Blockflight.overlay(player, Component.translatable("message.blockflight.radio_linked"));
		}
	}
}
