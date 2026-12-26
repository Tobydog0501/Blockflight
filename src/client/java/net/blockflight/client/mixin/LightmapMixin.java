package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
//?} elif >=1.21.11 {
/*import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.injection.ModifyArg;
*///?} else {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LightTexture;
*///?}

/**
 * Drone vision "Full bright": gamma 100 while looking through the drone. The lightmap shader mixes each light level
 * towards a brightened curve by the gamma option (0..1 in vanilla); 100 saturates every level to full brightness.
 * The Darkness effect's pulse is dropped too, or it would black out the saturated lightmap.
 */
//? if >=26.1 {
@Mixin(LightmapRenderStateExtractor.class)
//?} else {
/*@Mixin(LightTexture.class)
*///?}
public abstract class LightmapMixin {
	@Unique
	private static final float BLOCKFLIGHT_FULL_BRIGHT_GAMMA = 100.0F;

	/** Whether the lightmap that's on the graphics card is a fully bright one. */
	@Unique
	private boolean blockflight$bright;
	@Shadow
	//? if >=26.1 {
	private boolean needsUpdate;
	//?} else {
	/*private boolean updateLightTexture;
	*///?}

	/**
	 * Minecraft makes a new lightmap once a tick. In a recording, one view can be fully bright and the next one not, in the same frame: then it needs another
	 * one at once.
	 */
	//? if >=26.1 {
	@Inject(method = "extract", at = @At("HEAD"))
	private void blockflight$changeOver(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
	//?} else {
	/*@Inject(method = "updateLightTexture", at = @At("HEAD"))
	private void blockflight$changeOver(float partialTicks, CallbackInfo ci) {
	*///?}
		boolean bright = FpvSession.get().fullBright();
		if (bright != blockflight$bright) {
			blockflight$bright = bright;
			//? if >=26.1 {
			needsUpdate = true;
			//?} else {
			/*updateLightTexture = true;
			*///?}
		}
	}

	//? if >=26.1 {
	@Inject(method = "extract", at = @At("TAIL"))
	private void blockflight$fullBright(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
		if (state.needsUpdate && FpvSession.get().fullBright()) {
			state.brightness = BLOCKFLIGHT_FULL_BRIGHT_GAMMA;
			state.darknessEffectScale = 0;
		}
	}
	//?} elif >=1.21.11 {
	/*// The lightmap uniform block: ambient, sky, block, night vision, darkness scale (4), darken world, brightness (6).
	@ModifyArg(method = "updateLightTexture", index = 0, at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 6))
	private float blockflight$fullBright(float brightness) {
		return FpvSession.get().fullBright() ? BLOCKFLIGHT_FULL_BRIGHT_GAMMA : brightness;
	}

	@ModifyArg(method = "updateLightTexture", index = 0, at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 4))
	private float blockflight$noDarkness(float darknessScale) {
		return FpvSession.get().fullBright() ? 0 : darknessScale;
	}
	*///?} else {
	/*// 1.21.1 builds the lightmap on the CPU from two options: the Darkness effect scale (read first), then gamma.
	@ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", ordinal = 1))
	private float blockflight$fullBright(float gamma) {
		return FpvSession.get().fullBright() ? BLOCKFLIGHT_FULL_BRIGHT_GAMMA : gamma;
	}

	@ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", ordinal = 0))
	private float blockflight$noDarkness(float darknessScale) {
		return FpvSession.get().fullBright() ? 0 : darknessScale;
	}
	*///?}
}
