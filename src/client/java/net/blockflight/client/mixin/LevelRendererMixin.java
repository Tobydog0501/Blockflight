package net.blockflight.client.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.blockflight.client.record.ExtraSections;
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.record.SectionLists;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
//? if >=1.20.5 {
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//?}
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.culling.Frustum;
*///?}
//? if >=1.21.11 {
import net.minecraft.world.phys.Vec3;
//?}
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The extra pictures of a recording ({@link ExtraViews}) are taken from somewhere else than the screen's. What Minecraft remembers about the screen's
 * camera (which chunk sections it sees, what the loaded area is centred on, how water and glass are sorted) must not follow them, or it would all be worked
 * out anew for every picture and be missing on the screen meanwhile. So that is left alone, and the extra picture gets a list of its own.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin implements SectionLists {
	//? if >=1.21.11 {
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> nearbyVisibleSections;
	//?} elif >=1.20.5 {
	/*@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	*///?} else {
	/*@Shadow
	@Final
	private ObjectArrayList<Object> renderChunksInFrustum;
	*///?}
	@Shadow
	private @Nullable ViewArea viewArea;
	//? if <1.21.11 {
	/*// Where the translucent blocks were last sorted for.
	@Shadow
	private double xTransparentOld;
	@Shadow
	private double yTransparentOld;
	@Shadow
	private double zTransparentOld;
	@Unique
	private double blockflight$sortedX;
	@Unique
	private double blockflight$sortedY;
	@Unique
	private double blockflight$sortedZ;
	*///?}

	@Unique
	private final ExtraSections blockflight$extra = new ExtraSections();
	/** The screen's lists, while they're put aside. */
	@Unique
	private final ObjectArrayList<Object> blockflight$aside = new ObjectArrayList<>();
	//? if >=1.21.11 {
	@Unique
	private final ObjectArrayList<SectionRenderDispatcher.RenderSection> blockflight$nearbyAside = new ObjectArrayList<>();
	//?}
	@Unique
	private @Nullable ViewArea blockflight$areaBefore;
	@Unique
	private boolean blockflight$putAside;

	@Unique
	@SuppressWarnings("unchecked")
	private ObjectArrayList<Object> blockflight$visible() {
		//? if >=1.20.5 {
		return (ObjectArrayList<Object>) (ObjectArrayList<?>) visibleSections;
		//?} else {
		/*return renderChunksInFrustum;
		*///?}
	}

	@Override
	//? if >=26.1 {
	public void blockflight$beginExtra(Camera camera) {
	//?} else {
	/*public void blockflight$beginExtra() {
	*///?}
		if (ExtraSections.OTHER_RENDERER) return;
		blockflight$putAside = true;
		blockflight$areaBefore = viewArea;
		blockflight$aside.clear();
		blockflight$aside.addAll(blockflight$visible());
		//? if >=1.21.11 {
		blockflight$nearbyAside.clear();
		blockflight$nearbyAside.addAll(nearbyVisibleSections);
		nearbyVisibleSections.clear();
		//?} else {
		/*blockflight$sortedX = xTransparentOld;
		blockflight$sortedY = yTransparentOld;
		blockflight$sortedZ = zTransparentOld;
		*///?}
		//? if >=26.1 {
		blockflight$visible().clear();
		if (viewArea != null) blockflight$visible().addAll(blockflight$extra.find(viewArea, camera.position(), camera.getCullFrustum()));
		//?}
	}

	@Override
	public void blockflight$endExtra() {
		// (A picture can break off before it got that far.)
		if (!blockflight$putAside) return;
		blockflight$putAside = false;
		blockflight$visible().clear();
		// (Unless everything was loaded anew meanwhile: then they are gone.)
		if (viewArea == blockflight$areaBefore) {
			blockflight$visible().addAll(blockflight$aside);
			//? if >=1.21.11 {
			nearbyVisibleSections.clear();
			nearbyVisibleSections.addAll(blockflight$nearbyAside);
			//?}
		}
		blockflight$aside.clear();
		//? if >=1.21.11 {
		blockflight$nearbyAside.clear();
		//?} else {
		/*xTransparentOld = blockflight$sortedX;
		yTransparentOld = blockflight$sortedY;
		zTransparentOld = blockflight$sortedZ;
		*///?}
		blockflight$areaBefore = null;
	}

	//? if >=26.1 {
	@Inject(method = "repositionCamera", at = @At("HEAD"), cancellable = true)
	private void blockflight$keepTheArea(CameraRenderState camera, CallbackInfo ci) {
		if (ExtraViews.drawing()) ci.cancel();
	}
	//?} elif >=1.21.11 {
	/*@Inject(method = "cullTerrain", at = @At("HEAD"), cancellable = true)
	private void blockflight$ownSections(Camera camera, Frustum frustum, boolean spectator, CallbackInfo ci) {
		if (ExtraViews.drawing() && !ExtraSections.OTHER_RENDERER) {
			visibleSections.clear();
			if (viewArea != null) visibleSections.addAll(blockflight$extra.find(viewArea, camera.position(), frustum));
			ci.cancel();
		}
	}
	*///?} elif >=1.20.5 {
	/*@Inject(method = "setupRender", at = @At("HEAD"), cancellable = true)
	private void blockflight$ownSections(Camera camera, Frustum frustum, boolean hasCapturedFrustum, boolean spectator, CallbackInfo ci) {
		if (ExtraViews.drawing() && !ExtraSections.OTHER_RENDERER) {
			visibleSections.clear();
			if (viewArea != null) visibleSections.addAll(blockflight$extra.find(viewArea, camera.getPosition(), frustum));
			blockflight$sortedForThis(camera);
			ci.cancel();
		}
	}
	*///?} else {
	/*@Inject(method = "setupRender", at = @At("HEAD"), cancellable = true)
	private void blockflight$ownSections(Camera camera, Frustum frustum, boolean hasCapturedFrustum, boolean spectator, CallbackInfo ci) {
		if (ExtraViews.drawing() && !ExtraSections.OTHER_RENDERER) {
			renderChunksInFrustum.clear();
			if (viewArea != null) blockflight$extra.find(viewArea, camera.getPosition(), frustum).forEach(s -> renderChunksInFrustum.add(ExtraSections.wrapped(s)));
			blockflight$sortedForThis(camera);
			ci.cancel();
		}
	}
	*///?}

	//? if >=1.21.11 {
	@Inject(method = "scheduleTranslucentSectionResort", at = @At("HEAD"), cancellable = true)
	private void blockflight$keepTheSorting(Vec3 camera, CallbackInfo ci) {
		if (ExtraViews.drawing()) ci.cancel();
	}
	//?} else {
	/*// Nothing is sorted again if the camera hasn't moved since the last time.
	@Unique
	private void blockflight$sortedForThis(Camera camera) {
		xTransparentOld = camera.getPosition().x;
		yTransparentOld = camera.getPosition().y;
		zTransparentOld = camera.getPosition().z;
	}
	*///?}
}
