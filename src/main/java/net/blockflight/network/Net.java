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
/*import java.util.LinkedHashMap;
import net.blockflight.Blockflight;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.ConnectionData;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkHooks;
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

	private record Kind<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, String group) {
	}

	private static final List<Kind<?>> TO_SERVER = new ArrayList<>();
	private static final List<Kind<?>> TO_CLIENT = new ArrayList<>();
	// Which packets belong together (see since).
	private static String group = "main";
	*///?}

	private Net() {
	}

	/**
	 * The packets declared after this are new in that version. It only matters on Forge, where the packets of a channel are numbered in a row: these get a
	 * channel of their own, so that an older version on the other side still understands all the others, and {@link #canSend} tells that it doesn't know these.
	 */
	static void since(String version) {
		//? if !fabric {
		/*group = "since_" + version;
		*///?}
	}

	/** Declares a client-to-server packet. */
	static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		//? if fabric && >=26.1 {
		PayloadTypeRegistry.serverboundPlay().register(type, codec);
		//?} elif fabric {
		/*PayloadTypeRegistry.playC2S().register(type, codec);
		*///?} else {
		/*TO_SERVER.add(new Kind<>(type, codec, group));
		*///?}
	}

	/** Declares a server-to-client packet. */
	static <T extends CustomPacketPayload> void toClient(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		//? if fabric && >=26.1 {
		PayloadTypeRegistry.clientboundPlay().register(type, codec);
		//?} elif fabric {
		/*PayloadTypeRegistry.playS2C().register(type, codec);
		*///?} else {
		/*TO_CLIENT.add(new Kind<>(type, codec, group));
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
		/*return canSend(player.connection.connection, type);
		*///?}
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		//? if fabric {
		ServerPlayNetworking.send(player, payload);
		//?} elif neoforge {
		/*PacketDistributor.sendToPlayer(player, payload);
		*///?} else {
		/*channel(payload.type()).send(PacketDistributor.PLAYER.with(() -> player), new Envelope(payload));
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
	/*// Forge 1.20.1: every packet travels in an Envelope on a SimpleChannel, tagged with its number there: first the channel's packets to the
	// server, then those to the client. One channel has the packets up to 0.9.3, and each version that adds some has another (see since). The
	// channels accept a missing mod on the other side, so a client with the mod can still join a server without it, and the other way round, like
	// on Fabric.
	private static final String PROTOCOL = "1";
	private static final Map<CustomPacketPayload.Type<?>, Channel> CHANNELS = new HashMap<>();

	private static final class Channel {
		final ResourceLocation id;
		final List<Kind<?>> kinds = new ArrayList<>();
		final Map<CustomPacketPayload.Type<?>, Integer> numbers = new HashMap<>();
		SimpleChannel simple;

		Channel(ResourceLocation id) {
			this.id = id;
		}

		void add(Kind<?> kind) {
			numbers.put(kind.type(), kinds.size());
			kinds.add(kind);
			CHANNELS.put(kind.type(), this);
		}
	}

	public record Envelope(CustomPacketPayload payload) {
		@SuppressWarnings("unchecked")
		void encode(Channel channel, FriendlyByteBuf buf) {
			int i = channel.numbers.get(payload.type());
			buf.writeVarInt(i);
			((Kind<CustomPacketPayload>) channel.kinds.get(i)).codec().encode(buf, payload);
		}

		static Envelope decode(Channel channel, FriendlyByteBuf buf) {
			return new Envelope(channel.kinds.get(buf.readVarInt()).codec().decode(buf));
		}
	}

	// Creates the channels (from the mod constructor, after ModPayloads.init has declared the packets).
	public static void register() {
		Map<String, Channel> groups = new LinkedHashMap<>();
		for (Kind<?> k : TO_SERVER) groups.computeIfAbsent(k.group(), g -> new Channel(Blockflight.id(g))).add(k);
		for (Kind<?> k : TO_CLIENT) groups.computeIfAbsent(k.group(), g -> new Channel(Blockflight.id(g))).add(k);
		groups.values().forEach(channel -> {
			channel.simple = NetworkRegistry.ChannelBuilder.named(channel.id)
				.networkProtocolVersion(() -> PROTOCOL)
				.clientAcceptedVersions(NetworkRegistry.acceptMissingOr(PROTOCOL))
				.serverAcceptedVersions(NetworkRegistry.acceptMissingOr(PROTOCOL))
				.simpleChannel();
			channel.simple.messageBuilder(Envelope.class, 0)
				.encoder((envelope, buf) -> envelope.encode(channel, buf))
				.decoder(buf -> Envelope.decode(channel, buf))
				.consumerMainThread((envelope, context) -> handle(envelope.payload(), context.get().getDirection(), context.get().getSender()))
				.add();
		});
	}

	// The channel that this packet travels in.
	public static SimpleChannel channel(CustomPacketPayload.Type<?> type) {
		return CHANNELS.get(type).simple;
	}

	// Whether the other end of the connection has the mod, in a version that knows this packet. It says so in the list of its channels while it logs in.
	// Forge's isRemotePresent also believes the list a client sends after that, which repeats all of the server's channels, known or not.
	public static boolean canSend(Connection connection, CustomPacketPayload.Type<?> type) {
		Channel channel = CHANNELS.get(type);
		ConnectionData login = NetworkHooks.getConnectionData(connection);
		return login != null ? login.getChannels().containsKey(channel.id) : channel.simple.isRemotePresent(connection);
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
