package net.blockflight.mixin;

//? if >=1.21 && <1.21.2 {
/*import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A bug of Minecraft 1.21.1 itself: "Saving world" can stay forever. The step that unloads a chunk puts itself back into
// the queue as long as the chunk is still being loaded, even if the chunk was needed again in the meantime. While playing,
// each tick stops after its time. On closing the world nothing stops it, and the loading waits for the very thread that
// keeps trying. It takes several far jumps in quick succession, as fast drones and maps with teleporters make them.
// A chunk that was taken back isn't waiting to be unloaded any more, so there's nothing left to do for the step.
// (1.20.1 and 1.21.11 do all this in another way.)
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
	@Shadow
	@Final
	private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

	// Not required: if another mod has rewritten this part of the game, that one takes care of it.
	@Inject(method = "scheduleUnload", at = @At("HEAD"), cancellable = true, require = 0)
	private void blockflight$nothingToUnload(long pos, ChunkHolder holder, CallbackInfo ci) {
		if (pendingUnloads.get(pos) != holder) {
			ci.cancel();
		}
	}
}
*///?}
