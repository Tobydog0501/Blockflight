package net.blockflight.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.blockflight.Blockflight;
import net.blockflight.block.AntennaMastBlock;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.CreativeWarheadItem;
import net.blockflight.npc.DronePilots;
import net.blockflight.npc.VillagerPilots;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.Frame;
import net.blockflight.physics.FrameSpecs;
import net.blockflight.item.RadioItem;
import net.blockflight.network.Net;
import net.blockflight.network.ModPayloads.ArmPayloadC2S;
import net.blockflight.network.ModPayloads.BeepC2S;
import net.blockflight.network.ModPayloads.CameraDownC2S;
import net.blockflight.network.ModPayloads.ConditionsS2C;
import net.blockflight.network.ModPayloads.DetonateC2S;
import net.blockflight.network.ModPayloads.DropC2S;
import net.blockflight.network.ModPayloads.DroneLightC2S;
import net.blockflight.network.ModPayloads.DroneStateC2S;
import net.blockflight.network.ModPayloads.DroneWearC2S;
import net.blockflight.network.ModPayloads.DroneWearS2C;
import net.blockflight.network.ModPayloads.RefillC2S;
import net.blockflight.network.ModPayloads.RulesRequestC2S;
import net.blockflight.network.ModPayloads.FrameSpecsS2C;
import net.blockflight.network.ModPayloads.FreecamAnswerC2S;
import net.blockflight.network.ModPayloads.RulesS2C;
import net.blockflight.network.ModPayloads.ServerRules2S2C;
import net.blockflight.network.ModPayloads.SetRulesC2S;
import net.blockflight.network.ModPayloads.VideoC2S;
import net.blockflight.network.ModPayloads.EnterFpvC2S;
import net.blockflight.network.ModPayloads.ExitFpvC2S;
import net.blockflight.network.ModPayloads.QuickDeployC2S;
import net.blockflight.network.ModPayloads.ServerRulesS2C;
import net.blockflight.network.ModPayloads.SignalRulesS2C;
import net.blockflight.network.ModPayloads.SessionEndS2C;
import net.blockflight.network.ModPayloads.SessionStartS2C;
import net.blockflight.network.ModPayloads.SetCreativeWarheadC2S;
import net.blockflight.network.ModPayloads.VideoLostS2C;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
//? if >=1.21.11 {
import net.minecraft.server.permissions.Permissions;
//?}
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
//? if >=1.21.11 {
import net.minecraft.world.entity.EntitySpawnReason;
//?}
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

/** Server-side bookkeeping of who is flying which drone, plus validation of pilot packets. */
public final class PilotSessions {
	private record Session(UUID droneUuid, int droneId, Jamming.Nearby jammers) {
	}

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	/** Extra slack on top of the range limit before the server forces a failsafe. */
	private static final int RANGE_SLACK = 24;
	/** How far (blocks) a reported detonation point may be from where the server last saw the drone. */
	private static final double DETONATE_SLACK = 16;

	/** A drone that's this far (blocks) from where it was a tick ago hasn't flown there: its pilot reset it. */
	private static final double JUMP = 8;

	/** A pilot holds the radio this far (blocks) below their eyes. */
	private static final double RADIO_DOWN = 0.4;

	/** The chunk that each pilot's drone was in when what's sent to them was last looked at. */
	private static final Map<UUID, Long> LOOKED_FROM = new HashMap<>();

	/** Drones let go of in the air, until they come to rest: a radar still sees them fall. */
	private static final Set<UUID> FALLING = new HashSet<>();
	/** A drone with its motors off that moves slower than this (blocks per tick, 1 m/s) isn't in the air. */
	private static final double MOVING = 0.05;

	private PilotSessions() {
	}

	public static void init() {
		Net.receive(EnterFpvC2S.TYPE, (p, player) -> enter(player, p.droneId()));
		Net.receive(ExitFpvC2S.TYPE, (p, player) -> end(player, null));
		Net.receive(QuickDeployC2S.TYPE, (p, player) -> quickDeploy(player));
		Net.receive(BeepC2S.TYPE, (p, player) -> beep(player));
		Net.receive(DroneStateC2S.TYPE, (p, player) -> state(player, p));
		Net.receive(DetonateC2S.TYPE, (p, player) -> detonate(player, p));
		Net.receive(ArmPayloadC2S.TYPE, (p, player) -> armPayload(player, p));
		Net.receive(DroneLightC2S.TYPE, (p, player) -> droneLight(player, p));
		Net.receive(DroneWearC2S.TYPE, (p, player) -> wear(player, p));
		Net.receive(VideoC2S.TYPE, (p, player) -> video(player, p));
		Net.receive(RulesRequestC2S.TYPE, (p, player) -> sendRulesJson(player));
		Net.receive(SetRulesC2S.TYPE, (p, player) -> setRules(player, p.json()));
		Net.receive(SetCreativeWarheadC2S.TYPE, (p, player) -> CreativeWarheadItem.set(
			player, p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, WarheadType.byOrdinal(p.warheadType()), p.power()));
		Net.receive(DropC2S.TYPE, (p, player) -> drop(player, p));
		Net.receive(RefillC2S.TYPE, (p, player) -> refill(player, p));
		Net.receive(FreecamAnswerC2S.TYPE, (p, player) -> FreecamCheck.onAnswer(player, p));
		Net.receive(CameraDownC2S.TYPE, (p, player) -> {
			DroneEntity drone = sessionDrone(player, p.droneId());
			if (drone != null) Scouts.camera(drone, p);
		});
	}

	// Loader events (wired up in BlockflightFabric / BlockflightNeoForge).

	public static void onJoin(ServerPlayer player) {
		sendRules(player);
		FreecamCheck.onJoin(player);
	}

	public static void onDisconnect(ServerPlayer player) {
		end(player, null);
		LOOKED_FROM.remove(player.getUUID());
		FreecamCheck.onDisconnect(player);
		VillagerPilots.onDisconnect(player);
	}

	public static void onServerTick(MinecraftServer server) {
		tick(server);
		ThermobaricBlasts.tick(server);
		Scouts.tick(server);
		RadarFeeds.tick(server);
		HandheldRadars.tick(server);
		DirectionFinder.tick(server);
		Fibers.tick(server);
		DronePilots.tick(server);
		FreecamCheck.tick(server);
	}

	/**
	 * Flies this server's frame hardware. Already set when the config loaded, but in singleplayer the client shares
	 * FrameSpecs and puts the defaults back when it leaves a world, so a second world needs it set again.
	 */
	public static void onServerStarting(MinecraftServer server) {
		FrameSpecs.set(ServerConfig.get().frames);
		RadarBlockEntity.clearCache();
		Jamming.clearCache();
	}

	/** Lets go of every drone before the world is saved, so no flashlight is left behind in it. */
	public static void onServerStopping(MinecraftServer server) {
		SESSIONS.values().forEach(s -> releaseDrone(server, s));
		DronePilots.onServerStopping();
	}

	public static void onServerStopped(MinecraftServer server) {
		SESSIONS.clear();
		LOOKED_FROM.clear();
		FALLING.clear();
		ThermobaricBlasts.clear();
		Scouts.clear();
		HandheldRadars.clear();
		Fibers.clear();
		DronePilots.clear();
		FreecamCheck.clear();
	}

	/** Whether anyone on the server is flying a drone right now, or a player's pilot is (cheap; mobs check it before looking for drones). */
	public static boolean anyoneFlying() {
		return !SESSIONS.isEmpty() || DronePilots.friendlyFlying();
	}

	/** Whether this player is flying a drone: with the goggles on, or at least with the radio in their hands. */
	static boolean flies(ServerPlayer player) {
		return SESSIONS.containsKey(player.getUUID());
	}

	/** The drones that players and their pilots are flying in this level. */
	public static List<DroneEntity> flownDrones(ServerLevel level) {
		List<DroneEntity> drones = new ArrayList<>(SESSIONS.size());
		for (Session session : SESSIONS.values()) {
			if (level.getEntity(session.droneUuid) instanceof DroneEntity d && d.isPiloted() && !d.isRemoved()) {
				drones.add(d);
			}
		}
		DronePilots.addFlown(level, true, drones);
		return drones;
	}

	/**
	 * The drones in the air in this level, as a radar would notice them: props turning, or moving. Flown ones, and ones
	 * whose pilot left the goggles in mid-air until they come to rest. A Freecam rig is never one of them: it only
	 * exists on its pilot's client.
	 */
	public static List<DroneEntity> airborneDrones(ServerLevel level) {
		List<DroneEntity> drones = new ArrayList<>();
		DronePilots.addFlown(level, false, drones);
		for (Session session : SESSIONS.values()) {
			addAirborne(level, session.droneUuid, drones);
		}
		for (UUID id : FALLING) {
			addAirborne(level, id, drones);
		}
		return drones;
	}

	/** A drone in the air that nobody flies any more. */
	public static void falls(DroneEntity drone) {
		FALLING.add(drone.getUUID());
	}

	private static void addAirborne(ServerLevel level, UUID id, List<DroneEntity> drones) {
		if (level.getEntity(id) instanceof DroneEntity d && !d.isRemoved()
			&& (d.isArmed() || d.getDeltaMovement().lengthSqr() > MOVING * MOVING)) {
			drones.add(d);
		}
	}

	/** The radios of the players who are flying in this level: at the mast that theirs is linked to if they're near it, else in their hands. */
	static void addTransmitters(ServerLevel level, List<Transmitters.Transmitter> to) {
		for (Map.Entry<UUID, Session> e : SESSIONS.entrySet()) {
			ServerPlayer pilot = level.getServer().getPlayerList().getPlayer(e.getKey());
			if (pilot == null || level(pilot) != level || !(level.getEntity(e.getValue().droneUuid) instanceof DroneEntity drone) || drone.onFiber()) {
				continue;
			}
			Vec3 mast = AntennaMastBlock.linked(level, RadioItem.activeRadio(pilot), pilot.getEyePosition());
			to.add(new Transmitters.Transmitter(mast != null ? mast : pilot.getEyePosition().subtract(0, RADIO_DOWN, 0), pilot.getUUID(), pilot.getId()));
		}
	}

	/** Forgets the let-go drones that have come to rest, are being flown again, or are gone. */
	private static void tickFalling(MinecraftServer server) {
		FALLING.removeIf(id -> {
			for (ServerLevel level : server.getAllLevels()) {
				if (level.getEntity(id) instanceof DroneEntity d) {
					return d.isRemoved() || d.isFlown() || d.isResting();
				}
			}
			return true;
		});
	}

	/** The rules clients need to know (every rule payload). */
	private static void sendRules(ServerPlayer player) {
		ServerConfig cfg = ServerConfig.get();
		if (Net.canSend(player, ServerRulesS2C.TYPE)) {
			Net.send(player, new ServerRulesS2C(cfg.allowFreecam));
		}
		if (Net.canSend(player, ServerRules2S2C.TYPE)) {
			Net.send(player, new ServerRules2S2C(cfg.allowSpectating, cfg.allowGpsRescue, cfg.persistentWear,
				cfg.requireGoggles, maxRange(level(player).getServer())));
		}
		if (Net.canSend(player, FrameSpecsS2C.TYPE)) {
			Net.send(player, new FrameSpecsS2C(FrameSpecs.toJson(cfg.frames)));
		}
		if (Net.canSend(player, SignalRulesS2C.TYPE)) {
			Net.send(player, new SignalRulesS2C(cfg.waterSignalLossPercent));
		}
		if (Net.canSend(player, ConditionsS2C.TYPE)) {
			Net.send(player, new ConditionsS2C(cfg.fairPlay, cfg.windPercent));
		}
	}

	/** Whether a player may change the server rules: the singleplayer/LAN host, or an operator. */
	public static boolean canEditRules(ServerPlayer player) {
		//? if >=1.21.11 {
		return isHost(player) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
		//?} else {
		/*return isHost(player) || player.hasPermissions(2);
		*///?}
	}

	/** Whether this is the player whose game runs the server: singleplayer, or the host of a LAN world. */
	static boolean isHost(ServerPlayer player) {
		MinecraftServer server = level(player).getServer();
		//? if >=1.21.11 {
		return server.isSingleplayerOwner(player.nameAndId());
		//?} else {
		/*return server.isSingleplayerOwner(player.getGameProfile());
		*///?}
	}

	/** The server level the player is in. */
	private static ServerLevel level(ServerPlayer player) {
		//? if >=1.21.11 {
		return player.level();
		//?} else {
		/*return player.serverLevel();
		*///?}
	}

	private static void sendRulesJson(ServerPlayer player) {
		Net.send(player, new RulesS2C(ServerConfig.get().toJson(), canEditRules(player)));
	}

	/** The Server Rules screen saved new rules: check, save, and tell everyone. */
	private static void setRules(ServerPlayer player, String json) {
		if (!canEditRules(player)) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.rules_denied"));
			sendRulesJson(player);
			return;
		}
		if (!ServerConfig.replaceAndSave(json)) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.rules_invalid"));
		} else {
			Blockflight.LOGGER.info("{} changed the Blockflight server rules", player.getName().getString());
		}
		rulesChanged(level(player).getServer());
		sendRulesJson(player);
	}

	/** Tells everyone the rules as they are now. */
	public static void rulesChanged(MinecraftServer server) {
		server.getPlayerList().getPlayers().forEach(PilotSessions::sendRules);
		FreecamCheck.askAgain();
	}

	/** Horizontal control range in blocks for this server. */
	public static int maxRange(MinecraftServer server) {
		int view = server.getPlayerList().getViewDistance();
		int range = Math.max(32, (view - 1) * 16);
		int cap = ServerConfig.get().maxRangeBlocks;
		return cap > 0 ? Math.min(range, cap) : range;
	}

	private static double horizontalDistance(Entity a, Entity b) {
		double dx = a.getX() - b.getX();
		double dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	// ------------------------------------------------------------------ entering

	private static void enter(ServerPlayer player, int droneId) {
		end(player, null);
		ServerLevel level = level(player);
		DroneEntity drone = null;
		if (droneId >= 0 && level.getEntity(droneId) instanceof DroneEntity d) {
			drone = d;
		}
		if (drone == null) {
			drone = findDefaultDrone(player);
		}
		if (drone == null) {
			refuse(player, "message.blockflight.no_drone");
			return;
		}
		String problem = checkCanFly(player, drone);
		if (problem != null) {
			refuse(player, problem);
			return;
		}
		start(player, drone);
	}

	private static @Nullable String checkCanFly(ServerPlayer player, DroneEntity drone) {
		ServerConfig cfg = ServerConfig.get();
		if (drone.isFlown() && !player.getUUID().equals(drone.getPilot())) {
			return "message.blockflight.drone_busy";
		}
		if (!cfg.allowFlyingOthersDrones && !drone.canBeFlownBy(player)) {
			return "message.blockflight.not_your_drone";
		}
		if (!player.isCreative() && !player.isSpectator()) {
			if (cfg.requireGoggles && !player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES)) {
				return "message.blockflight.need_goggles";
			}
			if (cfg.requireRadio && RadioItem.activeRadio(player) == null) {
				return "message.blockflight.need_radio";
			}
		}
		if (horizontalDistance(player, drone) > maxRange(level(player).getServer())) {
			return "message.blockflight.out_of_range";
		}
		if (Fibers.outOfReach(player, drone)) {
			return "message.blockflight.fiber_is_cut";
		}
		return null;
	}

	/** The drone linked to the player's radio, else the nearest drone they own within range. */
	private static @Nullable DroneEntity findDefaultDrone(ServerPlayer player) {
		ServerLevel level = level(player);
		ItemStack radio = RadioItem.activeRadio(player);
		if (radio != null && ItemData.has(radio, ModComponents.LINKED_DRONE)
			&& level.getEntity(ItemData.get(radio, ModComponents.LINKED_DRONE)) instanceof DroneEntity linked) {
			return linked;
		}
		int range = maxRange(level.getServer());
		DroneEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (DroneEntity d : DroneEntity.ownedBy(level, player.getUUID())) {
			double dist = horizontalDistance(player, d);
			if (dist <= range && dist < bestDist && !d.flownByMob()) {
				best = d;
				bestDist = dist;
			}
		}
		return best;
	}

	private static void start(ServerPlayer player, DroneEntity drone) {
		drone.setPilot(player.getUUID());
		drone.setPilotName(player.getName().getString());
		Scouts.flightStarts(drone);
		SESSIONS.put(player.getUUID(), new Session(drone.getUUID(), drone.getId(), new Jamming.Nearby()));
		Net.send(player, new SessionStartS2C(
			drone.getId(), drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ(), drone.getYRot(), maxRange(level(player).getServer())
		));
		if (canTellWear(player)) {
			tellWear(player, drone);
		}
		Fibers.connect(player, drone);
	}

	/** Whether this player's game knows about a drone's wear (since 0.4.0). */
	public static boolean canTellWear(ServerPlayer player) {
		return Net.canSend(player, DroneWearS2C.TYPE);
	}

	/** Tells the pilot what shape their drone is in: when a flight starts, and when something has shot a prop. */
	public static void tellWear(ServerPlayer pilot, DroneEntity drone) {
		Net.send(pilot, new DroneWearS2C(drone.getId(), drone.batteryCharge(), drone.propHealth()));
	}

	private static void quickDeploy(ServerPlayer player) {
		ServerConfig.QuickDeploy policy = ServerConfig.get().quickDeploy;
		if (policy == ServerConfig.QuickDeploy.NEVER || (policy == ServerConfig.QuickDeploy.CREATIVE_ONLY && !player.isCreative())) {
			refuse(player, "message.blockflight.quick_deploy_disabled");
			return;
		}
		end(player, null);
		ServerLevel level = level(player);
		DroneEntity drone = null;
		for (DroneEntity d : DroneEntity.ownedBy(level, player.getUUID())) {
			// Only a plain 5" with a pack: quick deploy never recalls a drone carrying a payload.
			if (d.frame() == Frame.FIVE && d.hasBattery() && !d.hasPayload() && !d.isFlown()) {
				drone = d;
				break;
			}
		}
		if (drone == null) {
			//? if >=1.21.11 {
			drone = ModEntities.DRONE.create(level, EntitySpawnReason.COMMAND);
			//?} else {
			/*drone = ModEntities.DRONE.create(level);
			*///?}
			if (drone == null) {
				return;
			}
			drone.setOwner(player.getUUID());
			drone.installBattery(1F); // ready to fly
			placeInFront(player, drone);
			level.addFreshEntity(drone);
		} else {
			Fibers.letGo(drone); // it hasn't flown here: that fiber stays where it lies
			placeInFront(player, drone);
		}
		start(player, drone);
	}

	private static void placeInFront(ServerPlayer player, DroneEntity drone) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
		// On the ground 1.5 blocks ahead, like setting it down on a launch pad.
		Vec3 pos = player.position().add(flat.scale(1.5));
		drone.setPos(pos);
		if (!level(player).noCollision(drone, drone.room())) {
			drone.setPos(pos.add(0, 1.0, 0));
			if (!level(player).noCollision(drone, drone.room())) {
				drone.setPos(player.position().add(0, player.getBbHeight() + 0.3, 0));
			}
		}
		drone.setDeltaMovement(Vec3.ZERO);
		drone.setInitialYaw(player.getYRot());
		drone.setPilot(null); // wakes the server-side simulation from rest
	}

	// ------------------------------------------------------------------ while flying

	private static void state(ServerPlayer player, DroneStateC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (!(level(player).getEntity(session.droneUuid) instanceof DroneEntity drone)) {
			end(player, "message.blockflight.drone_lost");
			return;
		}
		if (!Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z())
			|| !Float.isFinite(p.vx()) || !Float.isFinite(p.vy()) || !Float.isFinite(p.vz())
			|| !Float.isFinite(p.qx()) || !Float.isFinite(p.qy()) || !Float.isFinite(p.qz()) || !Float.isFinite(p.qw())
			|| !Float.isFinite(p.motor())) {
			return; // NaN would end up in the synced rotation/motor
		}
		double dx = p.x() - player.getX();
		double dz = p.z() - player.getZ();
		if (Math.sqrt(dx * dx + dz * dz) > maxRange(level(player).getServer()) + RANGE_SLACK) {
			end(player, "message.blockflight.out_of_range");
			return;
		}
		Quaterniond q = new Quaterniond(p.qx(), p.qy(), p.qz(), p.qw());
		if (q.lengthSquared() < 1e-6) {
			return;
		}
		q.normalize();
		if (p.armed() || drone.position().distanceToSqr(p.x(), p.y() - DroneEntity.CENTER_OFFSET, p.z()) > 1e-4) {
			// Whoever flies isn't idle, though they may not touch a key or the mouse for a long time. (Parked, the state still comes once a second.)
			player.resetLastActionTime();
		}
		boolean jumped = false;
		if (drone.onFiber()) {
			double flown = new Vec3(p.x(), p.y() - DroneEntity.CENTER_OFFSET, p.z()).distanceTo(drone.position());
			jumped = flown >= JUMP;
			if (jumped) {
				Fibers.letGo(drone);
			} else {
				drone.unwind(flown);
			}
		}
		drone.applyState(p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz(), q, Math.max(0, Math.min(1, p.motor())), p.armed());
		if (drone.onFiber()) {
			Fibers.flew(player, drone, jumped);
		}
	}

	/** Whether this player's drones keep their battery charge and prop damage (survival, with the rule on). */
	public static boolean wearPersists(ServerPlayer player) {
		return ServerConfig.get().persistentWear && !player.isCreative() && !player.isSpectator();
	}

	/** The pilot's battery and props changed. Survival pilots with persistent wear can only use them up. */
	private static void wear(ServerPlayer player, DroneWearC2S p) {
		DroneEntity drone = sessionDrone(player, p.droneId());
		if (drone == null || p.props() == null || p.props().length < 4) {
			return;
		}
		float charge = p.charge();
		float[] props = p.props().clone();
		if (wearPersists(player)) {
			charge = Math.min(charge, drone.batteryCharge());
			float[] stored = drone.propHealth();
			for (int i = 0; i < 4; i++) {
				props[i] = Math.min(props[i], stored[i]);
			}
		}
		drone.setWear(charge, props, p.voltage());
	}

	private static void refill(ServerPlayer player, RefillC2S p) {
		DroneEntity drone = sessionDrone(player, p.droneId());
		if (drone != null && !wearPersists(player)) {
			drone.refillFiber();
		}
	}

	/** The pilot's video transmitter settings, for people watching. */
	private static void video(ServerPlayer player, VideoC2S p) {
		DroneEntity drone = sessionDrone(player, p.droneId());
		if (drone != null) {
			drone.setVideo(p.channel(), p.cameraAngle(), p.fov());
		}
	}

	/** The drone this player flies, if droneId is it. */
	private static @Nullable DroneEntity sessionDrone(ServerPlayer player, int droneId) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != droneId) {
			return null;
		}
		return level(player).getEntity(session.droneUuid) instanceof DroneEntity d && !d.isRemoved() ? d : null;
	}

	/** A kamikaze pilot's payload went off: blow up the drone and end the session. */
	private static void detonate(ServerPlayer player, DetonateC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (!(level(player).getEntity(session.droneUuid) instanceof DroneEntity drone) || drone.isRemoved() || !drone.isKamikaze()) {
			return;
		}
		double x = drone.getX();
		double y = drone.getY() + DroneEntity.CENTER_OFFSET;
		double z = drone.getZ();
		if (Double.isFinite(p.x()) && Double.isFinite(p.y()) && Double.isFinite(p.z())) {
			double dx = p.x() - x;
			double dy = p.y() - y;
			double dz = p.z() - z;
			if (dx * dx + dy * dy + dz * dz <= DETONATE_SLACK * DETONATE_SLACK) {
				x = p.x();
				y = p.y();
				z = p.z();
			}
		}
		// Explosion first, so the pilot's client gets it before the session ends.
		drone.detonate(level(player), player, x, y, z);
		videoLost(player);
		end(player, "message.blockflight.detonated");
	}

	/** The pilot pressed Drop: the dropper's next warhead falls, if the payload is armed. */
	private static void drop(ServerPlayer player, DropC2S p) {
		DroneEntity drone = sessionDrone(player, p.droneId());
		if (drone == null || !drone.hasDropper() || !drone.isPayloadArmed()) {
			return;
		}
		drone.dropBomb(level(player), player);
	}

	/** Tells the pilot's goggles the video is gone for good (the drone was destroyed), if they understand it. */
	private static void videoLost(ServerPlayer player) {
		if (Net.canSend(player, VideoLostS2C.TYPE)) {
			Net.send(player, new VideoLostS2C());
		}
	}

	/** A pilot armed the payload (a warhead or a dropper) or made it safe. */
	private static void armPayload(ServerPlayer player, ArmPayloadC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (level(player).getEntity(session.droneUuid) instanceof DroneEntity drone && !drone.isRemoved() && drone.canBeArmed()) {
			drone.setPayloadArmed(p.armed());
		}
	}

	/** The pilot switched the flashlight (vision "Flashlight") on or off, or the down camera with it on. */
	private static void droneLight(ServerPlayer player, DroneLightC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (!(level(player).getEntity(session.droneUuid) instanceof DroneEntity drone) || drone.isRemoved()) {
			return;
		}
		boolean allowed = ServerConfig.get().droneLightLevel > 0;
		if (p.mode() != DroneLightC2S.OFF && !allowed) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.light_disabled"));
		}
		drone.setLight(allowed ? p.mode() : DroneLightC2S.OFF);
	}

	/**
	 * Something explodes: the flashlights' light blocks around it go first. They're as blast-proof as bedrock, so a
	 * creeper or TNT going off in the light of a drone would break next to nothing.
	 */
	public static void beforeExplosion(ServerLevel level, double x, double y, double z, float radius) {
		for (Session session : SESSIONS.values()) {
			if (level.getEntity(session.droneUuid) instanceof DroneEntity drone) {
				drone.dropLights(new Vec3(x, y, z), 2 * radius + 1); // vanilla's rays reach 1.73 x the radius in air
			}
		}
	}

	/**
	 * A piloted drone was destroyed (shot down, blown up, hit, burnt): end the session with the given message. Called after the drone was removed (and its payload went off, if it did), so the pilot sees that first.
	 */
	public static void droneDestroyed(ServerLevel level, DroneEntity drone, UUID pilot, String reason) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(pilot);
		if (player == null) {
			return;
		}
		Session session = SESSIONS.get(pilot);
		if (session == null || !session.droneUuid.equals(drone.getUUID())) {
			return;
		}
		videoLost(player);
		end(player, reason);
	}

	private static void beep(ServerPlayer player) {
		Session session = SESSIONS.get(player.getUUID());
		Entity drone = null;
		if (session != null) {
			drone = level(player).getEntity(session.droneUuid);
		} else {
			drone = findDefaultDrone(player);
		}
		if (drone != null) {
			level(player).playSound(null, drone.getX(), drone.getY(), drone.getZ(),
				SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1.0F, 1.9F);
		}
	}

	private static void tick(MinecraftServer server) {
		if (!FALLING.isEmpty()) {
			tickFalling(server);
		}
		Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Session> e = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			String reason = null;
			DroneEntity drone = null;
			if (player == null) {
				reason = "";
			} else if (!player.isAlive()) {
				reason = "message.blockflight.pilot_down";
			} else if (!(level(player).getEntity(e.getValue().droneUuid) instanceof DroneEntity d) || d.isRemoved()) {
				reason = "message.blockflight.drone_lost";
			} else {
				drone = d;
			}
			if (reason != null) {
				it.remove();
				releaseDrone(server, e.getValue());
				if (player != null && !reason.isEmpty()) {
					Net.send(player, new SessionEndS2C(reason));
				}
			} else if (!player.getUUID().equals(drone.getPilot())) {
				it.remove();
				Net.send(player, new SessionEndS2C("message.blockflight.drone_lost"));
			} else {
				Jamming.update(level(player), drone, e.getValue().jammers);
			}
		}
	}

	// ------------------------------------------------------------------ hearing and seeing from the drone

	/** The drone this player is flying in their level, if any. */
	private static @Nullable DroneEntity flownBy(ServerPlayer player) {
		if (SESSIONS.isEmpty()) {
			return null;
		}
		Session session = SESSIONS.get(player.getUUID());
		return session != null && level(player).getEntity(session.droneUuid) instanceof DroneEntity drone && !drone.isRemoved() ? drone : null;
	}

	/**
	 * Squared distance from the drone this player is flying to a point, or +infinity when they aren't flying one in
	 * their level. Vanilla sends sounds, particles and explosions only to players near them; a pilot's eyes and ears are
	 * at the drone, so the mixins that do that count the drone's spot too.
	 */
	public static double droneDistanceSqr(ServerPlayer player, double x, double y, double z) {
		DroneEntity drone = flownBy(player);
		return drone != null ? drone.distanceToSqr(x, y, z) : Double.POSITIVE_INFINITY;
	}

	/**
	 * Where a player is when it comes to what's sent to them of an entity: where they stand, or at their drone if that's nearer to it. Minecraft sends monsters
	 * to players within 128 blocks and drones a few times as far, less with a lower Entity Distance. The pilot has to see what's around the drone, and always the
	 * drone itself: their flight ends without it.
	 */
	public static Vec3 viewpoint(ServerPlayer player, Entity entity) {
		Vec3 body = player.position();
		DroneEntity drone = flownBy(player);
		if (drone == null || horizontalDistance(drone, entity) >= horizontalDistance(player, entity)) {
			return body;
		}
		//? if <1.20.2 {
		/*// Later versions look themselves whether the player has the chunk that it's in.
		if (!net.minecraft.server.level.ChunkMap.isChunkInRange(entity.chunkPosition().x, entity.chunkPosition().z, player.chunkPosition().x, player.chunkPosition().z,
			level(player).getServer().getPlayerList().getViewDistance())) {
			return body;
		}
		*///?}
		return drone.position();
	}

	/**
	 * Every tick, after Minecraft has looked at who has come near what in this level: it only does that for entities and players who are in another section than before.
	 * So this does it for pilots whose drone is in another chunk, and when a flight has begun or ended.
	 */
	public static void lookFromDrones(ServerLevel level, Iterable<?> tracked) {
		if (SESSIONS.isEmpty() && LOOKED_FROM.isEmpty()) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			DroneEntity drone = flownBy(player);
			Long now = drone != null ? (Long) BlockPos.asLong(drone.getBlockX() >> 4, 0, drone.getBlockZ() >> 4) : null;
			Long before = now != null ? LOOKED_FROM.put(player.getUUID(), now) : LOOKED_FROM.remove(player.getUUID());
			if (Objects.equals(now, before)) {
				continue;
			}
			for (Object entity : tracked) {
				if (entity instanceof TrackedByPilots t) t.blockflight$look(player);
			}
		}
	}

	/**
	 * After vanilla sent a packet to the players within {@code range} of x, y, z (a sound, a level event, a block
	 * event...): also sends it to pilots whose body is farther but whose drone is in range.
	 */
	public static void forwardToPilots(PlayerList players, @Nullable Player except, double x, double y, double z, double range,
		ResourceKey<Level> dimension, Packet<?> packet) {
		if (SESSIONS.isEmpty() || !players.getServer().isSameThread()) {
			return;
		}
		double rangeSqr = range * range;
		for (UUID id : SESSIONS.keySet()) {
			ServerPlayer player = players.getPlayer(id);
			if (player == null || player == except || player.level().dimension() != dimension
				|| player.distanceToSqr(x, y, z) < rangeSqr) {
				continue; // not there, or vanilla already sent it
			}
			if (droneDistanceSqr(player, x, y, z) < rangeSqr) {
				player.connection.send(packet);
			}
		}
	}

	/** Ends a pilot's session. reason == null means the client asked for it (no message). */
	public static void end(ServerPlayer player, @Nullable String reason) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session == null) {
			return;
		}
		releaseDrone(level(player).getServer(), session);
		if (reason != null) {
			Net.send(player, new SessionEndS2C(reason));
		}
	}

	private static void releaseDrone(MinecraftServer server, Session session) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(session.droneUuid) instanceof DroneEntity drone) {
				drone.setPilot(null);
				FALLING.add(drone.getUUID());
				return;
			}
		}
	}

	private static void refuse(ServerPlayer player, String key) {
		Blockflight.overlay(player, Component.translatable(key));
		Net.send(player, new SessionEndS2C(key));
	}
}
