package net.blockflight.entity;

import java.util.Optional;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/**
 * A drone's bounding box. To Minecraft it's the box around the whole drone, lined up with the block grid like any other. But
 * asked whether a line hits it, which is how arrows, bullets and the crosshair find what they hit, it answers for the parts
 * of the drone ({@link DroneHitboxes}), turned as the drone is. So a shot between the props misses, and that goes for other
 * mods' guns too (TaCZ), without a mixin anywhere.
 */
public final class DroneBox extends AABB {
	private final DroneHitboxes parts;
	private final Vec3 center;
	private final Quaterniondc rot;
	/** Every part is this much bigger on all sides: Minecraft does that for the thickness of what's shot. */
	private final double margin;
	private final double[] bounds;

	private DroneBox(DroneHitboxes parts, Vec3 center, Quaterniondc rot, double margin, double[] bounds) {
		super(center.x + bounds[0] - margin, center.y + bounds[1] - margin, center.z + bounds[2] - margin,
			center.x + bounds[3] + margin, center.y + bounds[4] + margin, center.z + bounds[5] + margin);
		this.parts = parts;
		this.center = center;
		this.rot = rot;
		this.margin = margin;
		this.bounds = bounds;
	}

	/** @param center the quad's centre; {@code rot} isn't copied, so don't change it afterwards */
	static DroneBox of(DroneHitboxes parts, Vec3 center, Quaterniondc rot) {
		return new DroneBox(parts, center, rot, 0, parts.bounds(rot));
	}

	/** Where the line first hits a part (at its start if that is inside one). */
	@Override
	public Optional<Vec3> clip(Vec3 from, Vec3 to) {
		double t = parts.firstHit(rot, margin, fromCenter(from), fromCenter(to));
		return t < 0 ? Optional.empty() : Optional.of(from.lerp(to, t));
	}

	/** The part a shot along this line hits, see {@link DroneHitboxes#partOn}. */
	int partOn(Vec3 from, Vec3 to, double reach) {
		return parts.partOn(rot, fromCenter(from), fromCenter(to), reach);
	}

	/** The middle of a part, or the quad's centre if it has no such part. */
	Vec3 middle(int part) {
		for (DroneHitboxes.Box b : parts.boxes()) {
			if (b.part() == part) {
				Vector3d m = rot.transform(new Vector3d((b.x0() + b.x1()) / 2, (b.y0() + b.y1()) / 2, (b.z0() + b.z1()) / 2));
				return center.add(m.x, m.y, m.z);
			}
		}
		return center;
	}

	private Vector3d fromCenter(Vec3 v) {
		return new Vector3d(v.x - center.x, v.y - center.y, v.z - center.z);
	}

	@Override
	public AABB inflate(double x, double y, double z) {
		return x == y && y == z ? new DroneBox(parts, center, rot, margin + x, bounds) : super.inflate(x, y, z);
	}

	@Override
	public AABB move(double x, double y, double z) {
		return new DroneBox(parts, center.add(x, y, z), rot, margin, bounds);
	}

	/** TaCZ stretches the boxes of moving targets, and calls this for ones at rest too. */
	@Override
	public AABB expandTowards(double x, double y, double z) {
		return x == 0 && y == 0 && z == 0 ? this : super.expandTowards(x, y, z);
	}
}
