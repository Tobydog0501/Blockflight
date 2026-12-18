package net.blockflight.client.session;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.DroneProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Computes where the camera goes for the three FPV camera views. */
public final class FpvCamera {
	/** Camera mount offset in the drone's body frame (slightly up and forward of center). */
	private static final Vector3d MOUNT = new Vector3d(0, 0.025, -0.07);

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
		rotation.set((float) cam.x, (float) cam.y, (float) cam.z, (float) cam.w);
		fullRotation = true;
		detached = false;
		chaseYaw = Float.NaN;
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
