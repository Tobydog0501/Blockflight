package net.blockflight.platform;

import java.nio.file.Path;
//? if fabric {
import net.fabricmc.loader.api.FabricLoader;
//?} elif neoforge {
/*import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
*///?} else {
/*import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
*///?}

/** The few things the mod asks its mod loader (Fabric, NeoForge or Forge). */
public final class Platform {
	private Platform() {
	}

	/** The game's config folder. */
	public static Path configDir() {
		//? if fabric {
		return FabricLoader.getInstance().getConfigDir();
		//?} else {
		/*return FMLPaths.CONFIGDIR.get();
		*///?}
	}

	/** Whether another mod is installed. Also works early (mixin plugins), before mods are constructed. */
	public static boolean isModLoaded(String id) {
		//? if fabric {
		return FabricLoader.getInstance().isModLoaded(id);
		//?} else {
		/*ModList mods = ModList.get();
		return mods != null ? mods.isLoaded(id) : LoadingModList.get().getModFileById(id) != null;
		*///?}
	}
}
