package net.blockflight.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.blockflight.npc.DronePilots;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.jspecify.annotations.Nullable;

/** The radios that are sending: those of everybody who's flying a drone, players and mobs, but for the ones on fiber. A Freecam has no radio, and the server doesn't know of any. */
public final class Transmitters {
	/**
	 * @param at where its antenna is: with the pilot, or on the Antenna Mast the radio is linked to
	 * @param owner whose it is (null: no player's)
	 * @param number a number of its own
	 */
	public record Transmitter(Vec3 at, @Nullable UUID owner, int number) {
	}

	private Transmitters() {
	}

	/** All that are sending in this level now. */
	public static List<Transmitter> in(ServerLevel level) {
		List<Transmitter> all = new ArrayList<>();
		PilotSessions.addTransmitters(level, all);
		DronePilots.addTransmitters(level, all);
		return all;
	}

	/** Whether something of this owner's is the player's own, or that of somebody in their scoreboard team. */
	static boolean friend(ServerLevel level, ServerPlayer player, @Nullable UUID owner) {
		if (owner == null) {
			return false;
		}
		if (owner.equals(player.getUUID())) {
			return true;
		}
		ServerPlayer other = level.getServer().getPlayerList().getPlayer(owner);
		PlayerTeam team = level.getScoreboard().getPlayersTeam(player.getScoreboardName());
		return other != null && team != null && team.isAlliedTo(level.getScoreboard().getPlayersTeam(other.getScoreboardName()));
	}
}
