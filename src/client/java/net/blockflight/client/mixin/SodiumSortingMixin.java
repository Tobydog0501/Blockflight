package net.blockflight.client.mixin;

//? if <1.20.5 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
*///?}
import net.blockflight.client.record.ExtraViews;
//? if >=1.20.5 {
import org.joml.Vector3dc;
//?} else {
/*import net.minecraft.world.phys.Vec3;
*///?}
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.20.5 {
import org.spongepowered.asm.mixin.injection.ModifyArg;
//?} else {
/*import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

/**
 * Sodium sorts glass and water anew when the camera moves past them. The extra pictures of a recording ({@link ExtraViews}) are taken from somewhere else, so to
 * Sodium the camera would jump to and fro with every picture, and now and then the screen would show what was sorted for another one. So when it comes to
 * sorting, it only hears of the screen's camera. Only applies when Sodium (on 1.20.1 Embeddium or Rubidium) is installed, and a change there just turns it off.
 */
@Pseudo
//? if >=1.20.5 {
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
//?} else {
/*// (The name in two parts, or stonecutter.gradle.kts would rename it like Minecraft's class.)
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.Render" + "SectionManager", remap = false)
*///?}
public abstract class SodiumSortingMixin {
	//? if >=1.20.5 {
	@Unique
	private static final String BLOCKFLIGHT_MOVEMENT =
		"Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/CameraMovement;<init>(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;)V";
	/** Where the screen's camera is, and where it was in the screen frame before. */
	@Unique
	private @Nullable Vector3dc blockflight$now;
	@Unique
	private @Nullable Vector3dc blockflight$before;

	/** What gets sorted from now on is sorted for this camera. */
	@ModifyArg(method = "setupTerrain", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;prepareFrame(Lorg/joml/Vector3dc;)V"))
	private Vector3dc blockflight$sortFor(Vector3dc camera) {
		if (ExtraViews.drawing()) {
			return blockflight$now != null ? blockflight$now : camera;
		}
		blockflight$before = blockflight$now;
		blockflight$now = camera;
		return camera;
	}

	/** What the camera has moved past since the last frame is sorted anew: only the screen's camera moves. */
	@ModifyArg(method = "setupTerrain", index = 0, require = 0, at = @At(value = "INVOKE", target = BLOCKFLIGHT_MOVEMENT))
	private Vector3dc blockflight$movedFrom(Vector3dc last) {
		Vector3dc from = ExtraViews.drawing() ? blockflight$now : blockflight$before;
		return from != null ? from : last;
	}

	@ModifyArg(method = "setupTerrain", index = 1, require = 0, at = @At(value = "INVOKE", target = BLOCKFLIGHT_MOVEMENT))
	private Vector3dc blockflight$movedTo(Vector3dc camera) {
		return ExtraViews.drawing() && blockflight$now != null ? blockflight$now : camera;
	}
	//?} else {
	/*// Where the screen's camera is.
	@Unique
	private @Nullable Vec3 blockflight$now;

	// What gets sorted from now on is sorted for this camera.
	@ModifyExpressionValue(method = "update", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;", remap = true))
	private Vec3 blockflight$sortFor(Vec3 camera) {
		if (ExtraViews.drawing()) {
			return blockflight$now != null ? blockflight$now : camera;
		}
		blockflight$now = camera;
		return camera;
	}

	// What's too far from where it was sorted last is sorted anew.
	@Inject(method = "checkTranslucencyChange", at = @At("HEAD"), cancellable = true, require = 0)
	private void blockflight$onlyForTheScreen(CallbackInfo ci) {
		if (ExtraViews.drawing()) ci.cancel();
	}
	*///?}
}
