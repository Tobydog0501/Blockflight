package net.blockflight.client.render;

import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroneHitboxes;
//? if >=1.21.11 {
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
//?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
*///?}
import org.joml.Quaternionf;

/**
 * The outlines of a drone's hitboxes ({@link DroneHitboxes}) with F3+B on: the frame red (hit there, it's gone), the props yellow.
 * They're drawn with the model, so they turn as smoothly.
 */
public final class DroneHitboxLines {
	/** Drawn this much (blocks) bigger, so that the model's surfaces don't hide the lines. */
	private static final double OUTSIDE = 0.002;

	private DroneHitboxLines() {
	}

	//? if >=1.21.11 {
	private static final int FRAME_COLOR = 0xFFFF4040;
	private static final int PROP_COLOR = 0xFFFFE040;

	/** Only while Minecraft collects its debug shapes. */
	public static void draw(DroneEntity drone, float partialTicks) {
		Vec3 center = drone.getPosition(partialTicks).add(0, DroneEntity.CENTER_OFFSET + drone.lift(partialTicks), 0);
		Quaternionf rot = DroneRenderer.attitude(drone, partialTicks, new Quaternionf());
		for (DroneHitboxes.Box b : drone.hitboxes().boxes()) {
			// The corners: bit 0 = the far x, bit 1 = the far y, bit 2 = the far z.
			Vec3[] corner = new Vec3[8];
			for (int i = 0; i < 8; i++) {
				Vector3f v = rot.transform(new Vector3f(
					(float) ((i & 1) == 0 ? b.x0() - OUTSIDE : b.x1() + OUTSIDE),
					(float) ((i & 2) == 0 ? b.y0() - OUTSIDE : b.y1() + OUTSIDE),
					(float) ((i & 4) == 0 ? b.z0() - OUTSIDE : b.z1() + OUTSIDE)));
				corner[i] = center.add(v.x, v.y, v.z);
			}
			int color = b.part() == DroneHitboxes.FRAME ? FRAME_COLOR : PROP_COLOR;
			for (int i = 0; i < 8; i++) {
				for (int side = 1; side <= 4; side *= 2) {
					if ((i & side) == 0) Gizmos.line(corner[i], corner[i | side], color, 2F);
				}
			}
		}
	}
	//?} else {
	/*// pose: at the drone's position, as Minecraft draws its own hitbox.
	public static void draw(PoseStack pose, VertexConsumer lines, DroneEntity drone, float partialTicks) {
		pose.pushPose();
		pose.translate(0, DroneEntity.CENTER_OFFSET + drone.lift(partialTicks), 0);
		pose.mulPose(DroneRenderer.attitude(drone, partialTicks, new Quaternionf()));
		for (DroneHitboxes.Box b : drone.hitboxes().boxes()) {
			boolean frame = b.part() == DroneHitboxes.FRAME;
			LevelRenderer.renderLineBox(pose, lines, b.x0() - OUTSIDE, b.y0() - OUTSIDE, b.z0() - OUTSIDE, b.x1() + OUTSIDE, b.y1() + OUTSIDE,
				b.z1() + OUTSIDE, 1F, frame ? 0.25F : 0.88F, 0.25F, 1F);
		}
		pose.popPose();
	}
	*///?}
}
