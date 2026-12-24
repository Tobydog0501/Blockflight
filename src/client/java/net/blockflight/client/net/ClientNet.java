package net.blockflight.client.net;

import java.util.function.Consumer;
import net.blockflight.network.Net;
//? if fabric {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
*///?}
//? if neoforge && >=1.21.11 {
/*import net.neoforged.neoforge.client.network.ClientPacketDistributor;
*///?} elif neoforge {
/*import net.neoforged.neoforge.network.PacketDistributor;
*///?}
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client side of {@link Net}: the mod's packets to and from the server, for either mod loader. */
public final class ClientNet {
	private ClientNet() {
	}

	/** Handles a server-to-client packet on the client thread. */
	public static <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		//? if fabric {
		ClientPlayNetworking.registerGlobalReceiver(type, (p, ctx) -> handler.accept(p));
		//?} else {
		/*Net.receiveOnClient(type, handler);
		*///?}
	}

	/** Whether the server has the mod (takes this packet). */
	public static boolean canSend(CustomPacketPayload.Type<?> type) {
		//? if fabric {
		return ClientPlayNetworking.canSend(type);
		//?} elif neoforge {
		/*ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.hasChannel(type);
		*///?} else {
		/*ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && Net.canSend(connection.getConnection(), type);
		*///?}
	}

	public static void send(CustomPacketPayload payload) {
		//? if fabric {
		ClientPlayNetworking.send(payload);
		//?} elif forge {
		/*Net.channel(payload.type()).sendToServer(new Net.Envelope(payload));
		*///?} elif >=1.21.11 {
		/*ClientPacketDistributor.sendToServer(payload);
		*///?} else {
		/*PacketDistributor.sendToServer(payload);
		*///?}
	}
}
