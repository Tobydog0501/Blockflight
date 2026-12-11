package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.Blockflight;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.CreativeKamikazeDroneEntity;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.KamikazeDroneEntity;
import net.blockflight.physics.KamikazePayload;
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
		return entity instanceof CreativeKamikazeDroneEntity ? CREATIVE_TEXTURE : TEXTURE;
	}

	private void extractRenderState(T entity, DroneRenderState state, float partialTicks) {
	*///?}
		state.kamikaze = entity instanceof KamikazeDroneEntity;
		state.creative = entity instanceof CreativeKamikazeDroneEntity;
		// Volume follows weight, relative to the default (3 TNT) payload.
		state.payloadScale = state.kamikaze
			? (float) Math.cbrt(entity.payloadGrams() / KamikazePayload.grams(KamikazePayload.DEFAULT_POWER)) : 1;
		FpvSession session = FpvSession.get();
		if (session.active() && session.drone() == entity) {
			Quaterniond q = session.interpolatedRot(new Quaterniond());
			state.rotation.set((float) q.x, (float) q.y, (float) q.z, (float) q.w);
			// Spun per frame by the session: a freecam rig has no synced motor, and a paused replay doesn't tick.
			state.propAngle = session.propAngle();
		} else {
			entity.rotO.slerp(entity.rot, partialTicks, state.rotation);
			state.propAngle = Mth.lerp(partialTicks, entity.propAngleO, entity.propAngle);
		}
	}

	//? if >=26.1 {
	@Override
	public void submit(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, DroneEntity.CENTER_OFFSET, 0);
		poseStack.rotate(state.rotation);
		poseStack.scale(SCALE, SCALE, SCALE);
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
		poseStack.scale(SCALE, SCALE, SCALE);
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
		poseStack.scale(SCALE, SCALE, SCALE);
		model.setupAnim(state);
		model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(getTextureLocation(entity))), light, OverlayTexture.NO_OVERLAY, -1);
		poseStack.popPose();
		super.render(entity, yaw, partialTicks, poseStack, buffers, light);
	}
	*///?}
}
