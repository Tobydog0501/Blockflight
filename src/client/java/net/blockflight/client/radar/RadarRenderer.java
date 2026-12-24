package net.blockflight.client.radar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.client.render.Mesh;
import net.blockflight.radar.RadarTracks;
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
//? if >=1.21.11 {
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
//? if >=1.21.11 {
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
//?}

/** Draws a Drone Radar's antenna, turning once a second in step with the sweep on its scopes. */
//? if >=1.21.11 {
public class RadarRenderer implements BlockEntityRenderer<RadarBlockEntity, RadarRenderer.State> {
//?} else {
/*public class RadarRenderer implements BlockEntityRenderer<RadarBlockEntity> {
*///?}
	public RadarRenderer(BlockEntityRendererProvider.Context context) {
	}

	private static float degrees(RadarBlockEntity radar, float partialTick) {
		return radar.getLevel() == null ? 0 : (float) RadarTracks.sweepDegrees(radar.getLevel().getGameTime() + (double) partialTick);
	}

	/** To the middle of the block's floor, where one unit is a pixel: the way the antenna's model is made, pointing north. */
	private static void toAntenna(PoseStack pose, float degrees) {
		pose.translate(0.5F, 0, 0.5F);
		//? if >=26.1 {
		pose.rotate(Axis.YP.rotationDegrees(-degrees));
		//?} else {
		/*pose.mulPose(Axis.YP.rotationDegrees(-degrees));
		*///?}
		pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
	}

	private static void draw(PoseStack pose, float degrees, Mesh.Sink sink, int light) {
		Mesh m = Mesh.get("radar_antenna");
		pose.pushPose();
		toAntenna(pose, degrees);
		sink.draw(pose, Mesh.solid(m.texture), (p, out) -> Mesh.draw(m.model.part("antenna"), Mesh.At.of(p), out, light, OverlayTexture.NO_OVERLAY, 0));
		pose.popPose();
	}

	//? if >=1.21.11 {
	public static class State extends BlockEntityRenderState {
		private float degrees;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(RadarBlockEntity radar, State state, float partialTick, Vec3 camera,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(radar, state, partialTick, camera, breaking);
		state.degrees = degrees(radar, partialTick);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		draw(pose, state.degrees, Mesh.sink(collector), state.lightCoords);
	}
	//?} else {
	/*@Override
	public void render(RadarBlockEntity radar, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		draw(pose, degrees(radar, partialTick), Mesh.sink(buffers), light);
	}
	*///?}
}
