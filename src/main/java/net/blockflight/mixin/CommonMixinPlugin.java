package net.blockflight.mixin;

import java.util.List;
import java.util.Set;
import net.blockflight.platform.Platform;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Skips the TaCZ mixins when TaCZ isn't installed, so Mixin doesn't log its missing classes as errors. */
public final class CommonMixinPlugin implements IMixinConfigPlugin {
	private static final String TACZ_PACKAGE = "com.tacz.";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return !targetClassName.startsWith(TACZ_PACKAGE) || Platform.isModLoaded("tacz");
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

	/** {@code ChunkMapMixin} is only for Minecraft 1.21.1, so it isn't in blockflight.mixins.json. */
	@Override
	public @Nullable List<String> getMixins() {
		//? if >=1.21 && <1.21.2 {
		/*return List.of("ChunkMapMixin");
		*///?} else {
		return null;
		//?}
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
