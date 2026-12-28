package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.FiberEntity;
import net.minecraft.client.Minecraft;
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
//? if >=1.21.11 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws a piece of the glass fiber behind a drone: a ribbon that always shows its flat side, about two pixels wide however far away it is, as one thinner than a pixel
 * would flicker. It's hardly there, but where the light comes back from it into the eye it glints, and that place moves along it as one walks.
 */
//? if >=1.21.11 {
public class FiberRenderer extends EntityRenderer<FiberEntity, FiberRenderer.State> {
//?} else {
/*public class FiberRenderer extends EntityRenderer<FiberEntity> {
*///?}
	private static final Identifier TEXTURE = Mesh.texture("fiber");
	/** How wide it is (blocks) right in front of the eye, with its soft edges, and in pixels further away. */
	private static final double WIDTH = 0.012;
	private static final double PIXELS = 3.2;
	/** It fades away between these distances (blocks). */
	private static final double NEAR = 36;
	private static final double FAR = 64;
	/** How long (blocks) the bits are that it's drawn in: the glint is worked out for the ends of each. */
	private static final double BIT = 0.5;
	/** How little and how much there is of it to see, and how narrow the glint is. */
	private static final double PALE = 0.34;
	private static final double SHARP = 28;
	/** Where the light comes from: high up, a little from one side. */
	private static final Vec3 LIGHT = new Vec3(0.42, 0.80, 0.43).normalize();

	public FiberRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	/** Its points, and the drone it goes on to. In the world. */
	private static double[] points(FiberEntity fiber, float partialTicks) {
		double[] at = fiber.points(partialTicks);
		DroneEntity drone = fiber.leadsTo();
		if (drone == null || at.length == 0) return at;
		double[] on = java.util.Arrays.copyOf(at, at.length + 3);
		Vec3 end = drone.getPosition(partialTicks);
		on[at.length] = end.x;
		on[at.length + 1] = end.y + DroneEntity.CENTER_OFFSET + drone.lift(partialTicks);
		on[at.length + 2] = end.z;
		return on;
	}

	private static void draw(double[] at, Vec3 origin, Vec3 eye, PoseStack pose, Mesh.Sink sink, int light) {
		if (at.length < 6) return;
		double pixel = 2 * Math.tan(Math.toRadians(35)) / Math.max(240, Minecraft.getInstance().getWindow().getHeight());
		sink.draw(pose, Mesh.seeThrough(TEXTURE), (p, out) -> {
			Matrix4f m = new Matrix4f(p.pose());
			for (int i = 0; i + 5 < at.length; i += 3) {
				Vec3 a = new Vec3(at[i], at[i + 1], at[i + 2]);
				Vec3 along = new Vec3(at[i + 3], at[i + 4], at[i + 5]).subtract(a);
				double length = along.length();
				if (length < 1e-4) continue;
				int bits = (int) Math.min(64, Math.ceil(length / BIT));
				End before = End.of(a, along.scale(1 / length), origin, eye, pixel);
				for (int k = 1; k <= bits; k++) {
					End next = End.of(a.add(along.scale((double) k / bits)), along.scale(1 / length), origin, eye, pixel);
					if (before.color >>> 24 != 0 || next.color >>> 24 != 0) ribbon(out, m, before, next, light);
					before = next;
				}
			}
		});
	}

	/** One end of a bit: its middle, half its width as a direction, both from the entity on, and its colour. */
	private record End(Vec3 at, Vec3 side, int color) {
		static End of(Vec3 at, Vec3 along, Vec3 origin, Vec3 eye, double pixel) {
			Vec3 look = eye.subtract(at);
			double d = look.length();
			Vec3 side = along.cross(look);
			side = side.lengthSqr() < 1e-12 ? new Vec3(0, 1, 0) : side.normalize();
			// Of a thin cylinder one sees the light where the middle between the eye and the light is at right angles to it.
			double h = d < 1e-6 ? 1 : look.scale(1 / d).add(LIGHT).normalize().dot(along);
			double glint = Math.pow(Math.max(0, 1 - h * h), SHARP);
			double fade = Math.max(0, Math.min(1, (FAR - d) / (FAR - NEAR)));
			int alpha = (int) Math.round(255 * fade * (PALE + (1 - PALE) * glint));
			int red = (int) Math.round(196 + 59 * glint);
			int green = (int) Math.round(216 + 39 * glint);
			int blue = (int) Math.round(226 + 29 * glint);
			return new End(at.subtract(origin), side.scale(Math.max(WIDTH, d * pixel * PIXELS) / 2), alpha << 24 | red << 16 | green << 8 | blue);
		}
	}

	/** Counterclockwise as the eye sees it: the back of a face is lit from the other side. */
	private static void ribbon(VertexConsumer out, Matrix4f m, End a, End b, int light) {
		corner(out, m, a.at.subtract(a.side), a.color, 0, 0, light);
		corner(out, m, a.at.add(a.side), a.color, 0, 1, light);
		corner(out, m, b.at.add(b.side), b.color, 1, 1, light);
		corner(out, m, b.at.subtract(b.side), b.color, 1, 0, light);
	}

	private static void corner(VertexConsumer out, Matrix4f m, Vec3 p, int color, float u, float v, int light) {
		float x = (float) p.x;
		float y = (float) p.y;
		float z = (float) p.z;
		Mesh.corner(out, m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
			m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), color, u, v, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
	}

	//? if >=1.21.11 {
	public static class State extends EntityRenderState {
		private double[] points = {};
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(FiberEntity fiber, State state, float partialTicks) {
		super.extractRenderState(fiber, state, partialTicks);
		state.points = points(fiber, partialTicks);
	}

	/** The last bit, to the drone, reaches out of its box. */
	@Override
	protected boolean affectedByCulling(FiberEntity fiber) {
		return fiber.leadsTo() == null;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		draw(state.points, new Vec3(state.x, state.y, state.z), camera.pos, pose, Mesh.sink(collector), state.lightCoords);
		super.submit(state, pose, collector, camera);
	}
	//?} else {
	/*@Override
	public Identifier getTextureLocation(FiberEntity fiber) {
		return TEXTURE;
	}

	@Override
	public void render(FiberEntity fiber, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
		Vec3 origin = new Vec3(net.minecraft.util.Mth.lerp(partialTicks, fiber.xOld, fiber.getX()), net.minecraft.util.Mth.lerp(partialTicks, fiber.yOld, fiber.getY()),
			net.minecraft.util.Mth.lerp(partialTicks, fiber.zOld, fiber.getZ()));
		draw(points(fiber, partialTicks), origin, entityRenderDispatcher.camera.getPosition(), pose, Mesh.sink(buffers), light);
		super.render(fiber, yaw, partialTicks, pose, buffers, light);
	}
	*///?}
}
