package net.blockflight.physics;

import org.joml.Quaterniondc;
import org.joml.Vector3d;

/** What's in the picture of a drone's camera: where a point is in it. */
public final class CameraView {
	/** Goggles have a picture of 16 to 9. */
	public static final double ASPECT = 16 / 9.0;

	private final Quaterniondc rotation;
	private final double tanH;
	private final double tanV;

	/**
	 * @param rotation the camera's: it looks along -z, and +y is up in its picture
	 * @param horizontalFov degrees
	 */
	public CameraView(Quaterniondc rotation, double horizontalFov, double aspect) {
		this.rotation = rotation;
		tanH = Math.tan(Math.toRadians(Math.max(60, Math.min(170, horizontalFov))) / 2);
		tanV = tanH / aspect;
	}

	/** The camera under the drone: it always looks straight down, and the top of its picture is where the drone heads. */
	public static org.joml.Quaterniond down(Quaterniondc drone) {
		Vector3d f = drone.transform(new Vector3d(0, 0, -1));
		double yaw = f.x * f.x + f.z * f.z > 0.0025 ? Math.atan2(-f.x, -f.z) : 0;
		return new org.joml.Quaterniond().rotateY(yaw).rotateX(-Math.PI / 2);
	}

	/** Where a point, so far from the camera, is in the picture: x from -1 (left edge) to 1, y from -1 (bottom) to 1, and z how deep in it (blocks; 0 or less is behind the camera). */
	public Vector3d project(double dx, double dy, double dz, Vector3d to) {
		rotation.transformInverse(to.set(dx, dy, dz));
		double deep = -to.z;
		return deep <= 1e-3 ? to.set(0, 0, deep) : to.set(to.x / deep / tanH, to.y / deep / tanV, deep);
	}

	/** Whether that point is in the picture. */
	public boolean shows(double dx, double dy, double dz) {
		Vector3d p = project(dx, dy, dz, new Vector3d());
		return p.z > 1e-3 && Math.abs(p.x) <= 1 && Math.abs(p.y) <= 1;
	}
}
