package net.blockflight.client.radar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.blockflight.block.AlarmBlock;
import net.blockflight.block.entity.AlarmBlockEntity;
import net.blockflight.client.render.Mesh;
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

/** The light of a Drone Alarm that's on: a beam that goes round inside the dome, so that its sides light up one after the other. */
//? if >=1.21.11 {
public class AlarmRenderer implements BlockEntityRenderer<AlarmBlockEntity, AlarmRenderer.State> {
//?} else {
/*public class AlarmRenderer implements BlockEntityRenderer<AlarmBlockEntity> {
*///?}
	/** Ticks for once around. */
	private static final double TURN = 14;
	/** The dome's eight sides, each a part of the model, from north to the east. */
	private static final int SIDES = 8;
	/** Colours of the glass, away from the beam and in it. */
	private static final int[] DARK = {150, 24, 16};
	private static final int[] BRIGHT = {255, 214, 188};

	public AlarmRenderer(BlockEntityRendererProvider.Context context) {
	}

	/** Which way the beam points (0..1, a full turn), or -1 for an alarm that's off. */
	private static float beam(AlarmBlockEntity alarm, float partialTick) {
		if (alarm.getLevel() == null || !alarm.getBlockState().getValue(AlarmBlock.POWERED)) return -1;
		return (float) ((alarm.getLevel().getGameTime() % (long) TURN + (double) partialTick) / TURN);
	}

	private static void draw(PoseStack pose, float beam, Mesh.Sink sink) {
		if (beam < 0) return;
		Mesh m = Mesh.get("alarm_light");
		pose.pushPose();
		pose.translate(0.5F, 0, 0.5F);
		pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
		sink.draw(pose, Mesh.solid(m.texture), (p, out) -> {
			for (int i = 0; i < SIDES; i++) {
				double cos = Math.max(0, Math.cos(2 * Math.PI * ((double) i / SIDES - beam)));
				double k = cos * cos * cos;
				int color = 0xFF;
				for (int c = 0; c < 3; c++) color = color << 8 | (int) (DARK[c] + (BRIGHT[c] - DARK[c]) * k);
				Mesh.draw(m.model.part("side_" + i), Mesh.At.of(p), out, Mesh.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
			}
		});
		pose.popPose();
	}

	//? if >=1.21.11 {
	public static class State extends BlockEntityRenderState {
		private float beam;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AlarmBlockEntity alarm, State state, float partialTick, Vec3 camera,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(alarm, state, partialTick, camera, breaking);
		state.beam = beam(alarm, partialTick);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		draw(pose, state.beam, Mesh.sink(collector));
	}
	//?} else {
	/*@Override
	public void render(AlarmBlockEntity alarm, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		draw(pose, beam(alarm, partialTick), Mesh.sink(buffers));
	}
	*///?}
}
