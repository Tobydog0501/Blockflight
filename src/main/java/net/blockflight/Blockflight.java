package net.blockflight;

import net.fabricmc.api.ModInitializer;
import net.blockflight.config.LegacyConfig;
import net.blockflight.config.ServerConfig;
import net.blockflight.network.ModPayloads;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.server.PilotSessions;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Blockflight implements ModInitializer {
	public static final String MOD_ID = "blockflight";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LegacyConfig.migrate();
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
