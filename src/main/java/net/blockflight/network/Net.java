package net.blockflight.network;

import java.util.function.BiConsumer;
//? if fabric {
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//?} else {
/*import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
*///?}
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The mod's packets, for either mod loader: declared once ({@link ModPayloads#init}), received with {@link #receive}
 * (server) or ClientNet (client), sent with {@link #send}. Packets only go to a side that has the mod; check with
 * {@link #canSend}.
 */
public final class Net {
	//? if neoforge {
	/*private static final Map<CustomPacketPayload.Type<?>, BiConsumer<?, ServerPlayer>> SERVER_HANDLERS = new HashMap<>();
	private static final Map<CustomPacketPayload.Type<?>, Consumer<?>> CLIENT_HANDLERS = new HashMap<>();

	private record Kind<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
	}

	private static final List<Kind<?>> TO_SERVER = new ArrayList<>();
	private static final List<Kind<?>> TO_CLIENT = new ArrayList<>();
	*///?}

	private Net() {
	}

	/** Declares a client-to-server packet. */
	static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		//? if fabric && >=26.1 {
		PayloadTypeRegistry.serverboundPlay().register(type, codec);
		//?} elif fabric {
		/*PayloadTypeRegistry.playC2S().register(type, codec);
		*///?} else {
		/*TO_SERVER.add(new Kind<>(type, codec));
		*///?}
	}

	/** Declares a server-to-client packet. */
	static <T extends CustomPacketPayload> void toClient(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		//? if fabric && >=26.1 {
		PayloadTypeRegistry.clientboundPlay().register(type, codec);
		//?} elif fabric {
		/*PayloadTypeRegistry.playS2C().register(type, codec);
		*///?} else {
		/*TO_CLIENT.add(new Kind<>(type, codec));
		*///?}
	}

	/** Handles a client-to-server packet on the server thread. */
	public static <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, BiConsumer<T, ServerPlayer> handler) {
		//? if fabric {
		ServerPlayNetworking.registerGlobalReceiver(type, (p, ctx) -> handler.accept(p, ctx.player()));
		//?} else {
		/*SERVER_HANDLERS.put(type, handler);
		*///?}
	}

	/** Whether the player's client has the mod (can take this packet). */
	public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		//? if fabric {
		return ServerPlayNetworking.canSend(player, type);
		//?} else {
		/*return player.connection.hasChannel(type);
		*///?}
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		//? if fabric {
		ServerPlayNetworking.send(player, payload);
		//?} else {
		/*PacketDistributor.sendToPlayer(player, payload);
		*///?}
	}

	//? if neoforge {
	/*// Client side only (ClientNet): handles a server-to-client packet on the client thread. Kept here so common code
	// never names a client class.
	public static <T extends CustomPacketPayload> void receiveOnClient(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		CLIENT_HANDLERS.put(type, handler);
	}

	// Registers every packet with NeoForge (RegisterPayloadHandlersEvent). Optional, so a client with the mod can still
	// join a server without it, and the other way round, like on Fabric.
	public static void register(PayloadRegistrar registrar) {
		PayloadRegistrar r = registrar.optional();
		for (Kind<?> k : TO_SERVER) toServer(r, k);
		for (Kind<?> k : TO_CLIENT) toClient(r, k);
	}

	@SuppressWarnings("unchecked")
	private static <T extends CustomPacketPayload> void toServer(PayloadRegistrar r, Kind<T> k) {
		r.playToServer(k.type(), k.codec(), (p, ctx) -> {
			BiConsumer<T, ServerPlayer> h = (BiConsumer<T, ServerPlayer>) SERVER_HANDLERS.get(k.type());
			if (h != null && ctx.player() instanceof ServerPlayer player) h.accept(p, player);
		});
	}

	@SuppressWarnings("unchecked")
	private static <T extends CustomPacketPayload> void toClient(PayloadRegistrar r, Kind<T> k) {
		r.playToClient(k.type(), k.codec(), (p, ctx) -> {
			Consumer<T> h = (Consumer<T>) CLIENT_HANDLERS.get(k.type());
			if (h != null) h.accept(p);
		});
	}
	*///?}
}
