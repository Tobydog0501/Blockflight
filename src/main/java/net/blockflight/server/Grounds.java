package net.blockflight.server;

import net.blockflight.npc.Routes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Where the ground is. */
public final class Grounds {
	private Grounds() {
	}

	/** The height of the first free block above everything that stands here: water and leaves too. A chunk that isn't loaded is never read: it counts as low. */
	public static int top(ServerLevel level, int x, int z) {
		return level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) : level.getMinY();
	}

	public static Routes.Ground of(ServerLevel level) {
		return (x, z) -> top(level, x, z);
	}

	/** How high something that falls from here comes to lie. If there's nothing under it: below the world. */
	public static double under(ServerLevel level, Vec3 from) {
		double y = from.y + 0.01;
		// Step by step, and a short one first: Minecraft begins to look a thousandth of the way further on, which must not be in the ground already.
		for (double step = 5; y > level.getMinY(); step = 50) {
			Vec3 top = new Vec3(from.x, y, from.z);
			//? if >=1.21 {
			BlockHitResult hit = level.clip(new ClipContext(top, top.subtract(0, step, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				net.minecraft.world.phys.shapes.CollisionContext.empty()));
			//?} else {
			/*// (It wants an entity, whose feet it asks about. One that isn't anywhere will do.)
			BlockHitResult hit = level.clip(new ClipContext(top, top.subtract(0, step, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityType.MARKER, level)));
			*///?}
			if (hit.getType() != HitResult.Type.MISS) return Math.min(from.y, hit.getLocation().y);
			y -= step - 0.1;
		}
		return level.getMinY() - 64;
	}
}
