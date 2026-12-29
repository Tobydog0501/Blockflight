package net.blockflight.entity;

import java.util.Optional;
import net.blockflight.fiber.FiberPiece;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The bounding box of a piece of fiber. To Minecraft it's the box around it, but asked whether a line hits it, it answers for the thread itself, as a {@link
 * DroneBox} does for a drone: so the crosshair has to meet the thread, not the air around it.
 */
final class FiberBox extends AABB {
	/** x, y and z of its points in the world. */
	private final double[] points;
	/** How close to it the crosshair has to point. */
	private final double reach;

	private FiberBox(double[] points, double reach, double[] b) {
		super(b[0] - reach, b[1] - reach, b[2] - reach, b[3] + reach, b[4] + reach, b[5] + reach);
		this.points = points;
		this.reach = reach;
	}

	/** Around these points, of which there has to be one. */
	static FiberBox of(double[] points, double reach) {
		double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		for (int i = 0; i < points.length; i++) {
			b[i % 3] = Math.min(b[i % 3], points[i]);
			b[i % 3 + 3] = Math.max(b[i % 3 + 3], points[i]);
		}
		return new FiberBox(points, reach, b);
	}

	@Override
	public Optional<Vec3> clip(Vec3 from, Vec3 to) {
		double t = FiberPiece.hit(points, from.x, from.y, from.z, to.x, to.y, to.z, reach);
		return t < 0 ? Optional.empty() : Optional.of(from.lerp(to, t));
	}

	/** Who stands in the box around a thread that hangs in the air doesn't touch it. */
	@Override
	public boolean contains(double x, double y, double z) {
		FiberPiece.Near near = FiberPiece.near(points, x, y, z, x, y, z);
		return near != null && near.distance() <= reach;
	}

	@Override
	public AABB inflate(double x, double y, double z) {
		return x == y && y == z ? of(points, reach + x) : super.inflate(x, y, z);
	}
}
