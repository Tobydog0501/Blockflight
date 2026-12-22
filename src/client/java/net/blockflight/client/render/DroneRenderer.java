package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.Blockflight;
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
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

//? if >=1.21.11 {
public class DroneRenderer<T extends DroneEntity> extends EntityRenderer<T, DroneRenderState> {
//?} else {
/*public class DroneRenderer<T extends DroneEntity> extends EntityRenderer<T> {
*///?}
	private static final Identifier TEXTURE = Blockflight.id("textures/entity/drone.png");
	private static final Identifier CREATIVE_TEXTURE = Blockflight.id("textures/entity/creative_drone.png");
	private static final float SCALE = 0.16F;
	private final DroneModel model;

	public DroneRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new DroneModel(context.bakeLayer(DroneModel.LAYER));
		this.shadowRadius = 0.15F;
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

	//? if >=1.21.11 {
	@Override
	public DroneRenderState createRenderState() {
		return new DroneRenderState();
	}

	@Override
	public void extractRenderState(T entity, DroneRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
	//?} else {
	/*private final DroneRenderState state = new DroneRenderState();

	@Override
	public Identifier getTextureLocation(T entity) {
		return entity.isKamikaze() && entity.creativeWarhead() ? CREATIVE_TEXTURE : TEXTURE;
	}

	private void extractRenderState(T entity, DroneRenderState state, float partialTicks) {
	*///?}
		state.frameScale = entity.frame().modelScale;
		boolean kamikaze = entity.isKamikaze();
		state.warhead = kamikaze ? entity.warheadType().ordinal() : -1;
		state.creative = kamikaze && entity.creativeWarhead();
		// Volume follows weight, relative to a 3 TNT warhead.
		state.payloadScale = kamikaze ? (float) Math.cbrt(entity.payloadGrams() / 900.0) : 1;
		state.dropper = entity.hasDropper();
		int n = state.dropper ? entity.bombCount() : 0;
		if (state.bombs.length != n) {
			state.bombs = new int[n];
		}
		for (int i = 0; i < n; i++) {
			state.bombs[i] = entity.bombType(i).ordinal();
		}
		attitude(entity, partialTicks, state.rotation);
		FpvSession session = FpvSession.get();
		if (session.active() && session.drone() == entity) {
			// Spun per frame by the session: a freecam rig has no synced motor, and a paused replay doesn't tick.
			state.propAngle = session.propAngle();
			// The props as the pilot flies them, not as last told to the server.
			for (int i = 0; i < 4; i++) {
				state.propHealth[i] = (float) session.state().propHealth[i];
			}
		} else {
			state.propAngle = Mth.lerp(partialTicks, entity.propAngleO, entity.propAngle);
			for (int i = 0; i < 4; i++) {
				state.propHealth[i] = entity.syncedPropHealth(i);
			}
		}
	}

	//? if >=26.1 {
	@Override
	public void submit(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, DroneEntity.CENTER_OFFSET, 0);
		poseStack.rotate(state.rotation);
		poseStack.scale(SCALE * state.frameScale, SCALE * state.frameScale, SCALE * state.frameScale);
		collector.submitModel(model, state, poseStack, state.creative ? CREATIVE_TEXTURE : TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
	//?} elif >=1.21.11 {
	/*@Override
	public void submit(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, DroneEntity.CENTER_OFFSET, 0);
		poseStack.mulPose(state.rotation);
		poseStack.scale(SCALE * state.frameScale, SCALE * state.frameScale, SCALE * state.frameScale);
		collector.submitModel(model, state, poseStack, model.renderType(state.creative ? CREATIVE_TEXTURE : TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
	*///?} else {
	/*@Override
	public void render(T entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light) {
		extractRenderState(entity, state, partialTicks);
		poseStack.pushPose();
		poseStack.translate(0, DroneEntity.CENTER_OFFSET, 0);
		poseStack.mulPose(state.rotation);
		poseStack.scale(SCALE * state.frameScale, SCALE * state.frameScale, SCALE * state.frameScale);
		model.setupAnim(state);
		model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(getTextureLocation(entity))), light, OverlayTexture.NO_OVERLAY, -1);
		poseStack.popPose();
		super.render(entity, yaw, partialTicks, poseStack, buffers, light);
	}
	*///?}
}
