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
import org.joml.Vector3d;

/** Collides the drone's physics box against Minecraft block shapes. */
public final class LevelCollider implements Collider {
	private final Level level;

	public LevelCollider(Level level) {
		this.level = level;
	}

	@Override
	public Vector3d collide(Vector3d c, double hw, double hh, Vector3d d, Vector3d out) {
		AABB box = new AABB(c.x - hw, c.y - hh, c.z - hw, c.x + hw, c.y + hh, c.z + hw);
		Vec3 res = Entity.collideBoundingBox((Entity) null, new Vec3(d.x, d.y, d.z), box, level, List.of());
		return out.set(res.x, res.y, res.z);
	}

	@Override
	public boolean inWater(Vector3d c, double hw, double hh) {
		BlockPos pos = BlockPos.containing(c.x, c.y, c.z);
		FluidState fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.WATER) && c.y < pos.getY() + fluid.getHeight(level, pos);
	}
}
