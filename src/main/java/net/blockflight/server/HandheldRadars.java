package net.blockflight.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.HandheldRadarItem;
import net.blockflight.network.ModPayloads.HandheldRadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.network.Net;
import net.blockflight.radar.RadarBeam;
import net.blockflight.radar.RadarTracks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The Handheld Radars that players are holding: each works like a Drone Radar block that has a shorter range and is carried around, and its holder's drones and those of their team
 * are friends. It also shows the enemies that scouts have marked.
 */
public final class HandheldRadars {
	private static final int BUSY_TICKS = 4;
	/** A multiple of {@link #BUSY_TICKS}. */
	private static final int IDLE_TICKS = 20;
	/** So far below their eyes (blocks) somebody holds it. */
	private static final double HAND = 0.35;
	/** Somebody who has gone further than this (blocks) from where they took it out starts with an empty scope: what's plotted is kept from there, in small numbers. */
	private static final int FAR = 2000;

	private static final class Held {
		private final ServerLevel level;
		private final int x;
		private final int z;
		private final RadarTracks tracks = new RadarTracks();
		private long lastContact = Long.MIN_VALUE;

		private Held(ServerPlayer player, ServerLevel level) {
			this.level = level;
			x = player.getBlockX();
			z = player.getBlockZ();
		}
	}

	private static final Map<UUID, Held> HELD = new HashMap<>();

	private HandheldRadars() {
	}

	/** Once a server tick. */
	static void tick(MinecraftServer server) {
		HELD.keySet().removeIf(id -> {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			return player == null || !looksAtIt(player);
		});
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!looksAtIt(player) || !Net.canSend(player, HandheldRadarS2C.TYPE)) continue;
			ServerLevel level = (ServerLevel) player.level();
			Held held = HELD.get(player.getUUID());
			if (held == null || held.level != level || Math.abs(player.getX() - held.x) > FAR || Math.abs(player.getZ() - held.z) > FAR) {
				held = new Held(player, level);
				HELD.put(player.getUUID(), held);
			}
			show(player, level, held);
		}
	}

	static void clear() {
		HELD.clear();
	}

	/** Holds one, and no goggles cover their eyes. */
	private static boolean looksAtIt(ServerPlayer player) {
		return HandheldRadarItem.held(player) && player.isAlive() && !PilotSessions.flies(player);
	}

	private static void show(ServerPlayer player, ServerLevel level, Held held) {
		long time = level.getGameTime();
		ServerConfig cfg = ServerConfig.get();
		int range = cfg.handheldRadarRange;
		List<Spot> spots = List.of();
		if (range <= 0) {
			held.tracks.clear();
		} else {
			held.tracks.update(time, echoes(player, level, held, range, cfg.radarMinHeight), cfg.radarMinHeight, Math.round(cfg.radarDelaySeconds * 20),
				player.getX() - held.x, player.getZ() - held.z);
			if (time % BUSY_TICKS == 0) spots = Scouts.spots(level, player.getUUID(), level.getScoreboard().getPlayersTeam(player.getScoreboardName()), held.x, held.z);
			if (!held.tracks.contacts().isEmpty() || !spots.isEmpty()) held.lastContact = time;
		}
		boolean busy = held.lastContact != Long.MIN_VALUE && time - held.lastContact <= IDLE_TICKS; // (they have to see it go)
		if (time % (busy ? BUSY_TICKS : IDLE_TICKS) == 0) Net.send(player, new HandheldRadarS2C(range, held.x, held.z, held.tracks.contacts(), spots));
	}

	private static List<RadarTracks.Echo> echoes(ServerPlayer player, ServerLevel level, Held held, int range, int minHeight) {
		List<DroneEntity> drones = PilotSessions.airborneDrones(level);
		if (drones.isEmpty()) return List.of();
		RadarBeam.Field field = RadarBlockEntity.field(level, null);
		Vec3 hand = player.getEyePosition().subtract(0, HAND, 0);
		List<RadarTracks.Echo> echoes = new ArrayList<>();
		for (DroneEntity d : drones) {
			double height = d.getY() + DroneEntity.CENTER_OFFSET - player.getY();
			// Too low doesn't count anyway: don't look.
			if (height >= minHeight && RadarBeam.sees(field, range, d.frame(), hand.x, hand.y, hand.z, d.getX(), d.getY() + DroneEntity.CENTER_OFFSET, d.getZ())) {
				echoes.add(new RadarTracks.Echo(d.getUUID(), d.getX() - held.x, height, d.getZ() - held.z, Transmitters.friend(level, player, d.getOwner())));
			}
		}
		return echoes;
	}
}
