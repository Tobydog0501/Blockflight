package net.blockflight.server;

import net.blockflight.block.JammerBlock;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.HandheldJammerItem;
import net.blockflight.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * How badly jammers drown a drone's links, 0..1. Drone Jammer blocks (while powered) jam everything within the
 * server's jammer radius, fully inside half of it; Handheld Jammers jam a cone in front of whoever holds right-click.
 * The result goes to the drone's synced data, where the pilot (static, failsafe at 1) and people watching see it.
 */
public final class Jamming {
	private Jamming() {
	}

	/** Updates a piloted drone's jamming. Called every server tick for every pilot session. */
	public static void update(ServerLevel level, DroneEntity drone) {
		drone.setJam((float) level(level, drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ()));
	}

	/** Jamming (0..1) at a point. */
	public static double level(ServerLevel level, double x, double y, double z) {
		ServerConfig cfg = ServerConfig.get();
		double jam = 0;
		int radius = cfg.jammerRadius;
		if (radius > 0) {
			BlockPos center = BlockPos.containing(x, y, z);
			jam = level.getPoiManager()
				.getInRange(type -> type.is(ModBlocks.JAMMER_POI), center, radius, PoiManager.Occupancy.ANY)
				.mapToDouble(poi -> {
					BlockState state = level.getBlockState(poi.getPos());
					if (!state.is(ModBlocks.DRONE_JAMMER) || !state.getValue(JammerBlock.POWERED)) {
						return 0;
					}
					return blockStrength(Vec3.atCenterOf(poi.getPos()).distanceTo(new Vec3(x, y, z)), radius);
				})
				.max().orElse(0);
		}
		int range = cfg.handheldJammerRange;
		if (range > 0 && jam < 1) {
			Vec3 target = new Vec3(x, y, z);
			for (ServerPlayer p : level.players()) {
				if (!HandheldJammerItem.isJamming(p)) {
					continue;
				}
				Vec3 eye = p.getEyePosition();
				Vec3 to = target.subtract(eye);
				double dist = to.length();
				if (dist > range || dist < 1e-3) {
					continue;
				}
				double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(p.getLookAngle())))));
				jam = Math.max(jam, handheldStrength(dist, range, angle, cfg.handheldJammerAngle));
			}
		}
		return Math.min(1, jam);
	}

	/** A jammer block: nothing at the radius, rising to full jamming at half of it. */
	static double blockStrength(double dist, double radius) {
		return 1 - smoothstep(radius * 0.5, radius, dist);
	}

	/** A handheld jammer: full within 60% of its range and half its cone, fading out to the edges of both. */
	static double handheldStrength(double dist, double range, double angleDeg, double coneDeg) {
		if (angleDeg > coneDeg) {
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
