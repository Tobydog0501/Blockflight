package net.blockflight.server;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.block.JammerBlock;
import net.blockflight.block.LoadedBlocks;
import net.blockflight.block.SignalLoss;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.HandheldJammerItem;
import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.blockflight.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * How badly jammers drown a drone's links, 0..1. Drone Jammer blocks (while powered) jam everything within the
 * server's jammer radius, fully inside half of it; Handheld Jammers jam a cone in front of whoever holds right-click.
 * What's in the way, in a straight line, takes from a jammer's reach what it takes from a drone's video signal ({@link
 * SignalLoss}): ten blocks of stone a third, one of metal all of it.
 * The result goes to the drone's synced data, where the pilot (static, failsafe at 1) and people watching see it.
 */
public final class Jamming {
	/** Only touched on the server thread. */
	private static final SignalLoss SIGNAL = new SignalLoss();

	private Jamming() {
	}

	/**
	 * The jammer blocks around one flying drone. Finding them means asking for thousands of chunk sections, so that's done
	 * twice a second, or sooner if the drone has moved far; whether they're on and how close is checked every tick.
	 */
	static final class Nearby {
		private static final int LOOKUP_TICKS = 10;
		/** Looked up again after this many blocks, and that much further out than the jammers reach. */
		private static final int MARGIN = 16;
		private @Nullable BlockPos center;
		private int reach;
		private long next;
		private List<BlockPos> jammers = List.of();

		private List<BlockPos> jammers(ServerLevel level, BlockPos at, int radius) {
			long time = level.getGameTime();
			if (center != null && time < next && radius == reach && center.distSqr(at) < MARGIN * MARGIN) {
				return jammers;
			}
			center = at;
			reach = radius;
			next = time + LOOKUP_TICKS;
			jammers = new ArrayList<>();
			int r = radius + MARGIN;
			for (int x = at.getX() - r >> 4; x <= at.getX() + r >> 4; x++) {
				for (int z = at.getZ() - r >> 4; z <= at.getZ() + r >> 4; z++) {
					// A jammer in a chunk that isn't loaded doesn't run, and asking for it would read it from disk.
					if (level.getChunkSource().getChunkNow(x, z) != null) {
						level.getPoiManager().getInChunk(type -> type.is(ModBlocks.JAMMER_POI), new ChunkPos(x, z), PoiManager.Occupancy.ANY)
							.forEach(poi -> jammers.add(poi.getPos()));
					}
				}
			}
			return jammers;
		}
	}

	/** Updates a piloted drone's jamming. Called every server tick for every pilot session, with that session's jammers. */
	static void update(ServerLevel level, DroneEntity drone, Nearby nearby) {
		if (drone.onFiber()) {
			drone.setJam(0);
			return;
		}
		drone.setJam((float) jam(level, new Vec3(drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ()), nearby));
	}

	/** Forgets the blocks it knows (another world may have other tags). */
	static void clearCache() {
		SIGNAL.clear();
	}

	/** Jamming (0..1) at a point. */
	private static double jam(ServerLevel level, Vec3 at, Nearby nearby) {
		ServerConfig cfg = ServerConfig.get();
		SIGNAL.setWaterLossPercent(cfg.waterSignalLossPercent);
		LoadedBlocks blocks = new LoadedBlocks(level);
		double jam = 0;
		int radius = cfg.jammerRadius;
		if (radius > 0) {
			for (BlockPos pos : nearby.jammers(level, BlockPos.containing(at), radius)) {
				Vec3 from = Vec3.atCenterOf(pos);
				double dist = from.distanceTo(at);
				if (dist >= radius) {
					continue;
				}
				BlockState state = blocks.get(pos.getX(), pos.getY(), pos.getZ());
				if (state != null && state.is(ModBlocks.DRONE_JAMMER) && state.getValue(JammerBlock.POWERED)) {
					jam = Math.max(jam, blockStrength(dist, radius * reach(field(blocks, pos), from, at)));
				}
			}
		}
		int range = cfg.handheldJammerRange;
		if (range > 0 && jam < 1) {
			for (ServerPlayer p : level.players()) {
				if (!HandheldJammerItem.isJamming(p)) {
					continue;
				}
				Vec3 eye = p.getEyePosition();
				Vec3 to = at.subtract(eye);
				double dist = to.length();
				if (dist > range || dist < 1e-3) {
					continue;
				}
				double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(p.getLookAngle())))));
				if (angle <= cfg.handheldJammerAngle) {
					jam = Math.max(jam, handheldStrength(dist, range * reach(field(blocks, null), eye, at), angle, cfg.handheldJammerAngle));
				}
			}
		}
		return Math.min(1, jam);
	}

	/** The world as a jammer's signal sees it. The jammer itself isn't in its own way. */
	private static SignalPaths.Field field(LoadedBlocks blocks, @Nullable BlockPos jammer) {
		return (x, y, z, vtx) -> {
			BlockState state = blocks.get(x, y, z);
			if (state == null || (jammer != null && x == jammer.getX() && y == jammer.getY() && z == jammer.getZ())) {
				return 0;
			}
			return SIGNAL.loss(state, vtx);
		};
	}

	/** How much of a radio's reach (0..1) is left behind what's on the straight line from here to there. */
	static double reach(LoadedBlocks blocks, Vec3 from, Vec3 to) {
		SIGNAL.setWaterLossPercent(ServerConfig.get().waterSignalLossPercent);
		return reach(field(blocks, null), from, to);
	}

	private static double reach(SignalPaths.Field field, Vec3 from, Vec3 to) {
		return reach(field, from.x, from.y, from.z, to.x, to.y, to.z);
	}

	/** How much of a jammer's reach (0..1) is left behind what's on the straight line from it to the drone. */
	static double reach(SignalPaths.Field field, double ax, double ay, double az, double bx, double by, double bz) {
		return Math.max(0, 1 - SignalPaths.straight(field, Vtx.MW400, ax, ay, az, bx, by, bz, 1));
	}

	/** A jammer block: nothing at the radius, rising to full jamming at half of it. */
	static double blockStrength(double dist, double radius) {
		return radius <= 0 ? 0 : 1 - smoothstep(radius * 0.5, radius, dist);
	}

	/** A handheld jammer: full within 60% of its range and half its cone, fading out to the edges of both. */
	static double handheldStrength(double dist, double range, double angleDeg, double coneDeg) {
		if (range <= 0 || angleDeg > coneDeg) {
			return 0;
		}
		double byDistance = 1 - smoothstep(range * 0.6, range, dist);
		double byAngle = 1 - smoothstep(coneDeg * 0.5, coneDeg, angleDeg);
		return byDistance * byAngle;
	}

	private static double smoothstep(double e0, double e1, double x) {
		double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
		return t * t * (3 - 2 * t);
	}
}
