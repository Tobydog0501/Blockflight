package net.blockflight.client.radar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.blockflight.Blockflight;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.radar.RadarTracks;
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
//? if >=1.21.11 {
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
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
	private static final Identifier TEXTURE = Blockflight.id("textures/entity/radar_dish.png");
	private static final float TEXTURE_SIZE = 32;

	/**
	 * The antenna's boxes, pointing north, in pixels from the middle of the block's floor: x0, y0, z0, x1, y1, z1, then
	 * the texture corner of the north face, of the south face and of the other four.
	 */
	private static final float[][] BOXES = {
		{-7, 9, -1, 7, 16, 1, 0, 0, 0, 8, 28, 0},      // the panel
		{-2, 9.5F, 1, 2, 14, 3, 0, 16, 0, 16, 0, 16},  // the drive behind it
		{-1, 11.5F, -4, 1, 13.5F, -1, 8, 16, 8, 16, 8, 16}, // the feed in front
	};

	public RadarRenderer(BlockEntityRendererProvider.Context context) {
	}

	private static float degrees(RadarBlockEntity radar, float partialTick) {
		return radar.getLevel() == null ? 0 : (float) RadarTracks.sweepDegrees(radar.getLevel().getGameTime() + (double) partialTick);
	}

	private static void toAntenna(PoseStack pose, float degrees) {
		pose.translate(0.5F, 0, 0.5F);
		//? if >=26.1 {
		pose.rotate(Axis.YP.rotationDegrees(-degrees));
		//?} else {
		/*pose.mulPose(Axis.YP.rotationDegrees(-degrees));
		*///?}
		pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		for (float[] b : BOXES) {
			float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
			float w = x1 - x0, h = y1 - y0;
			// Each face counterclockwise from outside, starting at its top left.
			face(pose, buffer, light, new float[] {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0}, 0, 0, -1, b[6], b[7], w, h);
			face(pose, buffer, light, new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, 0, 0, 1, b[8], b[9], w, h);
			float side = 2; // the plain patch the narrow faces share
			face(pose, buffer, light, new float[] {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1}, -1, 0, 0, b[10], b[11], side, side);
			face(pose, buffer, light, new float[] {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}, 1, 0, 0, b[10], b[11], side, side);
			face(pose, buffer, light, new float[] {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, 0, 1, 0, b[10], b[11], side, side);
			face(pose, buffer, light, new float[] {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1}, 0, -1, 0, b[10], b[11], side, side);
		}
	}

	private static void face(PoseStack.Pose pose, VertexConsumer buffer, int light, float[] c, float nx, float ny, float nz,
		float u, float v, float w, float h) {
		for (int i = 0; i < 4; i++) {
			float tu = (u + (i >= 2 ? w : 0)) / TEXTURE_SIZE;
			float tv = (v + (i == 1 || i == 2 ? h : 0)) / TEXTURE_SIZE;
			//? if >=1.21 {
			buffer.addVertex(pose, c[3 * i], c[3 * i + 1], c[3 * i + 2]).setColor(-1).setUv(tu, tv).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose, nx, ny, nz);
			//?} else {
			/*buffer.vertex(pose.pose(), c[3 * i], c[3 * i + 1], c[3 * i + 2]).color(255, 255, 255, 255).uv(tu, tv)
				.overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
			*///?}
		}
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
		int light = state.lightCoords;
		pose.pushPose();
		toAntenna(pose, state.degrees);
		collector.submitCustomGeometry(pose, RenderTypes.entitySolid(TEXTURE), (p, buffer) -> draw(p, buffer, light));
		pose.popPose();
	}
	//?} else {
	/*@Override
	public void render(RadarBlockEntity radar, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		pose.pushPose();
		toAntenna(pose, degrees(radar, partialTick));
		draw(pose.last(), buffers.getBuffer(RenderType.entitySolid(TEXTURE)), light);
		pose.popPose();
	}
	*///?}
}
