package net.blockflight.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.blockflight.Blockflight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** All custom packets. C2S = client to server, S2C = server to client. */
public final class ModPayloads {
	private ModPayloads() {
	}

	/** Ask to start flying. droneId = -1 lets the server pick (linked radio, else nearest own drone). */
	public record EnterFpvC2S(int droneId) implements CustomPacketPayload {
		public static final Type<EnterFpvC2S> TYPE = new Type<>(Blockflight.id("enter_fpv"));
		public static final StreamCodec<FriendlyByteBuf, EnterFpvC2S> CODEC =
			StreamCodec.of((buf, p) -> buf.writeVarInt(p.droneId), buf -> new EnterFpvC2S(buf.readVarInt()));

		@Override
		public Type<EnterFpvC2S> type() {
			return TYPE;
		}
	}

	public record ExitFpvC2S() implements CustomPacketPayload {
		public static final Type<ExitFpvC2S> TYPE = new Type<>(Blockflight.id("exit_fpv"));
		public static final StreamCodec<FriendlyByteBuf, ExitFpvC2S> CODEC = StreamCodec.unit(new ExitFpvC2S());

		@Override
		public Type<ExitFpvC2S> type() {
			return TYPE;
		}
	}

	/** Spawn (or recall) your drone in front of you and start flying it. */
	public record QuickDeployC2S() implements CustomPacketPayload {
		public static final Type<QuickDeployC2S> TYPE = new Type<>(Blockflight.id("quick_deploy"));
		public static final StreamCodec<FriendlyByteBuf, QuickDeployC2S> CODEC = StreamCodec.unit(new QuickDeployC2S());

		@Override
		public Type<QuickDeployC2S> type() {
			return TYPE;
		}
	}

	public record BeepC2S() implements CustomPacketPayload {
		public static final Type<BeepC2S> TYPE = new Type<>(Blockflight.id("beep"));
		public static final StreamCodec<FriendlyByteBuf, BeepC2S> CODEC = StreamCodec.unit(new BeepC2S());

		@Override
		public Type<BeepC2S> type() {
			return TYPE;
		}
	}

	/** Set the blast power (1..500) of the Creative Kamikaze Drone in the main hand (or the off hand). */
	public record SetBlastPowerC2S(boolean offhand, int power) implements CustomPacketPayload {
		public static final Type<SetBlastPowerC2S> TYPE = new Type<>(Blockflight.id("set_blast_power"));
		public static final StreamCodec<FriendlyByteBuf, SetBlastPowerC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.offhand);
				buf.writeVarInt(p.power);
			},
			buf -> new SetBlastPowerC2S(buf.readBoolean(), buf.readVarInt())
		);

		@Override
		public Type<SetBlastPowerC2S> type() {
			return TYPE;
		}
	}

	/**
	 * The pilot's authoritative drone state, sent every client tick while it changes (and once a second while it
	 * doesn't). Position is the physics center.
	 */
	public record DroneStateC2S(
		int droneId,
		double x, double y, double z,
		float vx, float vy, float vz,
		float qx, float qy, float qz, float qw,
		float motor,
		boolean armed
	) implements CustomPacketPayload {
		public static final Type<DroneStateC2S> TYPE = new Type<>(Blockflight.id("drone_state"));
		public static final StreamCodec<FriendlyByteBuf, DroneStateC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeDouble(p.x);
				buf.writeDouble(p.y);
				buf.writeDouble(p.z);
				buf.writeFloat(p.vx);
				buf.writeFloat(p.vy);
				buf.writeFloat(p.vz);
				buf.writeFloat(p.qx);
				buf.writeFloat(p.qy);
				buf.writeFloat(p.qz);
				buf.writeFloat(p.qw);
				buf.writeFloat(p.motor);
				buf.writeBoolean(p.armed);
			},
			buf -> new DroneStateC2S(
				buf.readVarInt(),
				buf.readDouble(), buf.readDouble(), buf.readDouble(),
				buf.readFloat(), buf.readFloat(), buf.readFloat(),
				buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
				buf.readFloat(),
				buf.readBoolean()
			)
		);

		@Override
		public Type<DroneStateC2S> type() {
			return TYPE;
		}
	}

	/**
	 * Kamikaze drone: the pilot's client says the armed payload went off (impact fuse or Detonate), at the given
	 * physics-center position.
	 */
	public record DetonateC2S(int droneId, double x, double y, double z) implements CustomPacketPayload {
		public static final Type<DetonateC2S> TYPE = new Type<>(Blockflight.id("detonate"));
		public static final StreamCodec<FriendlyByteBuf, DetonateC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeDouble(p.x);
				buf.writeDouble(p.y);
				buf.writeDouble(p.z);
			},
			buf -> new DetonateC2S(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble())
		);

		@Override
		public Type<DetonateC2S> type() {
			return TYPE;
		}
	}

	/**
	 * Kamikaze drone: the pilot armed the payload or made it safe. Lets the server set the payload off if the drone is
	 * shot down while armed.
	 */
	public record ArmPayloadC2S(int droneId, boolean armed) implements CustomPacketPayload {
		public static final Type<ArmPayloadC2S> TYPE = new Type<>(Blockflight.id("arm_payload"));
		public static final StreamCodec<FriendlyByteBuf, ArmPayloadC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeBoolean(p.armed);
			},
			buf -> new ArmPayloadC2S(buf.readVarInt(), buf.readBoolean())
		);

		@Override
		public Type<ArmPayloadC2S> type() {
			return TYPE;
		}
	}

	/** Vision "Drone light": the pilot wants a light that moves with the drone (or no longer wants it). */
	public record DroneLightC2S(int droneId, boolean on) implements CustomPacketPayload {
		public static final Type<DroneLightC2S> TYPE = new Type<>(Blockflight.id("drone_light"));
		public static final StreamCodec<FriendlyByteBuf, DroneLightC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeBoolean(p.on);
			},
			buf -> new DroneLightC2S(buf.readVarInt(), buf.readBoolean())
		);

		@Override
		public Type<DroneLightC2S> type() {
			return TYPE;
		}
	}

	/**
	 * The pilot's battery charge (0..1), prop health (4 x 0..1) and pack voltage, sent when they change. The server keeps
	 * them on the drone (survival pilots can only use them up, see ServerConfig.persistentWear), and shows the voltage
	 * to people watching the video.
	 */
	public record DroneWearC2S(int droneId, float charge, float[] props, float voltage) implements CustomPacketPayload {
		public static final Type<DroneWearC2S> TYPE = new Type<>(Blockflight.id("drone_wear"));
		public static final StreamCodec<FriendlyByteBuf, DroneWearC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeFloat(p.charge);
				writeProps(buf, p.props);
				buf.writeFloat(p.voltage);
			},
			buf -> new DroneWearC2S(buf.readVarInt(), buf.readFloat(), readProps(buf), buf.readFloat())
		);

		@Override
		public Type<DroneWearC2S> type() {
			return TYPE;
		}
	}

	/**
	 * The pilot's video transmitter: channel (0..7 = R1..R8) and the camera's uptilt and horizontal FOV, so people
	 * watching see what the pilot sees.
	 */
	public record VideoC2S(int droneId, int channel, float cameraAngle, float fov) implements CustomPacketPayload {
		public static final Type<VideoC2S> TYPE = new Type<>(Blockflight.id("video"));
		public static final StreamCodec<FriendlyByteBuf, VideoC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeVarInt(p.channel);
				buf.writeFloat(p.cameraAngle);
				buf.writeFloat(p.fov);
			},
			buf -> new VideoC2S(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat())
		);

		@Override
		public Type<VideoC2S> type() {
			return TYPE;
		}
	}

	/** Server Rules screen: send me the rules. */
	public record RulesRequestC2S() implements CustomPacketPayload {
		public static final Type<RulesRequestC2S> TYPE = new Type<>(Blockflight.id("rules_request"));
		public static final StreamCodec<FriendlyByteBuf, RulesRequestC2S> CODEC = StreamCodec.unit(new RulesRequestC2S());

		@Override
		public Type<RulesRequestC2S> type() {
			return TYPE;
		}
	}

	/** Server Rules screen: save these rules (JSON of ServerConfig). Only for the host and operators. */
	public record SetRulesC2S(String json) implements CustomPacketPayload {
		public static final Type<SetRulesC2S> TYPE = new Type<>(Blockflight.id("set_rules"));
		public static final StreamCodec<FriendlyByteBuf, SetRulesC2S> CODEC =
			StreamCodec.of((buf, p) -> buf.writeUtf(p.json, MAX_RULES_JSON), buf -> new SetRulesC2S(buf.readUtf(MAX_RULES_JSON)));

		@Override
		public Type<SetRulesC2S> type() {
			return TYPE;
		}
	}

	/** The server accepted a pilot; the client switches its camera to the drone. */
	public record SessionStartS2C(int droneId, double homeX, double homeY, double homeZ, float homeYaw, int maxRange) implements CustomPacketPayload {
		public static final Type<SessionStartS2C> TYPE = new Type<>(Blockflight.id("session_start"));
		public static final StreamCodec<FriendlyByteBuf, SessionStartS2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeDouble(p.homeX);
				buf.writeDouble(p.homeY);
				buf.writeDouble(p.homeZ);
				buf.writeFloat(p.homeYaw);
				buf.writeVarInt(p.maxRange);
			},
			buf -> new SessionStartS2C(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readVarInt())
		);

		@Override
		public Type<SessionStartS2C> type() {
			return TYPE;
		}
	}

	/** The server ended (or refused) a session. reason is a translation key. */
	public record SessionEndS2C(String reason) implements CustomPacketPayload {
		public static final Type<SessionEndS2C> TYPE = new Type<>(Blockflight.id("session_end"));
		public static final StreamCodec<FriendlyByteBuf, SessionEndS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeUtf(p.reason), buf -> new SessionEndS2C(buf.readUtf()));

		@Override
		public Type<SessionEndS2C> type() {
			return TYPE;
		}
	}

	/** Right after SessionStartS2C: the drone's battery charge and prop health as the server has them. */
	public record DroneWearS2C(int droneId, float charge, float[] props) implements CustomPacketPayload {
		public static final Type<DroneWearS2C> TYPE = new Type<>(Blockflight.id("drone_wear_start"));
		public static final StreamCodec<FriendlyByteBuf, DroneWearS2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeFloat(p.charge);
				writeProps(buf, p.props);
			},
			buf -> new DroneWearS2C(buf.readVarInt(), buf.readFloat(), readProps(buf))
		);

		@Override
		public Type<DroneWearS2C> type() {
			return TYPE;
		}
	}

	/**
	 * More server rules (0.4.0), sent on join and whenever they change, next to ServerRulesS2C. maxRange is the control
	 * range in blocks.
	 */
	public record ServerRules2S2C(boolean allowSpectating, boolean allowGpsRescue, boolean persistentWear, boolean requireGoggles,
		int maxRange) implements CustomPacketPayload {
		public static final Type<ServerRules2S2C> TYPE = new Type<>(Blockflight.id("server_rules_2"));
		public static final StreamCodec<FriendlyByteBuf, ServerRules2S2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.allowSpectating);
				buf.writeBoolean(p.allowGpsRescue);
				buf.writeBoolean(p.persistentWear);
				buf.writeBoolean(p.requireGoggles);
				buf.writeVarInt(p.maxRange);
			},
			buf -> new ServerRules2S2C(buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt())
		);

		@Override
		public Type<ServerRules2S2C> type() {
			return TYPE;
		}
	}

	/** Server Rules screen: the rules (JSON of ServerConfig), and whether this player may change them. */
	public record RulesS2C(String json, boolean canEdit) implements CustomPacketPayload {
		public static final Type<RulesS2C> TYPE = new Type<>(Blockflight.id("rules"));
		public static final StreamCodec<FriendlyByteBuf, RulesS2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.json, MAX_RULES_JSON);
				buf.writeBoolean(p.canEdit);
			},
			buf -> new RulesS2C(buf.readUtf(MAX_RULES_JSON), buf.readBoolean())
		);

		@Override
		public Type<RulesS2C> type() {
			return TYPE;
		}
	}

	/** Sent on join by servers that run the mod. */
	public record ServerRulesS2C(boolean allowFreecam) implements CustomPacketPayload {
		public static final Type<ServerRulesS2C> TYPE = new Type<>(Blockflight.id("server_rules"));
		public static final StreamCodec<FriendlyByteBuf, ServerRulesS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeBoolean(p.allowFreecam), buf -> new ServerRulesS2C(buf.readBoolean()));

		@Override
		public Type<ServerRulesS2C> type() {
			return TYPE;
		}
	}

	public static final int MAX_RULES_JSON = 8192;

	private static void writeProps(FriendlyByteBuf buf, float[] props) {
		for (int i = 0; i < 4; i++) {
			buf.writeFloat(i < props.length ? props[i] : 1F);
		}
	}

	private static float[] readProps(FriendlyByteBuf buf) {
		float[] props = new float[4];
		for (int i = 0; i < 4; i++) {
			props[i] = buf.readFloat();
		}
		return props;
	}

	public static void init() {
		//? if >=26.1 {
		PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s = PayloadTypeRegistry.serverboundPlay();
		//?} else {
		/*PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s = PayloadTypeRegistry.playC2S();
		*///?}
		c2s.register(EnterFpvC2S.TYPE, EnterFpvC2S.CODEC);
		c2s.register(ExitFpvC2S.TYPE, ExitFpvC2S.CODEC);
		c2s.register(QuickDeployC2S.TYPE, QuickDeployC2S.CODEC);
		c2s.register(BeepC2S.TYPE, BeepC2S.CODEC);
		c2s.register(DroneStateC2S.TYPE, DroneStateC2S.CODEC);
		c2s.register(DetonateC2S.TYPE, DetonateC2S.CODEC);
		c2s.register(ArmPayloadC2S.TYPE, ArmPayloadC2S.CODEC);
		c2s.register(SetBlastPowerC2S.TYPE, SetBlastPowerC2S.CODEC);
		c2s.register(DroneLightC2S.TYPE, DroneLightC2S.CODEC);
		c2s.register(DroneWearC2S.TYPE, DroneWearC2S.CODEC);
		c2s.register(VideoC2S.TYPE, VideoC2S.CODEC);
		c2s.register(RulesRequestC2S.TYPE, RulesRequestC2S.CODEC);
		c2s.register(SetRulesC2S.TYPE, SetRulesC2S.CODEC);

		//? if >=26.1 {
		PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c = PayloadTypeRegistry.clientboundPlay();
		//?} else {
		/*PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c = PayloadTypeRegistry.playS2C();
		*///?}
		s2c.register(SessionStartS2C.TYPE, SessionStartS2C.CODEC);
		s2c.register(SessionEndS2C.TYPE, SessionEndS2C.CODEC);
		s2c.register(ServerRulesS2C.TYPE, ServerRulesS2C.CODEC);
		s2c.register(DroneWearS2C.TYPE, DroneWearS2C.CODEC);
		s2c.register(ServerRules2S2C.TYPE, ServerRules2S2C.CODEC);
		s2c.register(RulesS2C.TYPE, RulesS2C.CODEC);
	}
}
