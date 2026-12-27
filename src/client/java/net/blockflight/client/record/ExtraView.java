package net.blockflight.client.record;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneHitboxes;
import net.blockflight.video.FilmZoom;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * The camera that films one view for a recording while the screen shows another one. It's the same camera as on the screen, except that it zooms
 * in line of sight, and that it stays where it is for a moment when the drone is lost.
 */
final class ExtraView {
	final ClientConfig.CameraView view;
	private final FpvCamera camera = new FpvCamera();
	private boolean placed;
	/** Only in line of sight, if that's switched on. */
	private final @Nullable FilmZoom zoom;
	private long zoomedNanos;

	ExtraView(ClientConfig.CameraView view) {
		this.view = view;
		zoom = view == ClientConfig.CameraView.LINE_OF_SIGHT && ClientConfig.get().recording.zoomLineOfSight ? new FilmZoom() : null;
	}

	/** Its picture isn't the one that the same view has on the screen. */
	boolean zooms() {
		return zoom != null;
	}

	/** An outside camera that has filmed the drone can go on filming the place where it was lost. (The FPV camera is lost with it.) */
	boolean canStay() {
		return placed && view != ClientConfig.CameraView.FPV;
	}

	/** Where the last picture was taken from. */
	FpvCamera camera() {
		return camera;
	}

	/** Goes where the screen's camera is: that one has filmed this view until now. */
	void takeOver(FpvCamera screen) {
		camera.copy(screen);
		placed = true;
	}

	/** Puts the camera where the next picture is taken from. Null: there's nothing for it to film. */
	@Nullable FpvCamera place(FpvSession session, float partialTicks) {
		if (!session.active()) {
			return canStay() ? camera : null;
		}
		if (!camera.compute(session, view, partialTicks)) {
			return null;
		}
		placed = true;
		return camera;
	}

	/** The vertical field of view (degrees) of the next picture, where the game would take {@code usual}. (Older versions ask for it before they place the camera.) */
	float fov(float usual) {
		if (view == ClientConfig.CameraView.FPV) return FpvCamera.fpvVerticalFov();
		if (zoom == null) return usual;
		FpvSession session = FpvSession.get();
		Minecraft mc = Minecraft.getInstance();
		if (!session.active() || mc.level == null || mc.player == null) return (float) zoom.fov(usual);
		Vector3d p = session.interpolatedPos(new Vector3d());
		Vec3 drone = new Vec3(p.x, p.y, p.z);
		Vec3 eye = session.pilotEye(1F);
		boolean hidden = mc.level.clip(new ClipContext(eye, drone, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS;
		long now = System.nanoTime();
		double dt = Math.min(0.5, (now - zoomedNanos) / 1e9);
		zoomedNanos = now;
		double aspect = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
		return (float) zoom.next(usual, aspect, eye.distanceTo(drone), DroneHitboxes.width(session.drone().frame()), hidden, dt);
	}
}
