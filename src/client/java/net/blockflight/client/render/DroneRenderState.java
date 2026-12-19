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
	/** Health of the four props (0..1), front left, front right, rear left, rear right: broken blades are drawn short. */
	public final float[] propHealth = {1, 1, 1, 1};
	/** Model size for the frame (1 = 5"). */
	public float frameScale = 1;
	/** The warhead's type (ordinal: HE, thermal, AP), or -1 for none. */
	public int warhead = -1;
	/** A creative warhead: drawn purple. */
	public boolean creative;
	/** Size of the warhead: 1 for 900 g (3 TNT), larger for heavier ones. */
	public float payloadScale = 1;
	public boolean dropper;
	/** The dropper's bombs by slot: their types (ordinals), the next to drop first. */
	public int[] bombs = new int[0];
}
