package net.blockflight.server;

import net.minecraft.server.level.ServerPlayer;

/** What Minecraft keeps for each entity that it sends to players ({@code ChunkMap.TrackedEntity}, which can't be named from here). */
public interface TrackedByPilots {
	/** Starts or stops sending it to this player, as they're near enough or not. */
	void blockflight$look(ServerPlayer player);
}
