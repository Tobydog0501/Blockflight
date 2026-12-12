package net.blockflight.client.render;

//? if <1.21.11 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.blockflight.entity.DroneEntity;
*///?}
import net.blockflight.Blockflight;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * A 5" freestyle quad built from boxes. Units are centimeters, Y up, forward = -Z
 * (the renderer scales by 0.16 so 1 unit = 1 cm).
 */
//? if >=1.21.11 {
public class DroneModel extends EntityModel<DroneRenderState> {
//?} else {
/*public class DroneModel extends EntityModel<DroneEntity> {
*///?}
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Blockflight.id("drone"), "main");
	private static final String[] MOTORS = {"motor_fl", "motor_fr", "motor_rl", "motor_rr"};
	private static final float ARM = 8.5F;

	private final ModelPart[] props = new ModelPart[4];
	private final ModelPart payload;
	//? if <1.21.11 {
	/*private final ModelPart root;
	*///?}

	public DroneModel(ModelPart root) {
		//? if >=1.21.11 {
		super(root);
		//?} else {
		/*this.root = root;
		*///?}
		payload = root.getChild("payload");
		for (int i = 0; i < 4; i++) {
			props[i] = root.getChild(MOTORS[i]).getChild("prop");
		}
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2F, -1.5F, -6F, 4F, 3F, 12F), PartPose.ZERO);
		root.addOrReplaceChild("battery", CubeListBuilder.create().texOffs(0, 16).addBox(-2F, 1.5F, -3.5F, 4F, 2.5F, 7F), PartPose.ZERO);
		root.addOrReplaceChild("camera", CubeListBuilder.create().texOffs(24, 16).addBox(-1.5F, -1F, -8.5F, 3F, 2.5F, 2.5F), PartPose.ZERO);
		// Kamikaze warhead slung under the frame, fuse at the nose. Only shown on kamikaze drones. The pivot is on its top
		// face, so it grows downwards and forwards with the payload size.
		root.addOrReplaceChild("payload", CubeListBuilder.create()
				.texOffs(32, 28).addBox(-1.5F, -3F, -9F, 3F, 3F, 11F)
				.texOffs(32, 44).addBox(-1F, -2.5F, -10F, 2F, 2F, 1F),
			PartPose.offset(0, -1.5F, 0));
		root.addOrReplaceChild("antenna", CubeListBuilder.create().texOffs(40, 16).addBox(-0.3F, 0F, 5.5F, 0.6F, 4F, 0.6F),
			PartPose.offsetAndRotation(0, 0, 0, 0.5F, 0, 0));

		float d = (float) Math.toRadians(45);
		float[][] arms = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
		for (int i = 0; i < 4; i++) {
			float sx = arms[i][0];
			float sz = arms[i][1];
			float yaw = (float) Math.atan2(sx, sz);
			root.addOrReplaceChild("arm" + i, CubeListBuilder.create().texOffs(0, 28).addBox(-0.75F, -0.4F, 0F, 1.5F, 0.8F, 12F),
				PartPose.offsetAndRotation(0, 0, 0, 0, yaw, 0));
			PartDefinition motor = root.addOrReplaceChild(MOTORS[i],
				CubeListBuilder.create().texOffs(32, 0).addBox(-1.4F, 0F, -1.4F, 2.8F, 2F, 2.8F),
				PartPose.offset(sx * ARM, 0.4F, sz * ARM));
			motor.addOrReplaceChild("prop",
				CubeListBuilder.create().texOffs(0, 44).addBox(-6.3F, 0F, -0.8F, 12.6F, 0.2F, 1.6F)
					.texOffs(0, 48).addBox(-0.8F, 0.01F, -6.3F, 1.6F, 0.2F, 12.6F),
				PartPose.offset(0, 2.1F, 0));
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	//? if >=1.21.11 {
	@Override
	public void setupAnim(DroneRenderState state) {
		super.setupAnim(state);
	//?} elif >=1.21 {
	/*// Posed from DroneRenderer's own render state instead.
	@Override
	public void setupAnim(DroneEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, int color) {
		root.render(poseStack, buffer, light, overlay, color);
	}

	public void setupAnim(DroneRenderState state) {
	*///?} else {
	/*// Posed from DroneRenderer's own render state instead.
	@Override
	public void setupAnim(DroneEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
		root.render(poseStack, buffer, light, overlay, r, g, b, a);
	}

	public void setupAnim(DroneRenderState state) {
	*///?}
		payload.visible = state.kamikaze;
		payload.xScale = state.payloadScale;
		payload.yScale = state.payloadScale;
		payload.zScale = state.payloadScale;
		for (int i = 0; i < 4; i++) {
			// Diagonal motors spin the same way (props-in / props-out layout).
			float dir = (i == 0 || i == 3) ? 1 : -1;
			props[i].yRot = dir * state.propAngle + i;
		}
	}
}
