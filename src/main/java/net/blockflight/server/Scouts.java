package net.blockflight.server;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads.CameraDownC2S;
import net.blockflight.network.ModPayloads.ScoutS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.network.Net;
import net.blockflight.physics.CameraView;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;

/**
 * What drones with a Scout Component find. The enemies in the picture of its camera that nothing hides and that are near enough get marked, for its owner and their
 * team: on their radars ({@link RadarFeeds}, {@link HandheldRadars}), and in the pilot's goggles. Enemies are the players of other teams, and monsters. A mark stays for a while
 * after the enemy was last seen, where that was.
 */
public final class Scouts {
	/** How often (ticks) a scout looks. */
	private static final int EVERY = 5;
	/** Who's been seen in so many looks one after the other is marked: after half a second. */
	private static final int LOOKS = 3;
	/** How long (ticks) a mark stays after the last look that found them. */
	private static final int STAYS = 100;
	/** So high above the ground (blocks) somebody's feet are looked for. */
	private static final double FEET = 0.15;

	/** An enemy that a scout has found: where they were when it last saw them, and when that was (game time). */
	public static final class Mark {
		public final UUID id;
		public final int entity;
		public double x;
		public double y;
		public double z;
		public float height;
		public long seen;
		private int looks;
		private boolean marked;

		private Mark(Entity e) {
			id = e.getUUID();
			entity = e.getId();
		}
	}

	/** One drone's finds. */
	private static final class Scout {
		private UUID owner;
		private ServerLevel level;
		private final Map<UUID, Mark> marks = new HashMap<>();
		/** Its pilot looks through the camera under it. */
		private boolean down;
		/** The pilot has been told of marks that are gone by now. */
		private boolean told;
		private long alive;
	}

	private static final Map<UUID, Scout> SCOUTS = new HashMap<>();

	private Scouts() {
	}

	/** Once a server tick. */
	static void tick(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			long time = level.getGameTime();
			for (DroneEntity drone : PilotSessions.flownDrones(level)) {
				if (!drone.isScout() || drone.getOwner() == null) continue;
				Scout s = SCOUTS.computeIfAbsent(drone.getUUID(), id -> new Scout());
				s.owner = drone.getOwner();
				s.level = level;
				s.alive = time;
				if ((time + drone.getId()) % EVERY == 0) {
					look(level, drone, s, time);
					tell(server, drone, s, time);
				}
			}
		}
		for (Iterator<Scout> it = SCOUTS.values().iterator(); it.hasNext();) {
			Scout s = it.next();
			long time = s.level.getGameTime();
			s.marks.values().removeIf(m -> time - m.seen > (m.marked ? STAYS : EVERY));
			if (s.marks.isEmpty() && time != s.alive) it.remove();
		}
	}

	static void clear() {
		SCOUTS.clear();
	}

	/** The pilot looks through the camera under the drone, or through the one in its nose again. */
	static void camera(DroneEntity drone, CameraDownC2S p) {
		if (drone.isScout()) SCOUTS.computeIfAbsent(drone.getUUID(), id -> start(drone)).down = p.down();
	}

	private static Scout start(DroneEntity drone) {
		Scout s = new Scout();
		s.owner = drone.getOwner();
		s.level = (ServerLevel) drone.level();
		s.alive = s.level.getGameTime();
		return s;
	}

	/** A flight begins: it looks ahead. */
	static void flightStarts(DroneEntity drone) {
		Scout s = SCOUTS.get(drone.getUUID());
		if (s != null) s.down = false;
	}

	private static void look(ServerLevel level, DroneEntity drone, Scout s, long time) {
		int range = ServerConfig.get().scoutRange;
		Set<UUID> now = new HashSet<>();
		// Without a link no picture gets to anybody.
		if (range > 0 && (drone.onFiber() || drone.jam() < 0.999F)) {
			Vec3 at = drone.position().add(0, DroneEntity.CENTER_OFFSET, 0);
			Quaternionfc q = drone.syncedRotation();
			Quaterniond rot = new Quaterniond(q.x(), q.y(), q.z(), q.w());
			Quaterniondc camera = s.down ? CameraView.down(rot) : rot.rotateX(Math.toRadians(drone.cameraAngle()));
			CameraView view = new CameraView(camera, drone.cameraFov(), CameraView.ASPECT);
			PlayerTeam team = team(level, s.owner);
			for (Entity e : level.getEntities(drone, new AABB(at, at).inflate(range), e -> enemy(level, e, s.owner, team))) {
				if (e.distanceToSqr(at) > (double) range * range || !sees(drone, view, at, e)) continue;
				now.add(e.getUUID());
				Mark m = s.marks.computeIfAbsent(e.getUUID(), id -> new Mark(e));
				m.x = e.getX();
				m.y = e.getY();
				m.z = e.getZ();
				m.height = e.getBbHeight();
				m.seen = time;
				if (++m.looks >= LOOKS) m.marked = true;
			}
		}
		for (Mark m : s.marks.values()) if (!now.contains(m.id)) m.looks = 0;
	}

	/** Whether their eyes, their middle or their feet are in the picture, with nothing in between that one can't see through. */
	private static boolean sees(DroneEntity drone, CameraView view, Vec3 at, Entity e) {
		Vec3[] points = {e.getEyePosition(), e.getBoundingBox().getCenter(), e.position().add(0, FEET, 0)};
		for (Vec3 p : points) {
			if (view.shows(p.x - at.x, p.y - at.y, p.z - at.z)
				&& drone.level().clip(new ClipContext(at, p, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}

	private static boolean enemy(ServerLevel level, Entity e, UUID owner, @Nullable PlayerTeam team) {
		if (!e.isAlive() || e.isInvisible() || e.isSpectator()) return false;
		if (e instanceof Player p) {
			return !p.isCreative() && !p.getUUID().equals(owner) && (team == null || !team.isAlliedTo(level.getScoreboard().getPlayersTeam(p.getScoreboardName())));
		}
		return e instanceof Enemy;
	}

	private static @Nullable PlayerTeam team(ServerLevel level, UUID player) {
		ServerPlayer p = level.getServer().getPlayerList().getPlayer(player);
		return p != null ? level.getScoreboard().getPlayersTeam(p.getScoreboardName()) : null;
	}

	/** Shows its marks to the player who flies it. */
	private static void tell(MinecraftServer server, DroneEntity drone, Scout s, long time) {
		ServerPlayer pilot = drone.getPilot() != null ? server.getPlayerList().getPlayer(drone.getPilot()) : null;
		if (pilot == null || !Net.canSend(pilot, ScoutS2C.TYPE)) return;
		List<ScoutS2C.Find> finds = new ArrayList<>();
		for (Mark m : s.marks.values()) if (m.marked) finds.add(new ScoutS2C.Find(m.entity, m.x, m.y, m.z, m.height, (int) (time - m.seen)));
		if (finds.isEmpty() && !s.told) return;
		s.told = !finds.isEmpty();
		Net.send(pilot, new ScoutS2C(finds));
	}

	/** The same as they belong on a scope whose middle is at {@code x, z}. */
	public static List<Spot> spots(ServerLevel level, @Nullable UUID owner, @Nullable PlayerTeam team, double x, double z) {
		Collection<Mark> marks = of(level, owner, team);
		if (marks.isEmpty()) return List.of();
		long time = level.getGameTime();
		List<Spot> spots = new ArrayList<>(marks.size());
		for (Mark m : marks) spots.add(new Spot((float) (m.x - x), (float) (m.z - z), (int) Math.max(0, time - m.seen)));
		return spots;
	}

	/** The marks that somebody's radars show: what their own scouts have found and those of their team, everybody once. {@code team}: theirs, if they have one. */
	private static Collection<Mark> of(ServerLevel level, @Nullable UUID owner, @Nullable PlayerTeam team) {
		if (owner == null || SCOUTS.isEmpty()) return List.of();
		Map<UUID, Mark> all = new HashMap<>();
		for (Scout s : SCOUTS.values()) {
			if (s.level != level || !s.owner.equals(owner) && (team == null || !allied(level, team, s.owner))) continue;
			for (Mark m : s.marks.values()) {
				if (m.marked) all.merge(m.id, m, (a, b) -> a.seen >= b.seen ? a : b);
			}
		}
		return all.values();
	}

	private static boolean allied(ServerLevel level, PlayerTeam team, UUID other) {
		PlayerTeam theirs = team(level, other);
		return theirs != null && team.isAlliedTo(theirs);
	}
}
