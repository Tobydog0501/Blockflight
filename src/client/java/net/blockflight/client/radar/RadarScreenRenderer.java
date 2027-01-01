package net.blockflight.client.radar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.blockflight.block.RadarScreenBlock;
import net.blockflight.block.entity.RadarScreenBlockEntity;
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
//? if >=1.21.11 {
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
//?}

/** Draws the scope ({@link RadarScope}) on the glass of a Radar Screen, lit by itself, the way Minecraft draws maps. */
//? if >=1.21.11 {
public class RadarScreenRenderer implements BlockEntityRenderer<RadarScreenBlockEntity, RadarScreenRenderer.State> {
//?} else {
/*public class RadarScreenRenderer implements BlockEntityRenderer<RadarScreenBlockEntity> {
*///?}
	private static final int FULL_BRIGHT = 0xF000F0;
	/** The glass is 14 pixels of the block's 16. */
	private static final float SCALE = 14F / 16F / RadarScope.SIZE;
	/** How far (blocks) the glass lies behind the front of the block (tools/models/blocks.py). */
	private static final float DEPTH = 0.8F / 16F;
	/** Each piece lies this far (blocks) in front of the one before it, the first this far off the glass. */
	private static final float LAYER = 0.001F;

	/** A piece of the scope: its corners (top left, bottom left, bottom right, top right) as x, y pairs, and its texture. */
	private record Quad(float[] corners, float u0, float v0, float u1, float v1) {
	}

	public RadarScreenRenderer(BlockEntityRendererProvider.Context context) {
	}

	private static List<Quad> scope(RadarScreenBlockEntity screen, float partialTick) {
		List<Quad> quads = new ArrayList<>();
		double time = screen.getLevel() != null ? screen.getLevel().getGameTime() + (double) partialTick : 0;
		RadarScope.draw((x, y, degrees, ox, oy, w, h, u, v) -> {
			double sin = Math.sin(Math.toRadians(degrees));
			double cos = Math.cos(Math.toRadians(degrees));
			float[] corners = new float[8];
			for (int i = 0; i < 4; i++) {
				double px = ox + (i >= 2 ? w : 0);
				double py = oy + (i == 1 || i == 2 ? h : 0);
				corners[2 * i] = (float) (x + px * cos - py * sin);
				corners[2 * i + 1] = (float) (y + px * sin + py * cos);
			}
			float t = RadarScope.TEXTURE_SIZE;
			quads.add(new Quad(corners, u / t, v / t, (u + w) / t, (v + h) / t));
		}, RadarPictures.screen(screen.getBlockPos()), RadarPictures.spots(screen.getBlockPos()), time, null);
		return quads;
	}

	/** Moves to the glass: x to the right and y down on the glass, in scope pixels, z into the block. */
	private static void toGlass(PoseStack pose, float facingYaw) {
		pose.translate(0.5F, 0.5F, 0.5F);
		//? if >=26.1 {
		pose.rotate(Axis.YP.rotationDegrees(180 - facingYaw));
		pose.rotate(Axis.ZP.rotationDegrees(180));
		//?} else {
		/*pose.mulPose(Axis.YP.rotationDegrees(180 - facingYaw));
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		*///?}
		pose.translate(0, 0, DEPTH - 0.5F);
		pose.scale(SCALE, SCALE, 1);
		pose.translate(-RadarScope.SIZE / 2F, -RadarScope.SIZE / 2F, 0);
	}

	private static void draw(List<Quad> quads, PoseStack.Pose pose, VertexConsumer buffer) {
		float z = 0;
		for (Quad q : quads) {
			z -= LAYER;
			// Counterclockwise as seen from the front.
			vertex(buffer, pose, q.corners[2], q.corners[3], z, q.u0, q.v1);
			vertex(buffer, pose, q.corners[4], q.corners[5], z, q.u1, q.v1);
			vertex(buffer, pose, q.corners[6], q.corners[7], z, q.u1, q.v0);
			vertex(buffer, pose, q.corners[0], q.corners[1], z, q.u0, q.v0);
		}
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
		//? if >=1.21 {
		buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setLight(FULL_BRIGHT);
		//?} else {
		/*buffer.vertex(pose.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).uv2(FULL_BRIGHT).endVertex();
		*///?}
	}

	//? if >=1.21.11 {
	public static class State extends BlockEntityRenderState {
		private float facingYaw;
		private List<Quad> quads = List.of();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(RadarScreenBlockEntity screen, State state, float partialTick, Vec3 camera,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(screen, state, partialTick, camera, breaking);
		state.facingYaw = screen.getBlockState().getValue(RadarScreenBlock.FACING).toYRot();
		state.quads = scope(screen, partialTick);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		List<Quad> quads = state.quads;
		pose.pushPose();
		toGlass(pose, state.facingYaw);
		collector.submitCustomGeometry(pose, RenderTypes.text(RadarScope.TEXTURE), (p, buffer) -> draw(quads, p, buffer));
		pose.popPose();
	}
	//?} else {
	/*@Override
	public void render(RadarScreenBlockEntity screen, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		pose.pushPose();
		toGlass(pose, screen.getBlockState().getValue(RadarScreenBlock.FACING).toYRot());
		draw(scope(screen, partialTick), pose.last(), buffers.getBuffer(RenderType.text(RadarScope.TEXTURE)));
		pose.popPose();
	}
	*///?}
}
