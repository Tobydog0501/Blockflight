package net.blockflight.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.blockflight.entity.DroneEntity;
import net.blockflight.server.PilotSessions;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A second player who doesn't have a game of their own: they stand somewhere, belong to a team, and fly drones as far as the server knows. For the server thread. */
final class OtherPilot {
	final ServerPlayer player;
	private final MinecraftServer server;

	private OtherPilot(MinecraftServer server, ServerPlayer player) {
		this.server = server;
		this.player = player;
	}

	/** They join and stand there. */
	static OtherPilot join(MinecraftServer server, String name, Vec3 where) {
		GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
		// Nobody is at the other end: Fabric's test tool would wait for these packets to arrive.
		Connection connection = new Connection(PacketFlow.SERVERBOUND) {
			@Override
			public void send(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {
			}
		};
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		OtherPilot pilot = new OtherPilot(server, player);
		pilot.stand(where);
		return pilot;
	}

	void stand(Vec3 where) {
		player.snapTo(where.x, where.y, where.z, 0, 0);
	}

	/** Puts on the goggles for this drone. */
	void fly(DroneEntity drone) {
		drone.setOwner(player.getUUID());
		call("enter", new Class<?>[] {ServerPlayer.class, int.class}, player, drone.getId());
		if (!player.getUUID().equals(drone.getPilot())) throw new AssertionError("the other pilot isn't flying");
	}

	/** Takes them off. */
	void land() {
		PilotSessions.end(player, null);
	}

	void leave() {
		land();
		server.getPlayerList().remove(player);
	}

	static void call(String method, Class<?>[] types, Object... with) {
		try {
			Method m = PilotSessions.class.getDeclaredMethod(method, types);
			m.setAccessible(true);
			m.invoke(null, with);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
