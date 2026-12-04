package net.fpvmod;

import net.fabricmc.api.ModInitializer;
import net.fpvmod.config.ServerConfig;
import net.fpvmod.network.ModPayloads;
import net.fpvmod.registry.ModComponents;
import net.fpvmod.registry.ModEntities;
import net.fpvmod.registry.ModItems;
import net.fpvmod.server.PilotSessions;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FpvMod implements ModInitializer {
	public static final String MOD_ID = "fpvmod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ServerConfig.load();
		ModComponents.init();
		ModEntities.init();
		ModItems.init();
		ModPayloads.init();
		PilotSessions.init();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
