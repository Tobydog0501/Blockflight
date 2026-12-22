package net.blockflight.client.mixin;

import net.blockflight.client.render.DroneHitboxLines;
import net.blockflight.entity.DroneEntity;
//? if >=1.21.11 {
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
//?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
*///?}
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** F3+B shows the parts of a drone that can be hit, inside Minecraft's own white box around all of it. */
//? if >=1.21.11 {
@Mixin(EntityHitboxDebugRenderer.class)
//?} else {
/*@Mixin(EntityRenderDispatcher.class)
*///?}
public abstract class HitboxRendererMixin {
	//? if >=1.21.11 {
	@Inject(method = "showHitboxes", at = @At("TAIL"), require = 0)
	private void blockflight$droneParts(Entity entity, float partialTicks, boolean serverSide, CallbackInfo ci) {
		if (entity instanceof DroneEntity drone && !serverSide) {
			DroneHitboxLines.draw(drone, partialTicks);
		}
	}
	//?} elif >=1.21 {
	/*@Inject(method = "renderHitbox", at = @At("TAIL"), require = 0)
	private static void blockflight$droneParts(PoseStack pose, VertexConsumer lines, Entity entity, float partialTicks, float red, float green,
		float blue, CallbackInfo ci) {
		if (entity instanceof DroneEntity drone) {
			DroneHitboxLines.draw(pose, lines, drone, partialTicks);
		}
	}
	*///?} else {
	/*@Inject(method = "renderHitbox", at = @At("TAIL"), require = 0)
	private static void blockflight$droneParts(PoseStack pose, VertexConsumer lines, Entity entity, float partialTicks, CallbackInfo ci) {
		if (entity instanceof DroneEntity drone) {
			DroneHitboxLines.draw(pose, lines, drone, partialTicks);
		}
	}
	*///?}
}
