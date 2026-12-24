package net.blockflight.client.render;

//? if >=1.21.11 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;

public class DroneRenderState extends EntityRenderState {
	public final Quaternionf rotation = new Quaternionf();
	public DroneLook look = new DroneLook();
}
//?}
