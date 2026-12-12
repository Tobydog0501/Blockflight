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
*///?}
//? if neoforge {
/*import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
*///?} elif forge {
/*import net.blockflight.Blockflight;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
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
	//? if !fabric {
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
		//?} elif neoforge {
		/*return player.connection.hasChannel(type);
		*///?} else {
		/*return canSend(player.connection.connection);
		*///?}
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		//? if fabric {
		ServerPlayNetworking.send(player, payload);
		//?} elif neoforge {
		/*PacketDistributor.sendToPlayer(player, payload);
		*///?} else {
		/*channel().send(PacketDistributor.PLAYER.with(() -> player), new Envelope(payload));
		*///?}
	}

	//? if !fabric {
	/*// Client side only (ClientNet): handles a server-to-client packet on the client thread. Kept here so common code
	// never names a client class.
	public static <T extends CustomPacketPayload> void receiveOnClient(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		CLIENT_HANDLERS.put(type, handler);
	}
	*///?}

	//? if neoforge {
	/*// Registers every packet with NeoForge (RegisterPayloadHandlersEvent). Optional, so a client with the mod can still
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

	//? if forge {
	/*// Forge 1.20.1: every packet travels in an Envelope on one SimpleChannel, tagged with its index in TO_SERVER then
	// TO_CLIENT. The channel accepts a missing mod on the other side, so a client with the mod can still join a server
	// without it, and the other way round, like on Fabric.
	private static final String PROTOCOL = "1";
	private static final Map<CustomPacketPayload.Type<?>, Integer> INDEX = new HashMap<>();
	private static final List<Kind<?>> ALL = new ArrayList<>();
	private static SimpleChannel channel;

	public record Envelope(CustomPacketPayload payload) {
		@SuppressWarnings("unchecked")
		void encode(FriendlyByteBuf buf) {
			int i = INDEX.get(payload.type());
			buf.writeVarInt(i);
			((Kind<CustomPacketPayload>) ALL.get(i)).codec().encode(buf, payload);
		}

		static Envelope decode(FriendlyByteBuf buf) {
			return new Envelope(ALL.get(buf.readVarInt()).codec().decode(buf));
		}
	}

	// Creates the channel (from the mod constructor, after ModPayloads.init has declared the packets).
	public static void register() {
		ALL.addAll(TO_SERVER);
		ALL.addAll(TO_CLIENT);
		for (int i = 0; i < ALL.size(); i++) INDEX.put(ALL.get(i).type(), i);
		channel = NetworkRegistry.ChannelBuilder.named(Blockflight.id("main"))
			.networkProtocolVersion(() -> PROTOCOL)
			.clientAcceptedVersions(NetworkRegistry.acceptMissingOr(PROTOCOL))
			.serverAcceptedVersions(NetworkRegistry.acceptMissingOr(PROTOCOL))
			.simpleChannel();
		channel.messageBuilder(Envelope.class, 0)
			.encoder(Envelope::encode)
			.decoder(Envelope::decode)
			.consumerMainThread((envelope, context) -> handle(envelope.payload(), context.get().getDirection(), context.get().getSender()))
			.add();
	}

	public static SimpleChannel channel() {
		return channel;
	}

	// Whether the other end of the connection has the mod's channel.
	public static boolean canSend(Connection connection) {
		return channel.isRemotePresent(connection);
	}

	@SuppressWarnings("unchecked")
	private static <T extends CustomPacketPayload> void handle(T payload, NetworkDirection direction, ServerPlayer sender) {
		if (direction == NetworkDirection.PLAY_TO_SERVER) {
			BiConsumer<T, ServerPlayer> h = (BiConsumer<T, ServerPlayer>) SERVER_HANDLERS.get(payload.type());
			if (h != null && sender != null) h.accept(payload, sender);
		} else {
			Consumer<T> h = (Consumer<T>) CLIENT_HANDLERS.get(payload.type());
			if (h != null) h.accept(payload);
		}
	}

	*///?}
}
