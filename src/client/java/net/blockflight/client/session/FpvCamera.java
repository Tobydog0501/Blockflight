package net.blockflight.client.session;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.LevelCollider;
import net.blockflight.physics.DroneProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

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

	/** The camera that last took the screen's picture (not one of the extra pictures of a recording). */
	public static @Nullable FpvCamera screen;

	private float chaseYaw = Float.NaN;
	/** When the chase camera was last moved (System.nanoTime). */
	private long chaseNanos;
	/** The down camera's heading (radians about Y), kept while the nose points straight up or down. */
	private double downYaw;
	private final java.util.Random shake = new java.util.Random();

	/** Where the FPV camera was last put and how it was turned (for the OSD's drop marker). */
	public static Vec3 lastPosition = Vec3.ZERO;
	public static final Quaterniond lastRotation = new Quaterniond();

	//? if <1.20.5 {
	/*// Before 1.20.5 Minecraft doesn't turn its view by the camera's whole rotation, but by its yaw and pitch and a roll (degrees) that it gets from
	// Forge's ViewportEvent.ComputeCameraAngles (BlockflightForgeClient).
	public static float viewRoll;

	// The roll in a camera rotation that has this yaw and pitch (degrees).
	public static float rollOf(Quaternionf rotation, float yRot, float xRot) {
		Quaternionf level = new Quaternionf().rotationYXZ((float) (Math.PI - Math.toRadians(yRot)), (float) -Math.toRadians(xRot), 0);
		Quaternionf roll = level.conjugate().mul(rotation);
		return (float) -Math.toDegrees(2 * Math.atan2(roll.z, roll.w));
	}

	*///?}
	/** Puts the camera where {@code view} is seen from now. False if there's no flight. */
	public boolean compute(FpvSession session, ClientConfig.CameraView view, float partialTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (!session.active() || mc.player == null || mc.level == null) {
			return false;
		}
		DroneProfile profile = ProfileStore.active();
		Vector3d dronePos = session.interpolatedPos(new Vector3d());
		Quaterniond droneRot = session.interpolatedRot(new Quaterniond());

		switch (view) {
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
				ClientConfig.ChaseCamera chase = ClientConfig.get().chase;
				Vector3d f = droneRot.transform(new Vector3d(0, 0, -1));
				float targetYaw = (Math.abs(f.y) < 0.95) ? (float) Math.toDegrees(Math.atan2(-f.x, f.z)) : (Float.isNaN(chaseYaw) ? 0 : chaseYaw);
				long now = System.nanoTime();
				if (Float.isNaN(chaseYaw)) chaseYaw = targetYaw;
				// The same speed whatever the frame rate.
				chaseYaw += Mth.wrapDegrees(targetYaw - chaseYaw) * (float) (1 - Math.exp(-(now - chaseNanos) / 1e9 / Math.max(1e-3, chase.turnSeconds)));
				chaseNanos = now;
				double yawRad = Math.toRadians(chaseYaw);
				Vec3 back = new Vec3(Math.sin(yawRad), 0, -Math.cos(yawRad)); // opposite of forward
				Vec3 target = new Vec3(dronePos.x, dronePos.y, dronePos.z);
				Vec3 wanted = target.add(back.scale(chase.distance)).add(0, chase.height, 0);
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

	/** Goes where another camera is. */
	public void copy(FpvCamera other) {
		position = other.position;
		rotation.set(other.rotation);
		fullRotation = other.fullRotation;
		detached = other.detached;
		yRot = other.yRot;
		xRot = other.xRot;
		chaseYaw = other.chaseYaw;
		chaseNanos = other.chaseNanos;
		downYaw = other.downYaw;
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
		AABB box = new AABB(eye.x + lo[0], eye.y + lo[1], eye.z + lo[2], eye.x + hi[0], eye.y + hi[1], eye.z + hi[2]).inflate(NEAR_MARGIN);
		Vec3 way = LevelCollider.wayOut(level, box, MAX_PUSH, false);
		return way != null ? eye.add(way) : eye; // wedged in somewhere: moving it that far would only look odd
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
