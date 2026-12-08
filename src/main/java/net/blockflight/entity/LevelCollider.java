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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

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
	/** Farthest (blocks) {@link #depenetrate} lifts a box before deciding it is buried and leaving it alone. */
	private static final double MAX_LIFT = 1.5;
	/** Gap left under a lifted box, well above vanilla's 1e-7 collision tolerance. */
	private static final double LIFT_GAP = 1e-6;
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
	public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
		double x0 = c.x - hw;
		double y0 = c.y - hh;
		double z0 = c.z - hw;
		double x1 = c.x + hw;
		double y1 = c.y + hh;
		double z1 = c.z + hw;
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
	public boolean inWater(Vector3d c, double hw, double hh) {
		BlockPos pos = waterPos.set(c.x, c.y, c.z);
		FluidState fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.WATER) && c.y < pos.getY() + fluid.getHeight(level, pos);
	}

	@Override
	public boolean depenetrate(Vector3d c, double hw, double hh) {
		double startY = c.y;
		for (int i = 0; i < 3; i++) {
			AABB box = box(c, hw, hh);
			double top = Double.NEGATIVE_INFINITY;
			for (VoxelShape shape : level.getBlockCollisions(null, box)) {
				for (AABB part : shape.toAabbs()) {
					if (part.intersects(box)) {
						top = Math.max(top, part.maxY);
					}
				}
			}
			if (top == Double.NEGATIVE_INFINITY) {
				return c.y != startY;
			}
			c.y = top + hh + LIFT_GAP;
			if (c.y - startY > MAX_LIFT) {
				break;
			}
		}
		c.y = startY; // buried, or wedged under a ceiling: lifting would only teleport it somewhere odd
		return false;
	}

	private static AABB box(Vector3d c, double hw, double hh) {
		return new AABB(c.x - hw, c.y - hh, c.z - hw, c.x + hw, c.y + hh, c.z + hw);
	}
}
