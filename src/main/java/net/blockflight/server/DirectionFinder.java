package net.blockflight.server;

import net.blockflight.block.LoadedBlocks;
import net.blockflight.config.ServerConfig;
import net.blockflight.item.DirectionFinderItem;
import net.blockflight.network.ModPayloads.FinderS2C;
import net.blockflight.network.Net;
import net.blockflight.physics.DirectionFinding;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Tells whoever holds a Direction Finder how loud the loudest radio is that it hears ({@link Transmitters}). That's all their game ever gets: one number, never where
 * the radio is or whose.
 */
public final class DirectionFinder {
	private static final int TICKS = 2;

	private DirectionFinder() {
	}

	/** Once a server tick. */
	static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ServerLevel level = (ServerLevel) player.level();
			if (level.getGameTime() % TICKS != 0 || !DirectionFinderItem.held(player) || !Net.canSend(player, FinderS2C.TYPE)) {
				continue;
			}
			Net.send(player, ServerConfig.get().finderRange <= 0 ? FinderS2C.off()
				: FinderS2C.of(loudest(level, player.getEyePosition(), player.getLookAngle(), player)));
		}
	}

	/**
	 * How loud the loudest radio is for a finder here that points that way (dB over what it can just hear; 0: it hears none). The player's own and their team's are
	 * left out.
	 */
	public static double loudest(ServerLevel level, Vec3 at, Vec3 ahead, @Nullable ServerPlayer player) {
		int range = ServerConfig.get().finderRange;
		double loudest = 0;
		LoadedBlocks blocks = null;
		for (Transmitters.Transmitter radio : Transmitters.in(level)) {
			Vec3 to = radio.at().subtract(at);
			double distance = to.length();
			if (distance > range || player != null && Transmitters.friend(level, player, radio.owner())) {
				continue;
			}
			if (blocks == null) {
				blocks = new LoadedBlocks(level);
			}
			double loud = DirectionFinding.loudness(distance, Jamming.reach(blocks, at, radio.at()),
				DirectionFinding.angle(ahead.x, ahead.y, ahead.z, to.x, to.y, to.z), range);
			if (loud > 0) {
				loudest = Math.max(loudest, loud + DirectionFinding.flutter(level.getGameTime(), radio.number()));
			}
		}
		return loudest;
	}
}
