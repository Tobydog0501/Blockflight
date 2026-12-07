package net.blockflight.client.mixin;

import net.blockflight.client.session.FpvSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26.1 {
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?} else {
/*import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.injection.ModifyArg;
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

	//? if >=26.1 {
	@Inject(method = "extract", at = @At("TAIL"))
	private void blockflight$fullBright(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
		if (state.needsUpdate && FpvSession.get().fullBright()) {
			state.brightness = BLOCKFLIGHT_FULL_BRIGHT_GAMMA;
			state.darknessEffectScale = 0;
		}
	}
	//?} else {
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
	*///?}
}
