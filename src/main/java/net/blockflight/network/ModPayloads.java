package net.blockflight.network;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.Blockflight;
import net.blockflight.radar.RadarTracks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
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

	/** Creative Warhead: the player set its type and blast power in the screen (0.6.0; replaces set_blast_power). */
	public record SetCreativeWarheadC2S(boolean offhand, int warheadType, int power) implements CustomPacketPayload {
		public static final Type<SetCreativeWarheadC2S> TYPE = new Type<>(Blockflight.id("set_creative_warhead"));
		public static final StreamCodec<FriendlyByteBuf, SetCreativeWarheadC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.offhand);
				buf.writeVarInt(p.warheadType);
				buf.writeVarInt(p.power);
			},
			buf -> new SetCreativeWarheadC2S(buf.readBoolean(), buf.readVarInt(), buf.readVarInt())
		);

		@Override
		public Type<SetCreativeWarheadC2S> type() {
			return TYPE;
		}
	}

	/** The pilot pressed Drop: release the dropper's next warhead (needs the payload armed). */
	public record DropC2S(int droneId) implements CustomPacketPayload {
		public static final Type<DropC2S> TYPE = new Type<>(Blockflight.id("drop"));
		public static final StreamCodec<FriendlyByteBuf, DropC2S> CODEC =
			StreamCodec.of((buf, p) -> buf.writeVarInt(p.droneId), buf -> new DropC2S(buf.readVarInt()));

		@Override
		public Type<DropC2S> type() {
			return TYPE;
		}
	}

	/**
	 * The drone being flown was destroyed (shot down, blown up, its warhead went off): the goggles show only static
	 * for a second before they come off. Sent just before {@link SessionEndS2C}.
	 */
	public record VideoLostS2C() implements CustomPacketPayload {
		public static final Type<VideoLostS2C> TYPE = new Type<>(Blockflight.id("video_lost"));
		public static final StreamCodec<FriendlyByteBuf, VideoLostS2C> CODEC = StreamCodec.of((buf, p) -> {
		}, buf -> new VideoLostS2C());

		@Override
		public Type<VideoLostS2C> type() {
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

	/**
	 * Vision "Flashlight": off, shining where the camera looks, or straight down (the down camera is on). Before 0.7.5
	 * {@code mode} was a boolean, on or off: the same byte, so older clients and servers still understand each other.
	 */
	public record DroneLightC2S(int droneId, int mode) implements CustomPacketPayload {
		public static final int OFF = 0;
		public static final int AHEAD = 1;
		public static final int DOWN = 2;
		public static final Type<DroneLightC2S> TYPE = new Type<>(Blockflight.id("drone_light"));
		public static final StreamCodec<FriendlyByteBuf, DroneLightC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.droneId);
				buf.writeByte(p.mode);
			},
			buf -> new DroneLightC2S(buf.readVarInt(), buf.readByte())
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

	/**
	 * Right after SessionStartS2C: the drone's battery charge and prop health as the server has them. Later in the flight (since
	 * 0.8.1): a shot has hit a prop; the pilot's game takes over the props that are worse than it thought.
	 */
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

	/**
	 * Every frame's hardware (0.6.1), JSON of FrameSpecs, sent next to the other rules on join and whenever they change.
	 * Drone entities fly it; a client that never gets it flies the defaults.
	 */
	public record FrameSpecsS2C(String json) implements CustomPacketPayload {
		public static final Type<FrameSpecsS2C> TYPE = new Type<>(Blockflight.id("frame_specs"));
		public static final StreamCodec<FriendlyByteBuf, FrameSpecsS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeUtf(p.json, MAX_RULES_JSON), buf -> new FrameSpecsS2C(buf.readUtf(MAX_RULES_JSON)));

		@Override
		public Type<FrameSpecsS2C> type() {
			return TYPE;
		}
	}

	/**
	 * Signal rules (0.7.1), sent next to the other rules on join and whenever they change: how much of a 400 mW VTX's
	 * signal one block of water takes (0..100 %). A client that never gets it uses the default (50 %).
	 */
	public record SignalRulesS2C(int waterLossPercent) implements CustomPacketPayload {
		public static final Type<SignalRulesS2C> TYPE = new Type<>(Blockflight.id("signal_rules"));
		public static final StreamCodec<FriendlyByteBuf, SignalRulesS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeVarInt(p.waterLossPercent), buf -> new SignalRulesS2C(buf.readVarInt()));

		@Override
		public Type<SignalRulesS2C> type() {
			return TYPE;
		}
	}

	/**
	 * The server asks whether this player's Freecam is off (0.9.4), on join and then every few seconds. {@code question} is a random number that the answer
	 * has to repeat.
	 */
	public record FreecamCheckS2C(long question) implements CustomPacketPayload {
		public static final Type<FreecamCheckS2C> TYPE = new Type<>(Blockflight.id("freecam_check"));
		public static final StreamCodec<FriendlyByteBuf, FreecamCheckS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeLong(p.question), buf -> new FreecamCheckS2C(buf.readLong()));

		@Override
		public Type<FreecamCheckS2C> type() {
			return TYPE;
		}
	}

	/** The answer to {@link FreecamCheckS2C}: whether Freecam is off, neither chosen nor in the air. Sent again when that changes. */
	public record FreecamAnswerC2S(long question, boolean off) implements CustomPacketPayload {
		public static final Type<FreecamAnswerC2S> TYPE = new Type<>(Blockflight.id("freecam_answer"));
		public static final StreamCodec<FriendlyByteBuf, FreecamAnswerC2S> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeLong(p.question);
				buf.writeBoolean(p.off);
			},
			buf -> new FreecamAnswerC2S(buf.readLong(), buf.readBoolean())
		);

		@Override
		public Type<FreecamAnswerC2S> type() {
			return TYPE;
		}
	}

	/**
	 * The conditions real drones fly under (0.10.0), sent next to the other rules on join and whenever they change. Fair play: everyone's drones have the real signal
	 * loss, static and wind ({@code windPercent} of the usual one) instead of what each pilot has set. Without this packet, the pilots' settings count.
	 */
	public record ConditionsS2C(boolean fairPlay, int windPercent) implements CustomPacketPayload {
		public static final Type<ConditionsS2C> TYPE = new Type<>(Blockflight.id("conditions"));
		public static final StreamCodec<FriendlyByteBuf, ConditionsS2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.fairPlay);
				buf.writeVarInt(p.windPercent);
			},
			buf -> new ConditionsS2C(buf.readBoolean(), buf.readVarInt())
		);

		@Override
		public Type<ConditionsS2C> type() {
			return TYPE;
		}
	}

	/** Client to server (0.10.0): the pilot has reset the drone (R). Where that brings a fresh pack and new props, a spool gets new fiber too. */
	public record RefillC2S(int droneId) implements CustomPacketPayload {
		public static final Type<RefillC2S> TYPE = new Type<>(Blockflight.id("refill"));
		public static final StreamCodec<FriendlyByteBuf, RefillC2S> CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.droneId), buf -> new RefillC2S(buf.readVarInt()));

		@Override
		public Type<RefillC2S> type() {
			return TYPE;
		}
	}

	/**
	 * What a radar display shows: the Portable Radar Map in the player's hand, or the Radar Screen at
	 * {@code display}. Contacts are relative to the radar; {@code range} is the edge of the scope in blocks.
	 */
	public record RadarS2C(BlockPos display, boolean handheld, int status, BlockPos radar, int range, List<RadarTracks.Contact> contacts)
		implements CustomPacketPayload {
		public static final int OK = 0;
		/** Not linked to a radar. */
		public static final int NO_RADAR = 1;
		/** Its radar can't be heard (gone, too far to be loaded, another dimension, radars are off). */
		public static final int NO_SIGNAL = 2;
		private static final int MAX_CONTACTS = 256;
		public static final Type<RadarS2C> TYPE = new Type<>(Blockflight.id("radar"));
		public static final StreamCodec<FriendlyByteBuf, RadarS2C> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBlockPos(p.display);
				buf.writeBoolean(p.handheld);
				buf.writeByte(p.status);
				buf.writeBlockPos(p.radar);
				buf.writeVarInt(p.range);
				writeContacts(buf, p.contacts);
			},
			buf -> {
				BlockPos display = buf.readBlockPos();
				boolean handheld = buf.readBoolean();
				int status = buf.readByte();
				BlockPos radar = buf.readBlockPos();
				int range = buf.readVarInt();
				return new RadarS2C(display, handheld, status, radar, range, readContacts(buf));
			}
		);

		static void writeContacts(FriendlyByteBuf buf, List<RadarTracks.Contact> contacts) {
			int n = Math.min(MAX_CONTACTS, contacts.size());
			buf.writeVarInt(n);
			for (int i = 0; i < n; i++) {
				RadarTracks.Contact c = contacts.get(i);
				buf.writeFloat(c.dx());
				buf.writeFloat(c.dz());
				buf.writeVarInt(c.height());
				buf.writeBoolean(c.friend());
			}
		}

		static List<RadarTracks.Contact> readContacts(FriendlyByteBuf buf) {
			int n = Math.min(MAX_CONTACTS, buf.readVarInt());
			List<RadarTracks.Contact> contacts = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				contacts.add(new RadarTracks.Contact(buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readBoolean()));
			}
			return contacts;
		}

		/** A display with no picture, and why. */
		public static RadarS2C blank(BlockPos display, boolean handheld, int status, BlockPos radar) {
			return new RadarS2C(display, handheld, status, radar, 0, List.of());
		}

		@Override
		public Type<RadarS2C> type() {
			return TYPE;
		}
	}

	/**
	 * What a Direction Finder in the player's hand hears (0.11.0), ten times a second: how loud the loudest radio is, in quarters of a dB from 1 on; 0: none. A
	 * server whose rules have finders off says {@link #OFF}.
	 */
	public record FinderS2C(int reading) implements CustomPacketPayload {
		private static final int OFF = 255;
		public static final Type<FinderS2C> TYPE = new Type<>(Blockflight.id("finder"));
		public static final StreamCodec<FriendlyByteBuf, FinderS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeByte(p.reading), buf -> new FinderS2C(buf.readUnsignedByte()));

		public static FinderS2C off() {
			return new FinderS2C(OFF);
		}

		public static FinderS2C of(double db) {
			return new FinderS2C(db <= 0 ? 0 : (int) Math.min(OFF - 1, 1 + Math.round(db * 4)));
		}

		/** Finders are off on this server. */
		public boolean isOff() {
			return reading == OFF;
		}

		/** How loud it is (dB), or -1 if there's nothing to hear. */
		public double db() {
			return reading == 0 || isOff() ? -1 : (reading - 1) / 4.0;
		}

		@Override
		public Type<FinderS2C> type() {
			return TYPE;
		}
	}

	/** How many drones with a warhead the player's own drone pilots around have (0.11.0), or -1 without a pilot. Sent whenever that changes. */
	public record PilotS2C(int armed) implements CustomPacketPayload {
		public static final Type<PilotS2C> TYPE = new Type<>(Blockflight.id("pilot"));
		public static final StreamCodec<FriendlyByteBuf, PilotS2C> CODEC =
			StreamCodec.of((buf, p) -> buf.writeVarInt(p.armed + 1), buf -> new PilotS2C(buf.readVarInt() - 1));

		@Override
		public Type<PilotS2C> type() {
			return TYPE;
		}
	}

	public static final int MAX_RULES_JSON = 8192;

	/** The pilot of a drone with a Scout Component switched to the camera under it, or back to the one in its nose (each flight begins with that). Since 0.12.0. */
	public record CameraDownC2S(int droneId, boolean down) implements CustomPacketPayload {
		public static final Type<CameraDownC2S> TYPE = new Type<>(Blockflight.id("camera_down"));
		public static final StreamCodec<FriendlyByteBuf, CameraDownC2S> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.droneId);
			buf.writeBoolean(p.down);
		}, buf -> new CameraDownC2S(buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<CameraDownC2S> type() {
			return TYPE;
		}
	}

	/** For the pilot of a drone with a Scout Component: the enemies it has marked, all of them. Since 0.12.0. */
	public record ScoutS2C(List<Find> finds) implements CustomPacketPayload {
		public static final int MAX = 64;
		public static final Type<ScoutS2C> TYPE = new Type<>(Blockflight.id("scout"));

		/** One of them: where they were (their feet) when they were last seen, how tall they are, and how many ticks ago that was. */
		public record Find(int entity, double x, double y, double z, float height, int ago) {
		}

		public static final StreamCodec<FriendlyByteBuf, ScoutS2C> CODEC = StreamCodec.of((buf, p) -> {
			int n = Math.min(MAX, p.finds.size());
			buf.writeVarInt(n);
			for (Find f : p.finds.subList(0, n)) {
				buf.writeVarInt(f.entity);
				buf.writeDouble(f.x);
				buf.writeDouble(f.y);
				buf.writeDouble(f.z);
				buf.writeFloat(f.height);
				buf.writeVarInt(f.ago);
			}
		}, buf -> {
			int n = Math.min(MAX, buf.readVarInt());
			List<Find> finds = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				finds.add(new Find(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readVarInt()));
			}
			return new ScoutS2C(finds);
		});

		@Override
		public Type<ScoutS2C> type() {
			return TYPE;
		}
	}

	/** An enemy that a scout has marked, on a radar's scope: where they were last seen, from its middle (blocks; x east, z south), and how many ticks ago. */
	public record Spot(float dx, float dz, int ago) {
		static final int MAX = 64;

		static void write(FriendlyByteBuf buf, List<Spot> spots) {
			int n = Math.min(MAX, spots.size());
			buf.writeVarInt(n);
			for (Spot s : spots.subList(0, n)) {
				buf.writeFloat(s.dx);
				buf.writeFloat(s.dz);
				buf.writeVarInt(s.ago);
			}
		}

		static List<Spot> read(FriendlyByteBuf buf) {
			int n = Math.min(MAX, buf.readVarInt());
			List<Spot> spots = new ArrayList<>(n);
			for (int i = 0; i < n; i++) spots.add(new Spot(buf.readFloat(), buf.readFloat(), buf.readVarInt()));
			return spots;
		}
	}

	/** What belongs on a map's or a screen's radar picture beside the drones ({@link RadarS2C}, which has to stay as it is for older games): the enemies that scouts have marked. Since 0.12.0. */
	public record SpotsS2C(BlockPos display, boolean handheld, List<Spot> spots) implements CustomPacketPayload {
		public static final Type<SpotsS2C> TYPE = new Type<>(Blockflight.id("spots"));
		public static final StreamCodec<FriendlyByteBuf, SpotsS2C> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeBlockPos(p.display);
			buf.writeBoolean(p.handheld);
			Spot.write(buf, p.spots);
		}, buf -> new SpotsS2C(buf.readBlockPos(), buf.readBoolean(), Spot.read(buf)));

		@Override
		public Type<SpotsS2C> type() {
			return TYPE;
		}
	}

	/**
	 * What a Handheld Radar shows to whoever holds it. Everything is from the place {@code x, z}, near them: they move on while the picture stays. Since 0.12.0.
	 *
	 * @param range 0: they're off on this server
	 */
	public record HandheldRadarS2C(int range, int x, int z, List<RadarTracks.Contact> contacts, List<Spot> spots) implements CustomPacketPayload {
		public static final Type<HandheldRadarS2C> TYPE = new Type<>(Blockflight.id("handheld_radar"));
		public static final StreamCodec<FriendlyByteBuf, HandheldRadarS2C> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.range);
			buf.writeInt(p.x);
			buf.writeInt(p.z);
			RadarS2C.writeContacts(buf, p.contacts);
			Spot.write(buf, p.spots);
		}, buf -> new HandheldRadarS2C(buf.readVarInt(), buf.readInt(), buf.readInt(), RadarS2C.readContacts(buf), Spot.read(buf)));

		@Override
		public Type<HandheldRadarS2C> type() {
			return TYPE;
		}
	}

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

	/** Declares every packet. */
	public static void init() {
		Net.toServer(EnterFpvC2S.TYPE, EnterFpvC2S.CODEC);
		Net.toServer(ExitFpvC2S.TYPE, ExitFpvC2S.CODEC);
		Net.toServer(QuickDeployC2S.TYPE, QuickDeployC2S.CODEC);
		Net.toServer(BeepC2S.TYPE, BeepC2S.CODEC);
		Net.toServer(DroneStateC2S.TYPE, DroneStateC2S.CODEC);
		Net.toServer(DetonateC2S.TYPE, DetonateC2S.CODEC);
		Net.toServer(ArmPayloadC2S.TYPE, ArmPayloadC2S.CODEC);
		Net.toServer(SetCreativeWarheadC2S.TYPE, SetCreativeWarheadC2S.CODEC);
		Net.toServer(DropC2S.TYPE, DropC2S.CODEC);
		Net.toServer(DroneLightC2S.TYPE, DroneLightC2S.CODEC);
		Net.toServer(DroneWearC2S.TYPE, DroneWearC2S.CODEC);
		Net.toServer(VideoC2S.TYPE, VideoC2S.CODEC);
		Net.toServer(RulesRequestC2S.TYPE, RulesRequestC2S.CODEC);
		Net.toServer(SetRulesC2S.TYPE, SetRulesC2S.CODEC);

		Net.toClient(SessionStartS2C.TYPE, SessionStartS2C.CODEC);
		Net.toClient(SessionEndS2C.TYPE, SessionEndS2C.CODEC);
		Net.toClient(ServerRulesS2C.TYPE, ServerRulesS2C.CODEC);
		Net.toClient(DroneWearS2C.TYPE, DroneWearS2C.CODEC);
		Net.toClient(ServerRules2S2C.TYPE, ServerRules2S2C.CODEC);
		Net.toClient(RulesS2C.TYPE, RulesS2C.CODEC);
		Net.toClient(VideoLostS2C.TYPE, VideoLostS2C.CODEC);
		Net.toClient(FrameSpecsS2C.TYPE, FrameSpecsS2C.CODEC);
		Net.toClient(SignalRulesS2C.TYPE, SignalRulesS2C.CODEC);
		Net.toClient(RadarS2C.TYPE, RadarS2C.CODEC);

		// New packets go down here, each version's after a line like this one.
		Net.since("0.9.4");
		Net.toServer(FreecamAnswerC2S.TYPE, FreecamAnswerC2S.CODEC);
		Net.toClient(FreecamCheckS2C.TYPE, FreecamCheckS2C.CODEC);

		Net.since("0.10.0");
		Net.toClient(ConditionsS2C.TYPE, ConditionsS2C.CODEC);
		Net.toServer(RefillC2S.TYPE, RefillC2S.CODEC);

		Net.since("0.11.0");
		Net.toClient(FinderS2C.TYPE, FinderS2C.CODEC);
		Net.toClient(PilotS2C.TYPE, PilotS2C.CODEC);

		Net.since("0.12.0");
		Net.toServer(CameraDownC2S.TYPE, CameraDownC2S.CODEC);
		Net.toClient(ScoutS2C.TYPE, ScoutS2C.CODEC);
		Net.toClient(SpotsS2C.TYPE, SpotsS2C.CODEC);
		Net.toClient(HandheldRadarS2C.TYPE, HandheldRadarS2C.CODEC);
	}
}
