package net.blockflight.server;

import java.util.List;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.config.ServerConfig;
import net.blockflight.item.RadarMapItem;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.network.ModPayloads.SpotsS2C;
import net.blockflight.network.Net;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Sends radar pictures to whoever can see one: players holding a Portable Radar Map, and players near a Radar Screen.
 * Five times a second while the radar has something on its scope, else once a second.
 */
public final class RadarFeeds {
	private static final int BUSY_TICKS = 4;
	/** A multiple of {@link #BUSY_TICKS}. */
	private static final int IDLE_TICKS = 20;
	/** How far a screen can be read from: as far as Minecraft draws block entities. */
	private static final double SCREEN_RANGE = 64;

	private RadarFeeds() {
	}

	/** Once a server tick: the maps in players' hands. */
	public static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ServerLevel level = (ServerLevel) player.level();
			if (level.getGameTime() % BUSY_TICKS != 0) {
				continue;
			}
			ItemStack map = RadarMapItem.held(player);
			if (map.isEmpty() || !Net.canSend(player, RadarS2C.TYPE)) {
				continue;
			}
			GlobalPos link = ItemData.get(map, ModComponents.LINKED_RADAR);
			SpotsS2C spots = spots(level, BlockPos.ZERO, true, link);
			RadarS2C picture = picture(level, BlockPos.ZERO, true, link, spots != null);
			if (picture != null) {
				Net.send(player, picture);
			}
			if (spots != null && Net.canSend(player, SpotsS2C.TYPE)) {
				Net.send(player, spots);
			}
		}
	}

	/** Every tick, for every Radar Screen. */
	public static void screen(ServerLevel level, BlockPos pos, @Nullable GlobalPos link) {
		if (level.getGameTime() % BUSY_TICKS != 0) {
			return;
		}
		RadarS2C picture = null;
		SpotsS2C spots = null;
		double x = pos.getX() + 0.5;
		double y = pos.getY() + 0.5;
		double z = pos.getZ() + 0.5;
		for (ServerPlayer player : level.players()) {
			// A pilot's eyes are at the drone.
			double distSqr = Math.min(player.distanceToSqr(x, y, z), PilotSessions.droneDistanceSqr(player, x, y, z));
			if (distSqr > SCREEN_RANGE * SCREEN_RANGE || !Net.canSend(player, RadarS2C.TYPE)) {
				continue;
			}
			if (picture == null) {
				spots = spots(level, pos, false, link);
				picture = picture(level, pos, false, link, spots != null);
				if (picture == null) {
					return;
				}
			}
			Net.send(player, picture);
			if (spots != null && Net.canSend(player, SpotsS2C.TYPE)) {
				Net.send(player, spots);
			}
		}
	}

	/** The enemies that scouts have marked for this map or screen, or null if there are none. The player's game forgets them by itself. */
	private static @Nullable SpotsS2C spots(ServerLevel level, BlockPos display, boolean handheld, @Nullable GlobalPos link) {
		RadarBlockEntity radar = RadarBlockEntity.find(level, link);
		List<Spot> spots = radar == null ? List.of() : radar.spots(level);
		return spots.isEmpty() ? null : new SpotsS2C(display, handheld, spots);
	}

	/** What this map or screen shows now, or null if it isn't due yet. {@code busy}: something else is on it. */
	private static @Nullable RadarS2C picture(ServerLevel level, BlockPos display, boolean handheld, @Nullable GlobalPos link, boolean busy) {
		long time = level.getGameTime();
		RadarBlockEntity radar = RadarBlockEntity.find(level, link);
		if ((radar == null || !radar.busy(time) && !busy) && time % IDLE_TICKS != 0) {
			return null;
		}
		if (radar == null) {
			return RadarS2C.blank(display, handheld, link == null ? RadarS2C.NO_RADAR : RadarS2C.NO_SIGNAL, link == null ? BlockPos.ZERO : link.pos());
		}
		return new RadarS2C(display, handheld, RadarS2C.OK, radar.getBlockPos(), ServerConfig.get().radarRange, radar.contacts());
	}
}
