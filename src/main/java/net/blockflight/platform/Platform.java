package net.blockflight.platform;

import java.nio.file.Path;
import net.blockflight.Blockflight;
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

	/** The version of this mod, with the Minecraft version and mod loader it was built for: "0.9.6+26.3", "0.9.6+1.21.1-neoforge". */
	public static String modVersion() {
		//? if fabric {
		return FabricLoader.getInstance().getModContainer(Blockflight.MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString();
		//?} else {
		/*return ModList.get().getModContainerById(Blockflight.MOD_ID).orElseThrow().getModInfo().getVersion().toString();
		*///?}
	}
}
