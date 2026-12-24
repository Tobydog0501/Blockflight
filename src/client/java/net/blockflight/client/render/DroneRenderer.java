package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.DroneEntity;
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
//? if <1.21.11 {
/*import net.minecraft.resources.Identifier;
*///?}
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/** Draws drones in the world, see {@link DroneMesh}. */
//? if >=1.21.11 {
public class DroneRenderer<T extends DroneEntity> extends EntityRenderer<T, DroneRenderState> {
//?} else {
/*public class DroneRenderer<T extends DroneEntity> extends EntityRenderer<T> {
*///?}
	/** One unit of the models (a centimetre) in blocks. */
	private static final float UNIT = 0.01F;
	/** Drones further away than this (blocks) are drawn with the simple model. */
	private static final double FAR = 10;
	/** The shadow of a 5". */
	private static final float SHADOW = 0.15F;
	//? if >=1.21.11 {
	/**
	 * A parked 3" or 5" has its position a little below the ground, where Minecraft looks one block too low for something to cast its shadow on. So its
	 * picture is taken from this much higher.
	 */
	private static final float LIFT = 0.04F;
	//?}

	public DroneRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = SHADOW;
	}

	/** How the drone is turned in this frame: as our simulation has it if we fly it, else between the last two ticks. */
	static Quaternionf attitude(DroneEntity drone, float partialTicks, Quaternionf dest) {
		FpvSession session = FpvSession.get();
		if (session.active() && session.drone() == drone) {
			Quaterniond q = session.interpolatedRot(new Quaterniond());
			return dest.set((float) q.x, (float) q.y, (float) q.z, (float) q.w);
		}
		return drone.rotO.slerp(drone.rot, partialTicks, dest);
	}

	private static void toDrone(PoseStack pose, double lift, Quaternionf rotation) {
		pose.translate(0, DroneEntity.CENTER_OFFSET + lift, 0);
		//? if >=26.1 {
		pose.rotate(rotation);
		//?} else {
		/*pose.mulPose(rotation);
		*///?}
		pose.scale(UNIT, UNIT, UNIT);
	}

	//? if >=1.21.11 {
	@Override
	public DroneRenderState createRenderState() {
		return new DroneRenderState();
	}

	@Override
	public void extractRenderState(T entity, DroneRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.y += LIFT;
		state.look = DroneLook.of(entity, partialTicks);
		state.lift = entity.lift(partialTicks);
		attitude(entity, partialTicks, state.rotation);
	}

	@Override
	protected float getShadowRadius(DroneRenderState state) {
		return SHADOW * state.look.frame.modelScale;
	}

	@Override
	public void submit(DroneRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, -LIFT, 0);
		toDrone(pose, state.lift, state.rotation);
		DroneMesh mesh = DroneMesh.of(state.look.frame, state.distanceToCameraSq > FAR * FAR);
		Mesh.Sink sink = Mesh.sink(collector);
		mesh.draw(state.look, pose, sink, state.lightCoords, OverlayTexture.NO_OVERLAY);
		if (state.appearsGlowing()) {
			mesh.outline(state.look, pose, sink, state.outlineColor);
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
	//?} else {
	/*@Override
	public Identifier getTextureLocation(T entity) {
		return Mesh.texture("drone_" + entity.frame().id);
	}

	@Override
	public void render(T entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
		this.shadowRadius = SHADOW * entity.frame().modelScale;
		pose.pushPose();
		toDrone(pose, entity.lift(partialTicks), attitude(entity, partialTicks, new Quaternionf()));
		DroneMesh.of(entity.frame(), entityRenderDispatcher.distanceToSqr(entity) > FAR * FAR)
			.draw(DroneLook.of(entity, partialTicks), pose, Mesh.sink(buffers), light, OverlayTexture.NO_OVERLAY);
		pose.popPose();
		super.render(entity, yaw, partialTicks, pose, buffers, light);
	}
	*///?}
}
