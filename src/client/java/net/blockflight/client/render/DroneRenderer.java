package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.Blockflight;
import net.blockflight.client.session.FpvSession;
import net.blockflight.entity.CreativeKamikazeDroneEntity;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.KamikazeDroneEntity;
import net.blockflight.physics.KamikazePayload;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaterniond;

public class DroneRenderer<T extends DroneEntity> extends EntityRenderer<T, DroneRenderState> {
	private static final Identifier TEXTURE = Blockflight.id("textures/entity/drone.png");
	private static final Identifier CREATIVE_TEXTURE = Blockflight.id("textures/entity/creative_drone.png");
	private static final float SCALE = 0.16F;
	private final DroneModel model;

	public DroneRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new DroneModel(context.bakeLayer(DroneModel.LAYER));
		this.shadowRadius = 0.15F;
	}

	@Override
	public DroneRenderState createRenderState() {
		return new DroneRenderState();
	}

	@Override
	public void extractRenderState(T entity, DroneRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.kamikaze = entity instanceof KamikazeDroneEntity;
		state.creative = entity instanceof CreativeKamikazeDroneEntity;
		// Volume follows weight, relative to the default (3 TNT) payload.
		state.payloadScale = state.kamikaze
			? (float) Math.cbrt(entity.payloadGrams() / KamikazePayload.grams(KamikazePayload.DEFAULT_POWER)) : 1;
		FpvSession session = FpvSession.get();
		if (session.active() && session.drone() == entity) {
			Quaterniond q = session.interpolatedRot(new Quaterniond());
			state.rotation.set((float) q.x, (float) q.y, (float) q.z, (float) q.w);
			state.motor = (float) session.state().motor;
			state.armed = session.state().armed;
		} else {
			entity.rotO.slerp(entity.rot, partialTicks, state.rotation);
			state.motor = entity.getMotor();
			state.armed = entity.isArmed();
		}
		state.propAngle = Mth.lerp(partialTicks, entity.propAngleO, entity.propAngle);
	}

	@Override
	public void submit(DroneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, DroneEntity.CENTER_OFFSET, 0);
		//? if >=26.1 {
		poseStack.rotate(state.rotation);
		//?} else {
		/*poseStack.mulPose(state.rotation);
		*///?}
		poseStack.scale(SCALE, SCALE, SCALE);
		//? if >=26.1 {
		collector.submitModel(model, state, poseStack, state.creative ? CREATIVE_TEXTURE : TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		//?} else {
		/*collector.submitModel(model, state, poseStack, model.renderType(state.creative ? CREATIVE_TEXTURE : TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
		*///?}
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}
}
