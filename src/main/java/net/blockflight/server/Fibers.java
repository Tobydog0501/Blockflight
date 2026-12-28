package net.blockflight.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.FiberEntity;
import net.blockflight.fiber.FiberPiece;
import net.blockflight.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
//? if >=1.21.11 {
import net.minecraft.world.entity.EntitySpawnReason;
//?}
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The glass fibers that drones trail, as lines of {@link FiberEntity pieces}: each from its pilot's feet to the drone. A line stays connected to its drone from one
 * flight to the next, until somebody cuts it. Then the drone doesn't hear its pilot any more, and has to be fetched: a new fiber only goes on close to the pilot.
 *
 * <p>Lines disappear some minutes after their last flight ({@link ServerConfig#fiberStaysMinutes}), and none are saved. Where that rule is 0 there are no lines at
 * all: then fibers can't be seen or cut, as before 0.11.0.
 */
public final class Fibers {
	/** How near (blocks) to its pilot a drone has to be to get a new fiber after the old one was cut. */
	public static final double CONNECT = 8;
	/** At most this many lines that no drone hangs on, and pieces of all lines, on a server. The oldest go first. */
	private static final int MAX_LINES = 24;
	private static final int MAX_PIECES = 1200;
	/** How much of a fiber (blocks) a cut takes away, so that one sees where it was. */
	private static final double GAP = 0.3;
	/** It's looked after this often. */
	private static final int CHECK_TICKS = 20;
	/** Above what the pilot stands on. */
	private static final double FEET = 0.05;

	/** One line. All times are game times. */
	private static final class Line {
		private final ServerLevel level;
		private final UUID drone;
		private final List<FiberEntity> pieces = new ArrayList<>();
		/** The piece that's being laid, and its last point: where in the world, how high that will lie, and when it was laid. */
		private @Nullable FiberEntity open;
		private Vec3 end;
		private double endRest;
		private long endLaid;
		/** Where the pilot stood. */
		private Vec3 start;
		/** The drone still hangs on it. */
		private boolean connected = true;
		private long used;

		private Line(ServerLevel level, UUID drone, Vec3 start) {
			this.level = level;
			this.drone = drone;
			this.start = start;
			end = start;
			endRest = rest(level, start);
			endLaid = level.getGameTime();
		}

		/** Adds a point. {@code lying}: it's on the ground already. */
		private void point(Vec3 at, boolean lying) {
			long time = level.getGameTime();
			double rest = rest(level, at);
			if (open == null || open.isRemoved() || open.piece().full()) {
				if (open != null) open.leadTo(null);
				open = create(level);
				if (open == null) return;
				// It starts where the last one ends.
				BlockPos base = BlockPos.containing(end);
				open.set(base, endLaid, new FiberPiece(List.of(from(base, endLaid, end, endRest, endLaid))));
				level.addFreshEntity(open);
				pieces.add(open);
			}
			Vec3 p = lying ? new Vec3(at.x, rest, at.z) : at;
			open.set(open.base(), open.laid(), open.piece().with(from(open.base(), open.laid(), p, rest, time)));
			end = p;
			endRest = rest;
			endLaid = time;
		}

		private static FiberPiece.Point from(BlockPos base, long laid, Vec3 at, double rest, long time) {
			return new FiberPiece.Point(at.x - base.getX(), at.y - base.getY(), at.z - base.getZ(), rest - base.getY(), (int) Math.max(0, time - laid));
		}

		/** On to there, as far as that takes whole steps. */
		private void run(Vec3 to, boolean lying) {
			for (double[] p : FiberPiece.places(end.x, end.y, end.z, to.x, to.y, to.z)) {
				Vec3 at = new Vec3(p[0], p[1], p[2]);
				if (lying && !level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) {
					// The straight way goes through a hill or a house: over it, then.
					at = new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z)) + FEET, at.z);
				}
				point(at, lying);
			}
		}

		/** The drone is off it: it ends there. */
		private void finish(Vec3 at) {
			if (connected && end.distanceTo(at) > 0.3) point(at, false);
			if (open != null) open.leadTo(null);
			open = null;
			connected = false;
		}

		private void remove() {
			pieces.forEach(Entity::discard);
			pieces.clear();
			open = null;
			connected = false;
		}
	}

	/** The oldest first. Only touched on the server thread, like everything here. */
	private static final List<Line> LINES = new ArrayList<>();
	/** Drones whose fiber was cut while they weren't loaded. */
	private static final Set<UUID> CUT = new HashSet<>();
	private static int ticks;

	private Fibers() {
	}

	private static boolean enabled() {
		return ServerConfig.get().fiberStaysMinutes > 0;
	}

	private static @Nullable FiberEntity create(ServerLevel level) {
		//? if >=1.21.11 {
		return ModEntities.FIBER.create(level, EntitySpawnReason.TRIGGERED);
		//?} else {
		/*return ModEntities.FIBER.create(level);
		*///?}
	}

	/** How high something that falls from here comes to lie. */
	private static double rest(ServerLevel level, Vec3 from) {
		double y = from.y + 0.01;
		// Step by step, and a short one first: Minecraft begins to look a thousandth of the way further on, which must not be in the ground already.
		for (double step = 5; y > level.getMinY(); step = 50) {
			Vec3 top = new Vec3(from.x, y, from.z);
			//? if >=1.21 {
			BlockHitResult hit = level.clip(new ClipContext(top, top.subtract(0, step, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				net.minecraft.world.phys.shapes.CollisionContext.empty()));
			//?} else {
			/*// (It wants an entity, whose feet it asks about: a player's or a drone's make no difference here.)
			Entity anybody = level.players().isEmpty() ? create(level) : level.players().get(0);
			BlockHitResult hit = level.clip(new ClipContext(top, top.subtract(0, step, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, anybody));
			*///?}
			if (hit.getType() != HitResult.Type.MISS) return Math.min(from.y, hit.getLocation().y);
			y -= step - 0.1;
		}
		return level.getMinY() - 64;
	}

	private static Vec3 spool(DroneEntity drone) {
		return drone.position().add(0, DroneEntity.CENTER_OFFSET, 0);
	}

	/** The line that this drone hangs on. */
	private static @Nullable Line of(DroneEntity drone) {
		for (Line line : LINES) {
			if (line.connected && line.drone.equals(drone.getUUID())) return line;
		}
		return null;
	}

	// ------------------------------------------------------------------ flying

	/** Whether this drone's fiber is cut, so that its pilot can't reach it from here. */
	static boolean outOfReach(ServerPlayer pilot, DroneEntity drone) {
		return drone.onFiber() && enabled() && isCut(drone) && pilot.distanceTo(drone) > CONNECT;
	}

	private static boolean isCut(DroneEntity drone) {
		return drone.fiberCut() || CUT.contains(drone.getUUID());
	}

	/**
	 * A flight begins. If the drone still hangs on a line, that goes on, from wherever the pilot is now. Else there's a new one: from their feet to the drone, lying on
	 * the ground as if they had walked there with it.
	 */
	static void connect(ServerPlayer pilot, DroneEntity drone) {
		if (!drone.onFiber()) {
			return;
		}
		drone.setFiberCut(false);
		CUT.remove(drone.getUUID());
		Line line = of(drone);
		if (!enabled() || drone.fiberLeft() <= 0) {
			return;
		}
		ServerLevel level = (ServerLevel) drone.level();
		Vec3 feet = pilot.position().add(0, FEET, 0);
		if (line == null) {
			line = new Line(level, drone.getUUID(), feet);
			LINES.add(line);
			line.run(spool(drone), true);
		} else if (line.start.distanceTo(feet) >= FiberPiece.SPACING) {
			Line more = new Line(level, drone.getUUID(), line.start);
			more.run(feet, true);
			more.finish(new Vec3(feet.x, rest(level, feet), feet.z));
			line.pieces.addAll(more.pieces);
			line.start = feet;
		}
		line.used = level.getGameTime();
		lead(line, drone);
		makeRoom();
	}

	/** Its last piece goes on to the drone. */
	private static void lead(Line line, DroneEntity drone) {
		if (line.open == null) line.point(line.end, false);
		if (line.open != null) line.open.leadTo(drone);
	}

	/** The drone has flown on: its fiber lies behind it. {@code jumped}: its pilot has reset it, so it's somewhere else now. */
	static void flew(ServerPlayer pilot, DroneEntity drone, boolean jumped) {
		Line line = of(drone);
		if (line == null) {
			// Close to the pilot, the end that was cut is quickly plugged in again.
			if (enabled() && (!isCut(drone) || jumped && pilot.distanceTo(drone) <= CONNECT)) connect(pilot, drone);
			return;
		}
		line.used = line.level.getGameTime();
		if (drone.fiberLeft() <= 0) {
			line.finish(spool(drone)); // the end of it has slipped off the spool
			return;
		}
		FiberEntity before = line.open;
		line.run(spool(drone), false);
		if (line.open != before) {
			lead(line, drone);
			makeRoom();
		}
	}

	/** The drone is off its line: it was picked up or destroyed, or has another spool, or its pilot has put it somewhere else. The line stays where it is. */
	public static void letGo(DroneEntity drone) {
		Line line = of(drone);
		if (line != null) line.finish(spool(drone));
	}

	// ------------------------------------------------------------------ cutting

	/** Somebody cuts a piece, along a line from here to there (or at the place closest to a point: give it twice). */
	public static void cut(ServerLevel level, FiberEntity piece, Vec3 from, Vec3 to) {
		double[] at = piece.points(0);
		FiberPiece.Near near = FiberPiece.near(at, from.x, from.y, from.z, to.x, to.y, to.z);
		if (near == null) {
			piece.discard();
			return;
		}
		int i = 3 * Math.min((int) near.at(), at.length / 3 - 2);
		double t = near.at() - i / 3;
		Vec3 where = new Vec3(at[i] + (at[i + 3] - at[i]) * t, at[i + 1] + (at[i + 4] - at[i + 1]) * t, at[i + 2] + (at[i + 5] - at[i + 2]) * t);
		cut(level, piece, near.at(), GAP);
		level.playSound(null, where.x, where.y, where.z, SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 0.35F, 1.9F);
		level.sendParticles(ParticleTypes.CRIT, where.x, where.y + 0.05, where.z, 4, 0.05, 0.03, 0.05, 0.05);
	}

	private static void cut(ServerLevel level, FiberEntity piece, double at, double gap) {
		Line line = null;
		for (Line l : LINES) {
			if (l.pieces.contains(piece)) line = l;
		}
		if (line != null && line.connected) {
			// What the drone still trails falls down with the rest.
			if (level.getEntity(line.drone) instanceof DroneEntity drone) {
				line.finish(spool(drone));
				drone.setFiberCut(true);
			} else {
				line.finish(line.end);
				CUT.add(line.drone);
			}
		}
		List<@Nullable FiberEntity> two = piece.split(level, at, gap, create(level));
		if (line != null) {
			if (two.get(0) == null) line.pieces.remove(piece);
			if (two.get(1) != null) line.pieces.add(two.get(1));
		}
	}

	/** A blast here tears every fiber within {@code reach} blocks. */
	static void blast(ServerLevel level, Vec3 c, double reach) {
		for (Line line : new ArrayList<>(LINES)) {
			if (line.level != level) continue;
			for (FiberEntity piece : new ArrayList<>(line.pieces)) {
				if (piece.isRemoved()) continue;
				FiberPiece.Near near = FiberPiece.near(piece.points(0), c.x, c.y, c.z, c.x, c.y, c.z);
				if (near != null && near.distance() < reach) {
					// As much of it is gone as was within reach.
					cut(level, piece, near.at(), 2 * Math.sqrt(reach * reach - near.distance() * near.distance()));
				}
			}
		}
	}

	// ------------------------------------------------------------------ looking after them

	/** Takes the oldest away until there aren't too many: first lines that no drone hangs on, then the first pieces of the longest. */
	private static void makeRoom() {
		int all = LINES.stream().mapToInt(line -> line.pieces.size()).sum();
		int loose = (int) LINES.stream().filter(line -> !line.connected).count();
		for (Iterator<Line> it = LINES.iterator(); it.hasNext() && (all > MAX_PIECES || loose > MAX_LINES); ) {
			Line line = it.next();
			if (!line.connected) {
				all -= line.pieces.size();
				loose--;
				line.remove();
				it.remove();
			}
		}
		for (; all > MAX_PIECES; all--) {
			Collections.max(LINES, Comparator.comparingInt(line -> line.pieces.size())).pieces.remove(0).discard();
		}
	}

	static void tick(MinecraftServer server) {
		if (LINES.isEmpty() || ++ticks % CHECK_TICKS != 0) {
			return;
		}
		long stays = ServerConfig.get().fiberStaysMinutes * 60L * 20;
		LINES.removeIf(line -> {
			// Pieces go with the chunk they're in.
			line.pieces.removeIf(Entity::isRemoved);
			boolean over = line.level.getGameTime() - line.used > stays || line.pieces.isEmpty() && !line.connected;
			if (over) line.remove();
			return over;
		});
	}

	static void clear() {
		LINES.clear();
		CUT.clear();
	}

	/** How many lines there are, and pieces of them (for the game test). */
	public static int[] count() {
		return new int[] {LINES.size(), LINES.stream().mapToInt(line -> line.pieces.size()).sum()};
	}
}
