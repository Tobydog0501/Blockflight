package net.blockflight.item;

import java.util.function.Consumer;
import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.KamikazePayload;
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
import net.minecraft.world.entity.EntityType;
import java.util.function.Supplier;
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
import net.minecraft.world.phys.Vec3;

/** Places a drone on the clicked block, owned by (and linked to the radio of) the placing player. */
public class DroneItem extends Item {
	// Looked up on use: on Forge the items are registered before the entity types.
	private final Supplier<EntityType<? extends DroneEntity>> type;

	public DroneItem(Properties properties, Supplier<EntityType<? extends DroneEntity>> type) {
		super(properties);
		this.type = type;
	}

	@Override
	//? if >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		Consumer<Component> builder = lines::add;
	*///?}
		if (type.get() == ModEntities.KAMIKAZE_DRONE) {
			int power = ItemData.getOrDefault(stack, ModComponents.KAMIKAZE_PAYLOAD, KamikazePayload.DEFAULT_POWER);
			builder.accept(Component.translatable("tooltip.blockflight.kamikaze_drone.payload",
				(int) KamikazePayload.grams(power), KamikazePayload.clamp(power)).withStyle(ChatFormatting.RED));
			builder.accept(Component.translatable("tooltip.blockflight.kamikaze_drone").withStyle(ChatFormatting.GRAY));
		}
		appendWear(stack, builder);
	}

	/** "Battery 62% · Props 3/4" for a drone that has flown in survival (nothing for a fresh one). */
	public static void appendWear(ItemStack stack, Consumer<Component> builder) {
		Float charge = ItemData.get(stack, ModComponents.BATTERY_CHARGE);
		java.util.List<Float> props = ItemData.get(stack, ModComponents.PROP_HEALTH);
		if (charge == null && props == null) {
			return;
		}
		int percent = Math.round((charge != null ? charge : 1F) * 100);
		int intact = 4;
		if (props != null) {
			intact = 0;
			for (Float p : props) {
				if (p != null && p >= 0.5F) intact++;
			}
		}
		builder.accept(Component.translatable("tooltip.blockflight.drone.wear", percent, intact)
			.withStyle(percent > 20 && intact == 4 ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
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

		//? if >=1.21.11 {
		DroneEntity drone = type.get().create(level, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
		//?} else {
		/*DroneEntity drone = type.get().create(level);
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
