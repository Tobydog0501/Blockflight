package net.blockflight.client.mixin;

import java.util.List;
import java.util.Set;
import net.blockflight.platform.Platform;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Skips the mixins into other mods when those aren't installed, so Mixin doesn't log their missing classes as errors. */
public final class BlockflightMixinPlugin implements IMixinConfigPlugin {
	private static final String REPLAY_MOD_PACKAGE = "com.replaymod.";
	private static final String TACZ_PACKAGE = "com.tacz.";
	private static final String SODIUM_PACKAGE = "net.caffeinemc.mods.sodium.";
	/** Sodium's old one, which Embeddium and Rubidium have kept. */
	private static final String OLD_SODIUM_PACKAGE = "me.jellysquid.mods.sodium.";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (targetClassName.startsWith(REPLAY_MOD_PACKAGE)) return Platform.isModLoaded("replaymod");
		if (targetClassName.startsWith(TACZ_PACKAGE)) return Platform.isModLoaded("tacz");
		if (targetClassName.startsWith(SODIUM_PACKAGE)) return Platform.isModLoaded("sodium");
		if (targetClassName.startsWith(OLD_SODIUM_PACKAGE)) return Platform.isModLoaded("embeddium") || Platform.isModLoaded("rubidium");
		return true;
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
