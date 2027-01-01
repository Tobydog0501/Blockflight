package net.blockflight.entity;

import java.util.Optional;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * A flying drone as somebody saw it who shot at it: a little behind where it is now, as every picture of something that moves is a little old. Nobody knows that to the
 * millisecond, so it's all the way the drone made around that moment, not one point on it. Only good for the tick it was made in.
 */
public final class SeenBox extends AABB {
	/** How much of its way (ticks), to both sides of the moment. */
	static final double AROUND = 1;
	/** A bullet that passes it this close (blocks) still hits it. */
	static final double MARGIN = 0.08;
	/** The way is tried in steps of this length (blocks): its frame isn't wider. But not in more than so many to each side. */
	private static final double STEP = 0.04;
	private static final int STEPS = 32;

	private final DroneHitboxes parts;
	private final DroneTrail trail;
	private final double ago;
	/** Steps to each side of the moment. */
	private final int steps;

	private SeenBox(AABB around, DroneHitboxes parts, DroneTrail trail, double ago, int steps) {
		super(around.minX, around.minY, around.minZ, around.maxX, around.maxY, around.maxZ);
		this.parts = parts;
		this.trail = trail;
		this.ago = ago;
		this.steps = steps;
	}

	/** @param ago how many ticks before the newest point of its trail it was seen */
	static SeenBox of(DroneHitboxes parts, DroneTrail trail, double ago) {
		Vector3d first = trail.position(Math.max(0, ago - AROUND), new Vector3d());
		Vector3d middle = trail.position(ago, new Vector3d());
		Vector3d last = trail.position(ago + AROUND, new Vector3d());
		int steps = Math.min(STEPS, (int) Math.ceil(Math.max(first.distance(middle), middle.distance(last)) / STEP));
		double reach = parts.reach() + MARGIN;
		AABB around = new AABB(first.x, first.y, first.z, last.x, last.y, last.z).minmax(new AABB(middle.x, middle.y, middle.z, middle.x, middle.y, middle.z)).inflate(reach);
		return new SeenBox(around, parts, trail, ago, steps);
	}

	@Override
	public Optional<Vec3> clip(Vec3 from, Vec3 to) {
		double then = hit(from, to);
		if (Double.isNaN(then)) return Optional.empty();
		double t = at(then, from, to);
		return Optional.of(from.lerp(to, t));
	}

	/**
	 * When (ticks ago) a shot along this line hits it, or NaN if it never does. It's the likeliest moment in which it does, so that a good shot finds the part it was aimed
	 * at, as if the drone hung still there.
	 */
	private double hit(Vec3 from, Vec3 to) {
		for (int i = 0; i <= steps; i++) {
			double away = steps == 0 ? 0 : AROUND * i / steps;
			if (at(ago - away, from, to) >= 0) return ago - away;
			if (i > 0 && at(ago + away, from, to) >= 0) return ago + away;
		}
		return Double.NaN;
	}

	/** How far along the line (0..1) it meets the drone as that was then, or -1. */
	private double at(double then, Vec3 from, Vec3 to) {
		Vector3d c = trail.position(then, new Vector3d());
		return parts.firstHit(trail.rotation(then, new Quaterniond()), MARGIN, new Vector3d(from.x - c.x, from.y - c.y, from.z - c.z), new Vector3d(to.x - c.x, to.y - c.y, to.z - c.z));
	}

	/** The drone as a shot along this line finds it: at the moment in which it's hit, or null if it never is. */
	@Nullable DroneBox against(Vec3 from, Vec3 to) {
		double then = hit(from, to);
		if (Double.isNaN(then)) return null;
		Vector3d c = trail.position(then, new Vector3d());
		return DroneBox.of(parts, new Vec3(c.x, c.y, c.z), trail.rotation(then, new Quaterniond()));
	}
}
