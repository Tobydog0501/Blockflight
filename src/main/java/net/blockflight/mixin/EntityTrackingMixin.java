package net.blockflight.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.blockflight.server.PilotSessions;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each tick Minecraft looks at which entities have come near a player who has moved. A pilot's body doesn't move, their drone does. (Not required, like {@link TrackedEntityMixin}.) */
@Mixin(ChunkMap.class)
public abstract class EntityTrackingMixin {
	@Shadow
	@Final
	private Int2ObjectMap<?> entityMap;
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "tick()V", at = @At("TAIL"), require = 0)
	private void blockflight$aroundTheDrones(CallbackInfo ci) {
		PilotSessions.lookFromDrones(level, entityMap.values());
	}
}
