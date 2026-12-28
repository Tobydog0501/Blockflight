package net.blockflight.npc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.entity.DroneEntity;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Transmitters;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import org.jspecify.annotations.Nullable;

/**
 * Mobs that fly drones. A pillager with FPV Goggles on its head and a Radio in its hand is a drone pilot, and flies what's in its inventory: plain 5" drones to scout, ones
 * with a warhead to where a scout has seen somebody. That's all there is to it, so maps can make one with a plain {@code /summon}. A villager with both flies for a player ({@link
 * VillagerPilots}).
 *
 * <p>Their drones fly along ways that are fixed when they set off ({@link Routes}), to a place, not to anybody: nothing in the air ever follows a player.
 */
public final class DronePilots {
	/** Those whose AI has said in the last ticks that they're pilots. Only touched on the server thread, like everything here. */
	private static final Map<UUID, Pilot> PILOTS = new LinkedHashMap<>();

	private DronePilots() {
	}

	/** Whether this mob has what a drone pilot needs. */
	public static boolean isPilot(Mob mob) {
		return mob.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES) && mob.getMainHandItem().is(ModItems.RADIO);
	}

	/** Called by a mob's AI every tick while it's a pilot: it has nothing else to do then. */
	public static void present(Mob mob) {
		PILOTS.computeIfAbsent(mob.getUUID(), id -> mob instanceof Villager ? new FriendlyPilot(mob) : new EnemyPilot(mob)).present();
	}

	/** A player has told their pilot to scout again. */
	static void hurry(Mob mob) {
		if (PILOTS.get(mob.getUUID()) instanceof FriendlyPilot f) f.hurry();
	}

	/** Where the mob looks: at its drone. */
	public static @Nullable DroneEntity drone(Mob mob) {
		Pilot p = PILOTS.get(mob.getUUID());
		return p != null && p.flying != null && !p.flying.over() ? p.flying.drone() : null;
	}

	// (From PilotSessions.)

	public static void tick(MinecraftServer server) {
		if (!PILOTS.isEmpty()) {
			new ArrayList<>(PILOTS.values()).forEach(p -> {
				if (!p.tick()) PILOTS.remove(p.mob.getUUID());
			});
		}
		CrewSpawner.tick(server);
		VillagerPilots.tick(server);
	}

	/** The world is about to be saved and closed: every drone goes back to its pilot. */
	public static void onServerStopping() {
		PILOTS.values().forEach(Pilot::takeIn);
	}

	public static void clear() {
		PILOTS.clear();
		CrewSpawner.clear();
		VillagerPilots.clear();
	}

	static Collection<Pilot> all() {
		return PILOTS.values();
	}

	/** Whether a player's pilots have a drone in the air. Mobs only shoot at those: they leave the enemy's alone. */
	public static boolean friendlyFlying() {
		for (Pilot p : PILOTS.values()) {
			if (p.owner() != null && !p.inTheAir().isEmpty()) return true;
		}
		return false;
	}

	/** Their drones that are in the air in this level. {@code friendly}: only those of players' pilots. */
	public static void addFlown(ServerLevel level, boolean friendly, List<DroneEntity> to) {
		for (Pilot p : PILOTS.values()) {
			if (friendly && p.owner() == null) continue;
			for (DroneEntity d : p.inTheAir()) {
				if (d.level() == level && !d.isRemoved()) to.add(d);
			}
		}
	}

	/** The radios of those who are flying one in this level. A drone that comes home by itself needs none. */
	public static void addTransmitters(ServerLevel level, List<Transmitters.Transmitter> to) {
		for (Pilot p : PILOTS.values()) {
			if (p.flying != null && p.level() == level && p.mob.isAlive()) {
				to.add(new Transmitters.Transmitter(p.mob.getEyePosition().subtract(0, 0.4, 0), p.owner(), p.mob.getId()));
			}
		}
	}
}
