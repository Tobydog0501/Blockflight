package net.blockflight.npc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.DroneItem;
import net.blockflight.network.ModPayloads.PilotS2C;
import net.blockflight.network.Net;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Villagers as a player's drone pilots. A grown villager who gets FPV Goggles and then a Radio stays where he is and flies for that player ({@link FriendlyPilot}), until they
 * take the things back. What makes him one is what he wears and holds; the radio knows whose he is, and whether he scouts.
 */
public final class VillagerPilots {
	/** How far (blocks) a player can point, and how close to themselves they can't. */
	private static final double POINT = 128;
	private static final double TOO_NEAR = 10;
	/** Above 1: always dropped, and as it is. */
	private static final float ALWAYS = 2F;
	/** What each player's game was last told about their pilots. */
	private static final Map<UUID, Integer> TOLD = new HashMap<>();

	private VillagerPilots() {
	}

	/** Whose pilot this is, or null (both sides). */
	public static @Nullable UUID owner(Mob mob) {
		return ItemData.get(mob.getMainHandItem(), ModComponents.RADIO_OWNER);
	}

	// ------------------------------------------------------------------ giving and taking

	/** A player right-clicks a villager (both sides). Null: that's nothing to do with drones, he trades as ever. */
	public static @Nullable InteractionResult interact(Villager villager, Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		boolean goggles = villager.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES);
		if (!villager.isAlive() || villager.isBaby()) {
			return null;
		}
		if (!DronePilots.isPilot(villager)) {
			if (held.is(ModItems.GOGGLES) && !goggles) {
				equip(villager, player, held, EquipmentSlot.HEAD);
				say(player, "goggles");
			} else if (goggles && held.is(ModItems.RADIO)) {
				becomes(villager, player, held);
			} else if (goggles && held.isEmpty() && player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND) {
				takeBack(villager, player, EquipmentSlot.HEAD);
			} else {
				return null;
			}
			return InteractionResult.SUCCESS;
		}
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer)) {
			return InteractionResult.SUCCESS; // the server knows what's in his bag
		}
		UUID owner = owner(villager);
		if (owner == null) {
			// One that a map has made belongs to whoever asks him first.
			setOwner(villager, player.getUUID());
		} else if (!owner.equals(player.getUUID())) {
			say(player, "others");
			return InteractionResult.SUCCESS;
		}
		if (held.getItem() instanceof DroneItem drone) {
			give(villager, player, held, drone);
		} else if (!held.isEmpty()) {
			status(villager, player);
		} else if (player.isShiftKeyDown()) {
			takeBack(villager, player);
		} else {
			switchScouting(villager, player);
		}
		return InteractionResult.SUCCESS;
	}

	private static void say(Player player, String what, Object... args) {
		if (player instanceof ServerPlayer) Blockflight.overlay(player, Component.translatable("message.blockflight.pilot." + what, args));
	}

	private static void sound(Villager villager, net.minecraft.sounds.SoundEvent sound, float pitch) {
		villager.level().playSound(null, villager.getX(), villager.getY(), villager.getZ(), sound, SoundSource.NEUTRAL, 1F, pitch);
	}

	private static ItemStack one(Player player, ItemStack held) {
		ItemStack one = held.copyWithCount(1);
		if (!player.getAbilities().instabuild) held.shrink(1);
		return one;
	}

	private static void equip(Villager villager, Player player, ItemStack held, EquipmentSlot slot) {
		if (villager.level().isClientSide()) return;
		villager.setItemSlot(slot, one(player, held));
		villager.setDropChance(slot, ALWAYS);
		sound(villager, SoundEvents.ARMOR_EQUIP_GENERIC.value(), 1.1F);
	}

	private static void becomes(Villager villager, Player player, ItemStack radio) {
		if (!(villager.level() instanceof ServerLevel level)) return;
		// First he ends what he's doing: when he stops showing his trades, Minecraft empties his hand.
		villager.stopSleeping();
		villager.getNavigation().stop();
		villager.getBrain().stopAll(level, villager);
		equip(villager, player, radio, EquipmentSlot.MAINHAND);
		setOwner(villager, player.getUUID());
		sound(villager, SoundEvents.VILLAGER_YES, 1F);
		say(player, "ready");
	}

	/** Writes it on his radio, which forgets the drone it was linked to: a pilot of his own flies what he has. */
	private static void setOwner(Villager villager, UUID owner) {
		ItemStack radio = villager.getMainHandItem().copy();
		ItemData.set(radio, ModComponents.RADIO_OWNER, owner);
		ItemData.remove(radio, ModComponents.LINKED_DRONE);
		ItemData.remove(radio, ModComponents.LINKED_ARMED);
		ItemData.remove(radio, ModComponents.LINKED_ANTENNA);
		villager.setItemSlot(EquipmentSlot.MAINHAND, radio);
		villager.setDropChance(EquipmentSlot.MAINHAND, ALWAYS);
	}

	private static void give(Villager villager, Player player, ItemStack held, DroneItem drone) {
		SimpleContainer bag = villager.getInventory();
		if (drone.frame() != Frame.FIVE) {
			say(player, "only_five");
		} else if (DroneItem.batteryCharge(held) == null) {
			say(player, "no_battery");
		} else if (Pilot.broken(held)) {
			say(player, "broken_props");
		} else if (!Pilot.flyable(held)) {
			say(player, "not_that");
		} else if (!bag.canAddItem(held)) {
			say(player, "full");
		} else {
			bag.addItem(one(player, held));
			sound(villager, SoundEvents.ITEM_PICKUP, 1.2F);
			status(villager, player);
			return;
		}
		sound(villager, SoundEvents.VILLAGER_NO, 1F);
	}

	private static void status(Villager villager, Player player) {
		int plain = 0;
		int armed = 0;
		for (int i = 0; i < villager.getInventory().getContainerSize(); i++) {
			ItemStack s = villager.getInventory().getItem(i);
			if (!Pilot.flyable(s)) continue;
			if (Pilot.loaded(s)) {
				armed += s.getCount();
			} else {
				plain += s.getCount();
			}
		}
		DroneEntity up = DronePilots.drone(villager);
		if (up != null && !up.isPayloadArmed()) plain++;
		say(player, ItemData.has(villager.getMainHandItem(), ModComponents.SCOUTING_OFF) ? "status_off" : "status_on", plain, armed);
	}

	private static void switchScouting(Villager villager, Player player) {
		ItemStack radio = villager.getMainHandItem().copy();
		boolean off = !ItemData.has(radio, ModComponents.SCOUTING_OFF);
		if (off) {
			ItemData.set(radio, ModComponents.SCOUTING_OFF, Unit.INSTANCE);
		} else {
			ItemData.remove(radio, ModComponents.SCOUTING_OFF);
			DronePilots.hurry(villager);
		}
		villager.setItemSlot(EquipmentSlot.MAINHAND, radio);
		villager.setDropChance(EquipmentSlot.MAINHAND, ALWAYS);
		sound(villager, SoundEvents.VILLAGER_YES, 1F);
		status(villager, player);
	}

	/** One thing at a time: his drones, then the radio, then the goggles. */
	private static void takeBack(Villager villager, Player player) {
		SimpleContainer bag = villager.getInventory();
		for (int i = bag.getContainerSize() - 1; i >= 0; i--) {
			if (bag.getItem(i).getItem() instanceof DroneItem) {
				hand(player, bag.removeItem(i, 1));
				status(villager, player);
				return;
			}
		}
		takeBack(villager, player, EquipmentSlot.MAINHAND);
		say(player, "over");
	}

	private static void takeBack(Villager villager, Player player, EquipmentSlot slot) {
		if (villager.level().isClientSide()) return;
		ItemStack stack = villager.getItemBySlot(slot).copy();
		villager.setItemSlot(slot, ItemStack.EMPTY);
		ItemData.remove(stack, ModComponents.RADIO_OWNER);
		ItemData.remove(stack, ModComponents.SCOUTING_OFF);
		hand(player, stack);
	}

	private static void hand(Player player, ItemStack stack) {
		if (player.getInventory().add(stack)) return;
		//? if >=1.21.2 {
		player.spawnAtLocation((ServerLevel) player.level(), stack);
		//?} else {
		/*player.spawnAtLocation(stack);
		*///?}
	}

	// ------------------------------------------------------------------ pointing

	/** Whether one of this player's pilots is around, so that pointing with the radio means something. */
	public static boolean hasPilot(ServerPlayer player) {
		return armedDrones(player) >= 0;
	}

	/** How many drones with a warhead the player's pilots around here have, or -1 without a pilot. */
	private static int armedDrones(ServerPlayer player) {
		int n = -1;
		for (Pilot p : DronePilots.all()) {
			if (p instanceof FriendlyPilot f && f.level() == player.level() && player.getUUID().equals(f.owner())) n = Math.max(0, n) + f.armedDrones();
		}
		return n;
	}

	/** The player has pointed at a place long enough: the pilot who's closest to it and can sends a drone there. */
	public static void point(ServerPlayer player) {
		Vec3 place = place(player);
		if (place == null) {
			say(player, "nothing_there");
			return;
		}
		if (place.distanceTo(player.position()) < TOO_NEAR) {
			say(player, "too_near", (int) TOO_NEAR);
			return;
		}
		String problem = "none_left";
		FriendlyPilot best = null;
		for (Pilot p : DronePilots.all()) {
			if (!(p instanceof FriendlyPilot f) || f.level() != player.level() || !player.getUUID().equals(f.owner()) || f.armedDrones() == 0) continue;
			if (best == null || f.mob.distanceToSqr(place) < best.mob.distanceToSqr(place)) best = f;
		}
		if (best != null) problem = best.send(place);
		if (problem == null) {
			say(player, "sent");
			best.mob.playSound(SoundEvents.VILLAGER_YES, 1F, 1F);
		} else {
			say(player, problem, (int) FriendlyPilot.REACH);
		}
	}

	/** What the player looks at: a block, or somebody's feet. */
	private static @Nullable Vec3 place(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		// Not into chunks that aren't loaded: looking there would load them.
		double far = 0;
		while (far < POINT && player.level().hasChunk((int) Math.floor(eye.x + look.x * far) >> 4, (int) Math.floor(eye.z + look.z * far) >> 4)) far += 4;
		Vec3 end = eye.add(look.scale(far >= POINT ? POINT : Math.max(0, far - 4)));
		HitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
		EntityHitResult who = ProjectileUtil.getEntityHitResult(player, eye, end, new AABB(eye, end).inflate(1), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(),
			eye.distanceToSqr(end));
		if (who != null) return who.getEntity().position();
		return block.getType() == HitResult.Type.MISS ? null : end;
	}

	// ------------------------------------------------------------------ telling the player's game

	static void tick(MinecraftServer server) {
		if (server.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			int n = armedDrones(player);
			Integer last = TOLD.get(player.getUUID());
			if (last != null && last == n || last == null && n < 0 || !Net.canSend(player, PilotS2C.TYPE)) continue;
			TOLD.put(player.getUUID(), n);
			Net.send(player, new PilotS2C(n));
		}
	}

	public static void onDisconnect(ServerPlayer player) {
		TOLD.remove(player.getUUID());
	}

	static void clear() {
		TOLD.clear();
	}
}
