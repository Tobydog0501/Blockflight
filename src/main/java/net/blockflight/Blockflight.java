package net.blockflight;

import net.blockflight.compat.TaczCompat;
import net.blockflight.config.LegacyConfig;
import net.blockflight.config.ServerConfig;
import net.blockflight.network.ModPayloads;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.registry.ModTabs;
import net.blockflight.server.PilotSessions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common setup, called by the mod loader's entry point (BlockflightFabric / BlockflightNeoForge / BlockflightForge). */
public final class Blockflight {
	public static final String MOD_ID = "blockflight";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private Blockflight() {
	}

	/** Config, packets and server-side packet handlers. Registries are filled separately (see the loader entry point). */
	public static void init() {
		LegacyConfig.migrate();
		ServerConfig.load();
		ModPayloads.init();
		PilotSessions.init();
		// Looks TaCZ's API up now (if TaCZ is installed), so a mismatch shows in the log at startup.
		TaczCompat.available();
	}

	/** Fills every registry at once (Fabric; NeoForge and Forge fill them one registry event at a time). */
	public static void registerContent() {
		ModComponents.init();
		ModBlocks.init();
		ModBlocks.registerPoi();
		ModBlockEntities.init();
		ModEntities.init();
		ModItems.init();
		ModTabs.init();
	}

	public static Identifier id(String path) {
		//? if >=1.21 {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
		//?} else {
		/*return new Identifier(MOD_ID, path);
		*///?}
	}

	/** Shows a message to the player above the hotbar (action bar). */
	public static void overlay(Player player, Component message) {
		//? if >=26.1 {
		player.sendOverlayMessage(message);
		//?} else {
		/*player.displayClientMessage(message, true);
		*///?}
	}
}
