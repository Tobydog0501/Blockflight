package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.entity.DroppedWarheadEntity;
import net.blockflight.item.WarheadItem;
import net.blockflight.model.ObjModel;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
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
//? if <1.21.11 {
/*import net.minecraft.resources.Identifier;
*///?}
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Draws a warhead that a drone dropped: the small finned bomb from its dropper, falling nose first. */
//? if >=1.21.11 {
public class WarheadRenderer extends EntityRenderer<DroppedWarheadEntity, WarheadRenderer.State> {
//?} else {
/*public class WarheadRenderer extends EntityRenderer<DroppedWarheadEntity> {
*///?}
	/** How long a bomb with one TNT (300 g) is, in blocks. It grows with its weight. */
	private static final float LENGTH = 0.12F;
	private static final double GRAMS = 300;

	public WarheadRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.05F;
	}

	private static String part(DroppedWarheadEntity bomb) {
		Warhead w = WarheadItem.of(bomb.getItem());
		return "bomb_" + (w != null ? DroneLook.part(w.type(), w.isCreative()) : DroneLook.part(WarheadType.HE, false));
	}

	private static float scale(DroppedWarheadEntity bomb) {
		Warhead w = WarheadItem.of(bomb.getItem());
		return w != null ? (float) Math.cbrt(w.grams() / GRAMS) : 1;
	}

	/** Turns the bomb, which hangs nose down in the model, to where it's flying. */
	private static Quaternionf attitude(DroppedWarheadEntity bomb, Quaternionf dest) {
		Vec3 v = bomb.getDeltaMovement();
		return v.lengthSqr() < 1e-6 ? dest.identity() : dest.rotationTo(0, -1, 0, (float) v.x, (float) v.y, (float) v.z);
	}

	private static void draw(String part, float scale, float halfHeight, Quaternionf rotation, PoseStack pose, Mesh.Sink sink, int light) {
		Mesh m = Mesh.get("payloads");
		ObjModel.Part shape = m.model.part(part);
		float[] b = shape.bounds();
		float k = scale * LENGTH / (b[4] - b[1]);
		pose.pushPose();
		pose.translate(0, halfHeight, 0);
		//? if >=26.1 {
		pose.rotate(rotation);
		//?} else {
		/*pose.mulPose(rotation);
		*///?}
		pose.scale(k, k, k);
		pose.translate(0, -shape.middle(1), 0);
		sink.draw(pose, Mesh.solid(m.texture), (p, out) -> Mesh.draw(shape, Mesh.At.of(p), out, light, OverlayTexture.NO_OVERLAY, 0));
		pose.popPose();
	}

	//? if >=1.21.11 {
	public static class State extends EntityRenderState {
		private final Quaternionf rotation = new Quaternionf();
		private String part = "";
		private float scale;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DroppedWarheadEntity bomb, State state, float partialTicks) {
		super.extractRenderState(bomb, state, partialTicks);
		state.part = part(bomb);
		state.scale = scale(bomb);
		attitude(bomb, state.rotation);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		draw(state.part, state.scale, state.boundingBoxHeight / 2, state.rotation, pose, Mesh.sink(collector), state.lightCoords);
		super.submit(state, pose, collector, camera);
	}
	//?} else {
	/*@Override
	public Identifier getTextureLocation(DroppedWarheadEntity bomb) {
		return Mesh.texture("payloads");
	}

	@Override
	public void render(DroppedWarheadEntity bomb, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
		draw(part(bomb), scale(bomb), bomb.getBbHeight() / 2, attitude(bomb, new Quaternionf()), pose, Mesh.sink(buffers), light);
		super.render(bomb, yaw, partialTicks, pose, buffers, light);
	}
	*///?}
}
