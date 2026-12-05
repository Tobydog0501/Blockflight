package net.blockflight.entity;

import java.util.List;
import net.blockflight.physics.Collider;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

/** Collides the drone's physics box against Minecraft block shapes. */
public final class LevelCollider implements Collider {
	/** Farthest (blocks) {@link #depenetrate} lifts a box before deciding it is buried and leaving it alone. */
	private static final double MAX_LIFT = 1.5;
	/** Gap left under a lifted box, well above vanilla's 1e-7 collision tolerance. */
	private static final double LIFT_GAP = 1e-6;

	private final Level level;

	public LevelCollider(Level level) {
		this.level = level;
	}

	@Override
	public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
		Vec3 res = Entity.collideBoundingBox((Entity) null, new Vec3(d.x, d.y, d.z), box(c, hw, hh), level, List.of());
		return out.set(res.x, res.y, res.z);
	}

	@Override
	public boolean inWater(Vector3d c, double hw, double hh) {
		BlockPos pos = BlockPos.containing(c.x, c.y, c.z);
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
