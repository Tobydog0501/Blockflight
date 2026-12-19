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
 * (the renderer scales by 0.16, and by the frame size, so 1 unit = 1 cm on a 5").
 * Under the frame it can carry one of three warheads (HE tube, thermobaric canister, AP shaped charge) or a payload
 * dropper rail with up to five small bombs.
 */
//? if >=1.21.11 {
public class DroneModel extends EntityModel<DroneRenderState> {
//?} else {
/*public class DroneModel extends EntityModel<DroneEntity> {
*///?}
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Blockflight.id("drone"), "main");
	private static final String[] MOTORS = {"motor_fl", "motor_fr", "motor_rl", "motor_rr"};
	private static final float ARM = 8.5F;

	public static final int BOMB_SLOTS = 5;
	private static final String[] TYPES = {"he", "thermal", "ap"};

	private final ModelPart[] props = new ModelPart[4];
	/** [prop][blade]: each prop's four blades, drawn shorter as they break. */
	private final ModelPart[][] blades = new ModelPart[4][4];
	/** The warhead parts by type: HE, thermal, AP. */
	private final ModelPart[] warheads = new ModelPart[3];
	private final ModelPart dropper;
	/** [slot][type] */
	private final ModelPart[][] bombs = new ModelPart[BOMB_SLOTS][3];
	//? if <1.21.11 {
	/*private final ModelPart root;
	*///?}

	public DroneModel(ModelPart root) {
		//? if >=1.21.11 {
		super(root);
		//?} else {
		/*this.root = root;
		*///?}
		warheads[0] = root.getChild("payload");
		warheads[1] = root.getChild("payload_thermal");
		warheads[2] = root.getChild("payload_ap");
		dropper = root.getChild("dropper");
		for (int slot = 0; slot < BOMB_SLOTS; slot++) {
			for (int t = 0; t < 3; t++) {
				bombs[slot][t] = dropper.getChild("bomb" + slot + "_" + TYPES[t]);
			}
		}
		for (int i = 0; i < 4; i++) {
			props[i] = root.getChild(MOTORS[i]).getChild("prop");
			for (int b = 0; b < 4; b++) {
				blades[i][b] = props[i].getChild("blade" + b);
			}
		}
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2F, -1.5F, -6F, 4F, 3F, 12F), PartPose.ZERO);
		root.addOrReplaceChild("battery", CubeListBuilder.create().texOffs(0, 16).addBox(-2F, 1.5F, -3.5F, 4F, 2.5F, 7F), PartPose.ZERO);
		root.addOrReplaceChild("camera", CubeListBuilder.create().texOffs(24, 16).addBox(-1.5F, -1F, -8.5F, 3F, 2.5F, 2.5F), PartPose.ZERO);
		// Warheads slung under the frame, the business end at the nose. The pivot is on the top face, so they grow
		// downwards and forwards with their size. HE: a long tube with an impact fuse.
		root.addOrReplaceChild("payload", CubeListBuilder.create()
				.texOffs(32, 28).addBox(-1.5F, -3F, -9F, 3F, 3F, 11F)
				.texOffs(32, 44).addBox(-1F, -2.5F, -10F, 2F, 2F, 1F),
			PartPose.offset(0, -1.5F, 0));
		// Thermobaric: a fat canister.
		root.addOrReplaceChild("payload_thermal", CubeListBuilder.create()
				.texOffs(0, 76).addBox(-2F, -4F, -7F, 4F, 4F, 8F)
				.texOffs(32, 44).addBox(-1F, -3F, -8F, 2F, 2F, 1F),
			PartPose.offset(0, -1.5F, 0));
		// AP: a shaped charge with a standoff probe at the nose.
		root.addOrReplaceChild("payload_ap", CubeListBuilder.create()
				.texOffs(0, 64).addBox(-2F, -4F, -4F, 4F, 4F, 6F)
				.texOffs(24, 64).addBox(-0.5F, -2.5F, -9F, 1F, 1F, 5F),
			PartPose.offset(0, -1.5F, 0));
		// Payload dropper: a rail under the frame, the bombs hanging nose down from it, the next to drop at the front.
		PartDefinition rail = root.addOrReplaceChild("dropper", CubeListBuilder.create()
				.texOffs(0, 90).addBox(-1F, -1F, -6.5F, 2F, 1F, 13F),
			PartPose.offset(0, -1.5F, 0));
		for (int slot = 0; slot < BOMB_SLOTS; slot++) {
			float z = -4.8F + slot * 2.4F;
			for (int t = 0; t < 3; t++) {
				rail.addOrReplaceChild("bomb" + slot + "_" + TYPES[t], CubeListBuilder.create()
						.texOffs(32 + t * 8, 90).addBox(-0.8F, -3.4F, -0.8F, 1.6F, 2.4F, 1.6F),
					PartPose.offset(0, 0, z));
			}
		}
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
			// Four blades out from the hub, each its own part so a broken one can be drawn short (scaled from the hub).
			PartDefinition prop = motor.addOrReplaceChild("prop", CubeListBuilder.create(), PartPose.offset(0, 2.1F, 0));
			for (int b = 0; b < 4; b++) {
				prop.addOrReplaceChild("blade" + b,
					CubeListBuilder.create().texOffs(0, b % 2 == 0 ? 44 : 48).addBox(0F, b % 2 * 0.01F, -0.8F, 6.3F, 0.2F, 1.6F),
					PartPose.rotation(0, b * (float) (Math.PI / 2), 0));
			}
		}
		return LayerDefinition.create(mesh, 64, 128);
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
		for (int t = 0; t < 3; t++) {
			ModelPart w = warheads[t];
			w.visible = state.warhead == t;
			w.xScale = state.payloadScale;
			w.yScale = state.payloadScale;
			w.zScale = state.payloadScale;
		}
		dropper.visible = state.dropper;
		for (int slot = 0; slot < BOMB_SLOTS; slot++) {
			for (int t = 0; t < 3; t++) {
				bombs[slot][t].visible = slot < state.bombs.length && state.bombs[slot] == t;
			}
		}
		for (int i = 0; i < 4; i++) {
			// Diagonal motors spin the same way (props-in / props-out layout).
			float dir = (i == 0 || i == 3) ? 1 : -1;
			props[i].yRot = dir * state.propAngle + i;
			for (int b = 0; b < 4; b++) {
				float length = net.blockflight.physics.DroneState.bladeLength(state.propHealth[i], i, b);
				blades[i][b].xScale = length;
			}
		}
	}
}
