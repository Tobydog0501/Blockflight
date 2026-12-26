package net.blockflight.client.mixin;

//? if >=26.1 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
//?}
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//? if >=26.1 {
import com.llamalad7.mixinextras.sugar.Local;
//?}
//? if fabric {
import net.blockflight.client.compat.ReplayModCompat;
//?}
import net.blockflight.client.config.ClientConfig;
//? if >=26.1 {
import net.blockflight.client.record.ExtraSections;
//?}
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.session.FpvSession;
//? if >=26.1 {
import net.minecraft.client.Camera;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;
//?} else {
/*import net.minecraft.client.renderer.LevelRenderer;
*///?}
//? if fabric {
import net.minecraft.client.player.LocalPlayer;
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
*///?}
//? if !fabric && <26.1 {
/*import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if fabric {
import org.spongepowered.asm.mixin.injection.Constant;
//?}

/** Lets the pilot see their own body from the drone, but not from inside their head. */
//? if >=26.1 {
@Mixin(LevelExtractor.class)
//?} else {
/*@Mixin(LevelRenderer.class)
*///?}
public abstract class LevelExtractorMixin {
	//? if fabric {
	/**
	 * Minecraft hides the player's own body while the camera is on something else. (Not {@code args = "classValue=..."}: names in there aren't translated for the
	 * released jar of 1.21.11, so it only worked in development.)
	 */
	@WrapOperation(method = "extractVisibleEntities", constant = @Constant(classValue = LocalPlayer.class), require = 0)
	private boolean blockflight$showPilot(Object entity, Operation<Boolean> isLocalPlayer) {
		// In a replay the local player is Replay Mod's camera, not a pilot's body.
		boolean fromTheDrone = (FpvSession.get().active() || ExtraViews.drawing()) && ExtraViews.view() != ClientConfig.CameraView.LINE_OF_SIGHT
			&& !ReplayModCompat.inReplay();
		return isLocalPlayer.call(entity) && !fromTheDrone;
	}
	//?}

	//? if !fabric && >=26.1 {
	/*// NeoForge always draws the player's own body. In line of sight, the camera is inside its head.
	@WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;isEntityVisible(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDFJ)Z"))
	private boolean blockflight$hidePilot(LevelExtractor self, Entity entity, Frustum frustum, double x, double y, double z, float partialTicks, long fade,
		Operation<Boolean> original) {
		return !blockflight$inTheHead(entity) && original.call(self, entity, frustum, x, y, z, partialTicks, fade);
	}
	*///?} elif !fabric {
	/*// NeoForge and Forge always draw the player's own body. In line of sight, the camera is inside its head.
	@WrapOperation(
		//? if >=1.21.11 {
		method = "extractVisibleEntities",
		//?} else {
		/^method = "renderLevel",
		^///?}
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"))
	private boolean blockflight$hidePilot(EntityRenderDispatcher dispatcher, Entity entity, Frustum frustum, double x, double y, double z, Operation<Boolean> original) {
		return !blockflight$inTheHead(entity) && original.call(dispatcher, entity, frustum, x, y, z);
	}
	*///?}

	//? if !fabric {
	/*private static boolean blockflight$inTheHead(Entity entity) {
		return entity == Minecraft.getInstance().player && (FpvSession.get().active() || ExtraViews.drawing())
			&& ExtraViews.view() == ClientConfig.CameraView.LINE_OF_SIGHT;
	}
	*///?}

	//? if >=26.1 {
	/** What's loaded stays centred on the screen's camera while an extra picture is drawn (see LevelRendererMixin). */
	@WrapWithCondition(method = "extract", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/SectionUpdateTracker;repositionCamera(Lnet/minecraft/core/SectionPos;)V"))
	private boolean blockflight$keepTheArea(SectionUpdateTracker tracker, SectionPos camera) {
		return !ExtraViews.drawing();
	}

	/**
	 * Which sections are visible has been worked out already for an extra picture. With a captured view (a debug feature), Minecraft leaves its list as it is,
	 * so it's told that there is one.
	 */
	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Camera;getCapturedFrustum()Lnet/minecraft/client/renderer/culling/Frustum;"))
	private @Nullable Frustum blockflight$ownSections(@Nullable Frustum captured, @Local(argsOnly = true) Camera camera) {
		return ExtraViews.drawing() && !ExtraSections.OTHER_RENDERER ? camera.getCullFrustum() : captured;
	}
	//?}
}
