package net.blockflight.client.render;

//? if >=1.21.11 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}
import org.joml.Quaternionf;

//? if >=1.21.11 {
public class DroneRenderState extends EntityRenderState {
//?} else {
/*// 1.21.1 has no render states: DroneRenderer fills in its own one.
public class DroneRenderState {
*///?}
	public final Quaternionf rotation = new Quaternionf();
	public float propAngle;
	public boolean kamikaze;
	/** A Creative Kamikaze Drone: drawn with a purple warhead. */
	public boolean creative;
	/** Size of the kamikaze warhead: 1 for the default payload, larger for heavier ones. */
	public float payloadScale = 1;
}
