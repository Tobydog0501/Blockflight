package net.blockflight.client.session;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.DroneProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Computes where the camera goes for the three FPV camera views. */
public final class FpvCamera {
	/** Camera mount offset in the drone's body frame (slightly up and forward of center). */
	private static final Vector3d MOUNT = new Vector3d(0, 0.025, -0.07);
	/** Vanilla's near clipping plane (blocks in front of the camera), the same in every supported version. */
	private static final double NEAR_PLANE = 0.05;
	/** Room left between the near plane and a block it was pushed off. */
	private static final double NEAR_MARGIN = 0.005;
	/** Farthest (blocks) the camera is moved to keep the near plane out of blocks; past that it stays where it is. */
	private static final double MAX_PUSH = 0.5;

	public final Quaternionf rotation = new Quaternionf();
	public Vec3 position = Vec3.ZERO;
	public boolean detached;
	/** If true, {@link #rotation} is used; otherwise yaw/pitch are used like vanilla. */
	public boolean fullRotation;
	public float yRot;
	public float xRot;

	private float chaseYaw = Float.NaN;
	/** The down camera's heading (radians about Y), kept while the nose points straight up or down. */
	private double downYaw;
	private final java.util.Random shake = new java.util.Random();

	/** Where the FPV camera was last put and how it was turned (for the OSD's drop marker). */
	public static Vec3 lastPosition = Vec3.ZERO;
	public static final Quaterniond lastRotation = new Quaterniond();

	public boolean compute(FpvSession session, float partialTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (!session.active() || mc.player == null || mc.level == null) {
			return false;
		}
		DroneProfile profile = ProfileStore.active();
		Vector3d dronePos = session.interpolatedPos(new Vector3d());
		Quaterniond droneRot = session.interpolatedRot(new Quaterniond());

		switch (ClientConfig.get().cameraView) {
			case FPV -> {
				Quaterniond cam;
				if (session.cameraDown()) {
					// A stabilized belly camera: straight down, the top of the picture toward the heading.
					Vector3d f = droneRot.transform(new Vector3d(0, 0, -1));
					if (f.x * f.x + f.z * f.z > 0.0025) {
						downYaw = Math.atan2(-f.x, -f.z);
					}
					cam = new Quaterniond().rotateY(downYaw).rotateX(-Math.PI / 2);
				} else {
					cam = new Quaterniond(droneRot).rotateX(Math.toRadians(profile.cameraAngle));
				}
				double vib = profile.cameraShake * session.state().motor;
				if (vib > 0.001) {
					double a = Math.toRadians(0.35) * vib;
					cam.rotateX(shake.nextGaussian() * a).rotateY(shake.nextGaussian() * a);
				}
				Vector3d mount = droneRot.transform(new Vector3d(MOUNT));
				position = new Vec3(dronePos.x + mount.x, dronePos.y + mount.y, dronePos.z + mount.z);
				position = clearNearPlane(mc.level, position, cam, fpvVerticalFov());
				rotation.set((float) cam.x, (float) cam.y, (float) cam.z, (float) cam.w);
				lastPosition = position;
				lastRotation.set(cam);
				fullRotation = true;
				detached = false;
				chaseYaw = Float.NaN;
			}
			case CHASE -> {
				Vector3d f = droneRot.transform(new Vector3d(0, 0, -1));
				float targetYaw = (Math.abs(f.y) < 0.95) ? (float) Math.toDegrees(Math.atan2(-f.x, f.z)) : (Float.isNaN(chaseYaw) ? 0 : chaseYaw);
				if (Float.isNaN(chaseYaw)) chaseYaw = targetYaw;
				chaseYaw += Mth.wrapDegrees(targetYaw - chaseYaw) * 0.15F;
				double yawRad = Math.toRadians(chaseYaw);
				Vec3 back = new Vec3(Math.sin(yawRad), 0, -Math.cos(yawRad)); // opposite of forward
				Vec3 target = new Vec3(dronePos.x, dronePos.y, dronePos.z);
				Vec3 wanted = target.add(back.scale(1.8)).add(0, 0.6, 0);
				HitResult hit = mc.level.clip(new ClipContext(target, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
				position = hit.getType() == HitResult.Type.MISS ? wanted : hit.getLocation().add(target.subtract(hit.getLocation()).normalize().scale(0.1));
				lookAt(position, target);
				fullRotation = false;
				detached = true;
			}
			case LINE_OF_SIGHT -> {
				position = session.pilotEye(partialTicks);
				lookAt(position, new Vec3(dronePos.x, dronePos.y, dronePos.z));
				fullRotation = false;
				detached = true;
				chaseYaw = Float.NaN;
			}
		}
		return true;
	}

	/** The FPV view from someone else's drone, as their goggles show it (video channels). */
	public void computeWatched(DroneEntity d, float partialTicks) {
		Vec3 p = d.getPosition(partialTicks);
		Quaternionf q = d.rotO.slerp(d.rot, partialTicks, new Quaternionf());
		Quaterniond droneRot = new Quaterniond(q.x, q.y, q.z, q.w);
		Quaterniond cam = new Quaterniond(droneRot).rotateX(Math.toRadians(d.cameraAngle()));
		Vector3d mount = droneRot.transform(new Vector3d(MOUNT));
		position = new Vec3(p.x + mount.x, p.y + DroneEntity.CENTER_OFFSET + mount.y, p.z + mount.z);
		position = clearNearPlane(d.level(), position, cam, verticalFov(d.cameraFov()));
		rotation.set((float) cam.x, (float) cam.y, (float) cam.z, (float) cam.w);
		fullRotation = true;
		detached = false;
		chaseYaw = Float.NaN;
	}

	/**
	 * Moves the camera just far enough that its near clipping plane stays out of blocks. The FPV camera rides a few
	 * centimetres off the frame, so with the drone upside down on the ground (or its nose against a wall) the near plane
	 * would cut into the block and the picture show the void behind it instead of the ground. Pushes the box around the
	 * camera and the near plane's corners out of each block shape it overlaps, the shallowest way out first; for floors
	 * and walls that is exact, so the camera only moves when the plane would really go in.
	 */
	public static Vec3 clearNearPlane(Level level, Vec3 eye, Quaterniond cam, double verticalFovDegrees) {
		Minecraft mc = Minecraft.getInstance();
		double aspect = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
		double tanV = Math.tan(Math.toRadians(Mth.clamp(verticalFovDegrees, 1, 179)) / 2);
		double tanH = tanV * aspect;
		Vector3d f = cam.transform(new Vector3d(0, 0, -1));
		Vector3d u = cam.transform(new Vector3d(0, 1, 0));
		Vector3d r = cam.transform(new Vector3d(1, 0, 0));
		// The box (relative to the camera) holding the camera and the near plane's four corners.
		double[] lo = {0, 0, 0};
		double[] hi = {0, 0, 0};
		for (int k = 0; k < 4; k++) {
			double sh = (k & 1) == 0 ? tanH : -tanH;
			double sv = (k & 2) == 0 ? tanV : -tanV;
			double[] c = {
				NEAR_PLANE * (f.x + r.x * sh + u.x * sv),
				NEAR_PLANE * (f.y + r.y * sh + u.y * sv),
				NEAR_PLANE * (f.z + r.z * sh + u.z * sv),
			};
			for (int a = 0; a < 3; a++) {
				lo[a] = Math.min(lo[a], c[a]);
				hi[a] = Math.max(hi[a], c[a]);
			}
		}
		double x = eye.x;
		double y = eye.y;
		double z = eye.z;
		for (int pass = 0; pass < 4; pass++) {
			AABB box = new AABB(x + lo[0] - NEAR_MARGIN, y + lo[1] - NEAR_MARGIN, z + lo[2] - NEAR_MARGIN,
				x + hi[0] + NEAR_MARGIN, y + hi[1] + NEAR_MARGIN, z + hi[2] + NEAR_MARGIN);
			// The overlap that needs the longest way out, and that way (its shortest one).
			double pushX = 0;
			double pushY = 0;
			double pushZ = 0;
			double deepest = 0;
			for (VoxelShape shape : level.getBlockCollisions(null, box)) {
				for (AABB part : shape.toAabbs()) {
					if (!part.intersects(box)) continue;
					double[] ways = {
						part.maxX - box.minX, -(box.maxX - part.minX),
						part.maxY - box.minY, -(box.maxY - part.minY),
						part.maxZ - box.minZ, -(box.maxZ - part.minZ),
					};
					int shortest = 0;
					for (int w = 1; w < 6; w++) {
						if (Math.abs(ways[w]) < Math.abs(ways[shortest])) shortest = w;
					}
					double length = Math.abs(ways[shortest]);
					if (length > deepest) {
						deepest = length;
						pushX = shortest / 2 == 0 ? ways[shortest] : 0;
						pushY = shortest / 2 == 1 ? ways[shortest] : 0;
						pushZ = shortest / 2 == 2 ? ways[shortest] : 0;
					}
				}
			}
			if (deepest == 0) {
				return x == eye.x && y == eye.y && z == eye.z ? eye : new Vec3(x, y, z);
			}
			x += pushX;
			y += pushY;
			z += pushZ;
			double dx = x - eye.x;
			double dy = y - eye.y;
			double dz = z - eye.z;
			if (dx * dx + dy * dy + dz * dz > MAX_PUSH * MAX_PUSH) {
				return eye; // wedged in somewhere: moving it that far would only look odd
			}
		}
		return new Vec3(x, y, z);
	}

	private void lookAt(Vec3 from, Vec3 to) {
		Vec3 d = to.subtract(from);
		double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
		yRot = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		xRot = (float) -Math.toDegrees(Math.atan2(d.y, Math.max(1e-6, horiz)));
	}

	/** Vertical FOV (degrees) for the FPV view, from the profile's horizontal FOV and the window aspect ratio. */
	public static float fpvVerticalFov() {
		return verticalFov(ProfileStore.active().fov);
	}

	/** Vertical FOV (degrees) for a horizontal FOV, at the window's aspect ratio. */
	public static float verticalFov(double horizontalFov) {
		Minecraft mc = Minecraft.getInstance();
		double aspect = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
		double h = Math.toRadians(Mth.clamp(horizontalFov, 60, 170));
		return (float) Math.toDegrees(2 * Math.atan(Math.tan(h / 2) / aspect));
	}
}
