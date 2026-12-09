package net.blockflight.client.mixin;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Skips the Replay Mod mixins when it isn't installed, so Mixin doesn't log its missing classes as errors. */
public final class BlockflightMixinPlugin implements IMixinConfigPlugin {
	private static final String REPLAY_MOD_PACKAGE = "com.replaymod.";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return !targetClassName.startsWith(REPLAY_MOD_PACKAGE) || FabricLoader.getInstance().isModLoaded("replaymod");
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public @Nullable String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public @Nullable List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
