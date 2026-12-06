package net.blockflight.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;

public class DroneRenderState extends EntityRenderState {
	public final Quaternionf rotation = new Quaternionf();
	public float propAngle;
	public float motor;
	public boolean armed;
	public boolean kamikaze;
	/** Size of the kamikaze warhead: 1 for the default payload, larger for heavier ones. */
	public float payloadScale = 1;
}
