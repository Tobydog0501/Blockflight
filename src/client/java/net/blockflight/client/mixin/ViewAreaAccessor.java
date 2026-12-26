package net.blockflight.client.mixin;

import net.minecraft.client.renderer.ViewArea;
//? if <26.1 {
/*import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
*///?}
import org.spongepowered.asm.mixin.Mixin;
//? if <26.1 {
/*import org.spongepowered.asm.mixin.gen.Invoker;
*///?}

/** The chunk section at a position (public from 26.1 on, so there this is empty). */
@Mixin(ViewArea.class)
public interface ViewAreaAccessor {
	//? if <26.1 {
	/*@Invoker("getRenderSectionAt")
	SectionRenderDispatcher.RenderSection blockflight$sectionAt(BlockPos pos);
	*///?}
}
