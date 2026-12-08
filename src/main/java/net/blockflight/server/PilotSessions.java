package net.blockflight.server;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.blockflight.Blockflight;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.KamikazeDroneEntity;
import net.blockflight.item.CreativeKamikazeDroneItem;
import net.blockflight.item.RadioItem;
import net.blockflight.network.ModPayloads.ArmPayloadC2S;
import net.blockflight.network.ModPayloads.BeepC2S;
import net.blockflight.network.ModPayloads.DetonateC2S;
import net.blockflight.network.ModPayloads.DroneLightC2S;
import net.blockflight.network.ModPayloads.DroneStateC2S;
import net.blockflight.network.ModPayloads.DroneWearC2S;
import net.blockflight.network.ModPayloads.DroneWearS2C;
import net.blockflight.network.ModPayloads.RulesRequestC2S;
import net.blockflight.network.ModPayloads.RulesS2C;
import net.blockflight.network.ModPayloads.ServerRules2S2C;
import net.blockflight.network.ModPayloads.SetRulesC2S;
import net.blockflight.network.ModPayloads.VideoC2S;
import net.blockflight.network.ModPayloads.EnterFpvC2S;
import net.blockflight.network.ModPayloads.ExitFpvC2S;
import net.blockflight.network.ModPayloads.QuickDeployC2S;
import net.blockflight.network.ModPayloads.ServerRulesS2C;
import net.blockflight.network.ModPayloads.SessionEndS2C;
import net.blockflight.network.ModPayloads.SessionStartS2C;
import net.blockflight.network.ModPayloads.SetBlastPowerC2S;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

/** Server-side bookkeeping of who is flying which drone, plus validation of pilot packets. */
public final class PilotSessions {
	private record Session(UUID droneUuid, int droneId) {
	}

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	/** Extra slack on top of the range limit before the server forces a failsafe. */
	private static final int RANGE_SLACK = 24;
	/** How far (blocks) a reported detonation point may be from where the server last saw the drone. */
	private static final double DETONATE_SLACK = 16;

	private PilotSessions() {
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(EnterFpvC2S.TYPE, (p, ctx) -> enter(ctx.player(), p.droneId()));
		ServerPlayNetworking.registerGlobalReceiver(ExitFpvC2S.TYPE, (p, ctx) -> end(ctx.player(), null));
		ServerPlayNetworking.registerGlobalReceiver(QuickDeployC2S.TYPE, (p, ctx) -> quickDeploy(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(BeepC2S.TYPE, (p, ctx) -> beep(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(DroneStateC2S.TYPE, (p, ctx) -> state(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(DetonateC2S.TYPE, (p, ctx) -> detonate(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(ArmPayloadC2S.TYPE, (p, ctx) -> armPayload(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(DroneLightC2S.TYPE, (p, ctx) -> droneLight(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(DroneWearC2S.TYPE, (p, ctx) -> wear(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(VideoC2S.TYPE, (p, ctx) -> video(ctx.player(), p));
		ServerPlayNetworking.registerGlobalReceiver(RulesRequestC2S.TYPE, (p, ctx) -> sendRulesJson(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(SetRulesC2S.TYPE, (p, ctx) -> setRules(ctx.player(), p.json()));
		ServerPlayNetworking.registerGlobalReceiver(SetBlastPowerC2S.TYPE, (p, ctx) -> CreativeKamikazeDroneItem.setBlastPower(
			ctx.player(), p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, p.power()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> end(handler.player, null));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendRules(handler.player));
		ServerTickEvents.END_SERVER_TICK.register(PilotSessions::tick);
		// Let go of every drone before the world is saved, so no drone light is left behind in it.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> SESSIONS.values().forEach(s -> releaseDrone(server, s)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
	}

	/** The rules clients need to know (both rule payloads). */
	private static void sendRules(ServerPlayer player) {
		ServerConfig cfg = ServerConfig.get();
		if (ServerPlayNetworking.canSend(player, ServerRulesS2C.TYPE)) {
			ServerPlayNetworking.send(player, new ServerRulesS2C(cfg.allowFreecam));
		}
		if (ServerPlayNetworking.canSend(player, ServerRules2S2C.TYPE)) {
			ServerPlayNetworking.send(player, new ServerRules2S2C(cfg.allowSpectating, cfg.allowGpsRescue, cfg.persistentWear,
				cfg.requireGoggles, maxRange(player.level().getServer())));
		}
	}

	/** Whether a player may change the server rules: the singleplayer/LAN host, or an operator. */
	public static boolean canEditRules(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return server.isSingleplayerOwner(player.nameAndId()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	private static void sendRulesJson(ServerPlayer player) {
		ServerPlayNetworking.send(player, new RulesS2C(ServerConfig.get().toJson(), canEditRules(player)));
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
		for (ServerPlayer p : player.level().getServer().getPlayerList().getPlayers()) {
			sendRules(p);
		}
		sendRulesJson(player);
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
		ServerLevel level = player.level();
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
		if (drone.getPilot() != null && !drone.getPilot().equals(player.getUUID())) {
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
		if (horizontalDistance(player, drone) > maxRange(player.level().getServer())) {
			return "message.blockflight.out_of_range";
		}
		return null;
	}

	/** The drone linked to the player's radio, else the nearest drone they own within range. */
	private static @Nullable DroneEntity findDefaultDrone(ServerPlayer player) {
		ServerLevel level = player.level();
		ItemStack radio = RadioItem.activeRadio(player);
		if (radio != null && radio.has(ModComponents.LINKED_DRONE)
			&& level.getEntity(radio.get(ModComponents.LINKED_DRONE)) instanceof DroneEntity linked) {
			return linked;
		}
		int range = maxRange(level.getServer());
		DroneEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (DroneEntity d : DroneEntity.ownedBy(level, player.getUUID())) {
			double dist = horizontalDistance(player, d);
			if (dist <= range && dist < bestDist) {
				best = d;
				bestDist = dist;
			}
		}
		return best;
	}

	private static void start(ServerPlayer player, DroneEntity drone) {
		drone.setPilot(player.getUUID());
		drone.setPilotName(player.getName().getString());
		SESSIONS.put(player.getUUID(), new Session(drone.getUUID(), drone.getId()));
		ServerPlayNetworking.send(player, new SessionStartS2C(
			drone.getId(), drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ(), drone.getYRot(), maxRange(player.level().getServer())
		));
		if (ServerPlayNetworking.canSend(player, DroneWearS2C.TYPE)) {
			ServerPlayNetworking.send(player, new DroneWearS2C(drone.getId(), drone.batteryCharge(), drone.propHealth()));
		}
	}

	private static void quickDeploy(ServerPlayer player) {
		ServerConfig.QuickDeploy policy = ServerConfig.get().quickDeploy;
		if (policy == ServerConfig.QuickDeploy.NEVER || (policy == ServerConfig.QuickDeploy.CREATIVE_ONLY && !player.isCreative())) {
			refuse(player, "message.blockflight.quick_deploy_disabled");
			return;
		}
		end(player, null);
		ServerLevel level = player.level();
		DroneEntity drone = null;
		for (DroneEntity d : DroneEntity.ownedBy(level, player.getUUID())) {
			// Only regular drones: quick deploy never recalls a kamikaze drone.
			if (d.getType() == ModEntities.DRONE && d.getPilot() == null) {
				drone = d;
				break;
			}
		}
		if (drone == null) {
			drone = ModEntities.DRONE.create(level, EntitySpawnReason.COMMAND);
			if (drone == null) {
				return;
			}
			drone.setOwner(player.getUUID());
			placeInFront(player, drone);
			level.addFreshEntity(drone);
		} else {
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
		if (!player.level().noCollision(drone, drone.getBoundingBox())) {
			drone.setPos(pos.add(0, 1.0, 0));
			if (!player.level().noCollision(drone, drone.getBoundingBox())) {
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
		if (!(player.level().getEntity(session.droneUuid) instanceof DroneEntity drone)) {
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
		if (Math.sqrt(dx * dx + dz * dz) > maxRange(player.level().getServer()) + RANGE_SLACK) {
			end(player, "message.blockflight.out_of_range");
			return;
		}
		Quaterniond q = new Quaterniond(p.qx(), p.qy(), p.qz(), p.qw());
		if (q.lengthSquared() < 1e-6) {
			return;
		}
		q.normalize();
		drone.applyState(p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz(), q, Math.max(0, Math.min(1, p.motor())), p.armed());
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
		return player.level().getEntity(session.droneUuid) instanceof DroneEntity d && !d.isRemoved() ? d : null;
	}

	/** A kamikaze pilot's payload went off: blow up the drone and end the session. */
	private static void detonate(ServerPlayer player, DetonateC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (!(player.level().getEntity(session.droneUuid) instanceof KamikazeDroneEntity drone) || drone.isRemoved()) {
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
		drone.detonate(player.level(), player, x, y, z);
		RadioItem.unlinkAll(player, drone.getUUID());
		end(player, "message.blockflight.detonated");
	}

	/** A kamikaze pilot armed the payload or made it safe. */
	private static void armPayload(ServerPlayer player, ArmPayloadC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (player.level().getEntity(session.droneUuid) instanceof KamikazeDroneEntity drone && !drone.isRemoved()) {
			drone.setPayloadArmed(p.armed());
		}
	}

	/** The pilot switched the drone light (vision "Drone light") on or off. */
	private static void droneLight(ServerPlayer player, DroneLightC2S p) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.droneId != p.droneId()) {
			return;
		}
		if (!(player.level().getEntity(session.droneUuid) instanceof DroneEntity drone) || drone.isRemoved()) {
			return;
		}
		boolean allowed = ServerConfig.get().droneLightLevel > 0;
		if (p.on() && !allowed) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.light_disabled"));
		}
		drone.setLightWanted(p.on() && allowed);
	}

	/**
	 * A piloted drone was destroyed (shot down, blown up, hit): end the session with the given message and forget the
	 * link. Called after the drone was removed (and its payload went off, if it did), so the pilot sees that first.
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
		RadioItem.unlinkAll(player, drone.getUUID());
		end(player, reason);
	}

	private static void beep(ServerPlayer player) {
		Session session = SESSIONS.get(player.getUUID());
		Entity drone = null;
		if (session != null) {
			drone = player.level().getEntity(session.droneUuid);
		} else {
			drone = findDefaultDrone(player);
		}
		if (drone != null) {
			player.level().playSound(null, drone.getX(), drone.getY(), drone.getZ(),
				SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1.0F, 1.9F);
		}
	}

	private static void tick(MinecraftServer server) {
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
			} else if (!(player.level().getEntity(e.getValue().droneUuid) instanceof DroneEntity d) || d.isRemoved()) {
				reason = "message.blockflight.drone_lost";
			} else {
				drone = d;
			}
			if (reason != null) {
				it.remove();
				releaseDrone(server, e.getValue());
				if (player != null && !reason.isEmpty()) {
					ServerPlayNetworking.send(player, new SessionEndS2C(reason));
				}
			} else if (!player.getUUID().equals(drone.getPilot())) {
				it.remove();
				ServerPlayNetworking.send(player, new SessionEndS2C("message.blockflight.drone_lost"));
			} else {
				Jamming.update(player.level(), drone);
			}
		}
	}

	/** Ends a pilot's session. reason == null means the client asked for it (no message). */
	public static void end(ServerPlayer player, @Nullable String reason) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session == null) {
			return;
		}
		releaseDrone(player.level().getServer(), session);
		if (reason != null) {
			ServerPlayNetworking.send(player, new SessionEndS2C(reason));
		}
	}

	private static void releaseDrone(MinecraftServer server, Session session) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(session.droneUuid) instanceof DroneEntity drone) {
				drone.setPilot(null);
				return;
			}
		}
	}

	private static void refuse(ServerPlayer player, String key) {
		Blockflight.overlay(player, Component.translatable(key));
		ServerPlayNetworking.send(player, new SessionEndS2C(key));
	}
}
