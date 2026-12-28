package net.blockflight.npc;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.blockflight.entity.DroneEntity;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.server.Grounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * A villager whom a player has given goggles and a radio ({@link VillagerPilots}). He stands where he is and scouts around his post, so that the hostile mobs his drone sees
 * glow, and sends one with a warhead to a place that the player points at.
 */
final class FriendlyPilot extends Pilot {
	/** How far (blocks) from him he sends drones. */
	static final double REACH = 96;
	/** How long he's up (seconds) and then down (ticks). */
	private static final double SCOUTING = 180;
	private static final int BREAK = 1200;
	/** From one drone he has sent until the next (ticks). */
	private static final int NEXT = 100;
	private static final int LOOK_EVERY = 10;
	private static final int GLOW = 50;
	/** Players' pilots use this video channel, and enemies the others. */
	private static final int CHANNEL = DroneEntity.VIDEO_CHANNELS - 1;

	private int nextStrike;
	/** The enemy pilots he has told his player about. */
	private final Set<UUID> told = new HashSet<>();

	FriendlyPilot(Mob mob) {
		super(mob);
	}

	@Override
	@Nullable UUID owner() {
		return VillagerPilots.owner(mob);
	}

	@Override
	UUID culprit() {
		UUID owner = owner();
		return owner != null ? owner : mob.getUUID();
	}

	@Override
	int channel() {
		return CHANNEL;
	}

	private @Nullable ServerPlayer player() {
		UUID owner = owner();
		return owner != null ? level().getServer().getPlayerList().getPlayer(owner) : null;
	}

	/** Whether he scouts by himself. An empty hand switches that. */
	private boolean scouts() {
		return !ItemData.has(mob.getMainHandItem(), ModComponents.SCOUTING_OFF);
	}

	@Override
	void work() {
		if (nextStrike > 0) nextStrike--;
		if (flying != null) {
			if (flying.drone().isPayloadArmed()) return;
			if (mob.tickCount % LOOK_EVERY == 0) look(flying.drone());
			if (!scouts()) callBack();
			return;
		}
		if (wait > 0 || !scouts()) {
			return;
		}
		int plain = find(Pilot::plain);
		if (plain < 0) {
			wait = 40;
			return;
		}
		Vector3d post = new Vector3d(mob.getX(), mob.getY(), mob.getZ());
		boolean clockwise = mob.getRandom().nextBoolean();
		DroneEntity drone = launch(plain, home -> Routes.scouting(home, post.x, post.z, RADIUS, HEIGHT, SPEED, SCOUTING, clockwise, Grounds.of(level())), post);
		if (drone == null) wait = 100;
	}

	@Override
	void landed(Air air) {
		if (wait < BREAK) wait = BREAK;
	}

	/** Scouting has been switched on: he needn't wait any longer. */
	void hurry() {
		wait = 0;
	}

	private void look(DroneEntity scout) {
		for (Mob m : level().getEntitiesOfClass(Mob.class, scout.getBoundingBox().inflate(SIGHT), m -> m instanceof Enemy && m.isAlive())) {
			if (!sees(scout, m)) continue;
			m.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW, 0, false, false));
			if (DronePilots.isPilot(m) && told.add(m.getUUID())) tellOfCrew(m);
		}
	}

	private void tellOfCrew(LivingEntity enemy) {
		ServerPlayer player = player();
		// (One of them is enough: they stand together.)
		level().getEntitiesOfClass(Mob.class, enemy.getBoundingBox().inflate(32), DronePilots::isPilot).forEach(m -> told.add(m.getUUID()));
		if (player != null) {
			player.sendSystemMessage(Component.translatable("message.blockflight.pilot.crew", enemy.getBlockX(), enemy.getBlockY(), enemy.getBlockZ()));
		}
	}

	int armedDrones() {
		return count(Pilot::loaded);
	}

	/** Sends a drone to this place. What's wrong if he can't, or null. */
	@Nullable String send(Vec3 place) {
		int slot = find(Pilot::loaded);
		if (slot < 0) return "none_left";
		if (mob.position().distanceTo(place) > REACH) return "too_far";
		if (nextStrike > 0 || flying != null && flying.drone().isPayloadArmed()) return "busy";
		if (!hasRoom()) return "no_room";
		// He can only fly one: his scout comes home by itself.
		callBack();
		DroneEntity drone = launch(slot, home -> Routes.toSpot(home, new Vector3d(place.x, place.y + 0.3, place.z), FAST, Grounds.of(level())), null);
		if (drone == null) return "no_room";
		nextStrike = NEXT;
		return null;
	}
}
