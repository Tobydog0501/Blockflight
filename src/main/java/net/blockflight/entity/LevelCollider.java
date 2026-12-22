package net.blockflight.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.blockflight.physics.Collider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * Collides the drone's physics box against Minecraft block shapes, the same way as
 * {@code Entity.collideBoundingBox(null, movement, box, level, List.of())}.
 *
 * <p>Make a new one for each frame or tick, and don't keep it longer: it caches the block shapes around the drone, so
 * the physics steps in between (8 or more a frame, 25 a server tick) don't each scan the blocks again. The cache covers
 * a region around the step's swept box and is refilled whenever a step's swept box leaves it. Each step collides with
 * the cached shapes whose bounds overlap its swept box: all the shapes vanilla would find there (in the same order),
 * plus at most a few whose bounds overlap but whose shape doesn't, which can't limit the movement.
 */
public final class LevelCollider implements Collider {
	/** Farthest (blocks) {@link #depenetrate} moves a box before deciding it is buried and leaving it alone. */
	private static final double MAX_WAY_OUT = 1.5;
	/** Gap left around a freed box, well above vanilla's 1e-7 collision tolerance. */
	private static final double FREE_GAP = 1e-6;
	/** {@link #wayOut} gives up after this many pushes, and overlaps smaller than this don't count. */
	private static final int WAY_OUT_PUSHES = 6;
	private static final double WAY_OUT_TOLERANCE = 1e-9;
	/** How far (blocks) past a step's swept box the cached region reaches... */
	private static final double CACHE_MARGIN = 0.25;
	/** ...plus this many more steps of the same movement, up to {@link #CACHE_MAX_LOOKAHEAD} blocks. */
	private static final double CACHE_LOOKAHEAD_STEPS = 8;
	private static final double CACHE_MAX_LOOKAHEAD = 2;

	private final Level level;
	private final BlockPos.MutableBlockPos waterPos = new BlockPos.MutableBlockPos();
	/** The cached shapes, and their bounds as minX, minY, minZ, maxX, maxY, maxZ per shape. */
	private final List<VoxelShape> shapes = new ArrayList<>();
	private double[] bounds = new double[6 * 16];
	/** The cached shapes in the way of the current step. */
	private final List<VoxelShape> hits = new ArrayList<>();
	private boolean cached;
	private double minX;
	private double minY;
	private double minZ;
	private double maxX;
	private double maxY;
	private double maxZ;

	public LevelCollider(Level level) {
		this.level = level;
	}

	@Override
	public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
		double x0 = c.x - half.x();
		double y0 = c.y - half.y();
		double z0 = c.z - half.z();
		double x1 = c.x + half.x();
		double y1 = c.y + half.y();
		double z1 = c.z + half.z();
		// The swept box (AABB.expandTowards), which is what vanilla collects the shapes in.
		double sx0 = x0 + Math.min(0, d.x);
		double sy0 = y0 + Math.min(0, d.y);
		double sz0 = z0 + Math.min(0, d.z);
		double sx1 = x1 + Math.max(0, d.x);
		double sy1 = y1 + Math.max(0, d.y);
		double sz1 = z1 + Math.max(0, d.z);
		if (!cached || sx0 < minX || sy0 < minY || sz0 < minZ || sx1 > maxX || sy1 > maxY || sz1 > maxZ) {
			double step = Math.max(Math.abs(d.x), Math.max(Math.abs(d.y), Math.abs(d.z)));
			double m = CACHE_MARGIN + Math.min(CACHE_MAX_LOOKAHEAD, CACHE_LOOKAHEAD_STEPS * step);
			minX = sx0 - m;
			minY = sy0 - m;
			minZ = sz0 - m;
			maxX = sx1 + m;
			maxY = sy1 + m;
			maxZ = sz1 + m;
			fill(new AABB(minX, minY, minZ, maxX, maxY, maxZ));
		}
		hits.clear();
		for (int k = 0, n = shapes.size(); k < n; k++) {
			int i = k * 6;
			if (bounds[i] < sx1 && bounds[i + 3] > sx0 && bounds[i + 1] < sy1 && bounds[i + 4] > sy0 && bounds[i + 2] < sz1 && bounds[i + 5] > sz0) {
				hits.add(shapes.get(k));
			}
		}
		if (hits.isEmpty()) {
			return out.set(d); // like vanilla with nothing to collide with
		}
		// Entity.collideWithShapes: Y first, then the horizontal axis with the larger movement (Direction.axisStepOrder).
		AABB box = new AABB(x0, y0, z0, x1, y1, z1);
		double ry = d.y != 0 ? Shapes.collide(Direction.Axis.Y, box, hits, d.y) : 0;
		double rx = 0;
		double rz = 0;
		if (Math.abs(d.x) < Math.abs(d.z)) {
			if (d.z != 0) rz = Shapes.collide(Direction.Axis.Z, box.move(0, ry, 0), hits, d.z);
			if (d.x != 0) rx = Shapes.collide(Direction.Axis.X, box.move(0, ry, rz), hits, d.x);
		} else {
			if (d.x != 0) rx = Shapes.collide(Direction.Axis.X, box.move(0, ry, 0), hits, d.x);
			if (d.z != 0) rz = Shapes.collide(Direction.Axis.Z, box.move(rx, ry, 0), hits, d.z);
		}
		return out.set(rx, ry, rz);
	}

	private void fill(AABB region) {
		shapes.clear();
		for (VoxelShape shape : level.getBlockCollisions(null, region)) {
			int i = shapes.size() * 6;
			if (i + 6 > bounds.length) {
				bounds = Arrays.copyOf(bounds, bounds.length * 2);
			}
			bounds[i] = shape.min(Direction.Axis.X);
			bounds[i + 1] = shape.min(Direction.Axis.Y);
			bounds[i + 2] = shape.min(Direction.Axis.Z);
			bounds[i + 3] = shape.max(Direction.Axis.X);
			bounds[i + 4] = shape.max(Direction.Axis.Y);
			bounds[i + 5] = shape.max(Direction.Axis.Z);
			shapes.add(shape);
		}
		cached = true;
	}

	@Override
	public boolean inWater(Vector3d c) {
		BlockPos pos = waterPos.set(c.x, c.y, c.z);
		FluidState fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.WATER) && c.y < pos.getY() + fluid.getHeight(level, pos);
	}

	@Override
	public boolean depenetrate(Vector3d c, Vector3dc half) {
		AABB box = new AABB(c.x - half.x(), c.y - half.y(), c.z - half.z(), c.x + half.x(), c.y + half.y(), c.z + half.z());
		Vec3 way = wayOut(level, box.inflate(FREE_GAP), MAX_WAY_OUT);
		if (way == null || way.equals(Vec3.ZERO)) {
			return false; // free, or buried: moving it far would only teleport it somewhere odd
		}
		c.add(way.x, way.y, way.z);
		return true;
	}

	/**
	 * How to move a box that overlaps blocks so that it's free: out of each block shape by the shortest way, the deepest
	 * overlap first (for floors and walls that is exact). Zero if it is free already, null if it would have to move more
	 * than {@code max} blocks or doesn't come free.
	 */
	public static @Nullable Vec3 wayOut(Level level, AABB box, double max) {
		Vec3 way = Vec3.ZERO;
		for (int push = 0; push <= WAY_OUT_PUSHES; push++) {
			AABB at = box.move(way);
			// The overlap that needs the longest way out, and that way (its shortest one).
			Vec3 next = null;
			double deepest = WAY_OUT_TOLERANCE;
			for (VoxelShape shape : level.getBlockCollisions(null, at)) {
				for (AABB part : shape.toAabbs()) {
					if (!part.intersects(at)) continue;
					double[] ways = {
						part.maxX - at.minX, part.minX - at.maxX,
						part.maxY - at.minY, part.minY - at.maxY,
						part.maxZ - at.minZ, part.minZ - at.maxZ,
					};
					int shortest = 0;
					for (int w = 1; w < 6; w++) {
						if (Math.abs(ways[w]) < Math.abs(ways[shortest])) shortest = w;
					}
					double length = Math.abs(ways[shortest]);
					if (length > deepest) {
						deepest = length;
						next = new Vec3(shortest / 2 == 0 ? ways[shortest] : 0, shortest / 2 == 1 ? ways[shortest] : 0,
							shortest / 2 == 2 ? ways[shortest] : 0);
					}
				}
			}
			if (next == null) {
				return way;
			}
			way = way.add(next);
			if (way.lengthSqr() > max * max) {
				return null;
			}
		}
		return null;
	}
}
