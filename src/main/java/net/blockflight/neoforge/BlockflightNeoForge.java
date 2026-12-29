package net.blockflight.neoforge;

//? if neoforge {
/*import net.blockflight.Blockflight;
import net.blockflight.compat.ArmedPillagers;
import net.blockflight.network.Net;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.registry.ModTabs;
import net.blockflight.server.PilotSessions;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/^* NeoForge entry point (neoforge.mods.toml). ^/
@Mod(Blockflight.MOD_ID)
public class BlockflightNeoForge {
	public BlockflightNeoForge(IEventBus modBus) {
		Blockflight.init();

		// The registries are only open during their RegisterEvent. Loading a registry class registers its entries.
		modBus.addListener(RegisterEvent.class, event -> {
			if (event.getRegistryKey().equals(Registries.DATA_COMPONENT_TYPE)) ModComponents.init();
			else if (event.getRegistryKey().equals(Registries.BLOCK)) ModBlocks.init();
			else if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) ModBlockEntities.init();
			else if (event.getRegistryKey().equals(Registries.ENTITY_TYPE)) ModEntities.init();
			else if (event.getRegistryKey().equals(Registries.ITEM)) ModItems.init();
			else if (event.getRegistryKey().equals(Registries.POINT_OF_INTEREST_TYPE)) ModBlocks.registerPoi();
			else if (event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) ModTabs.init();
		});
		modBus.addListener(RegisterPayloadHandlersEvent.class, event -> Net.register(event.registrar("1")));

		IEventBus game = NeoForge.EVENT_BUS;
		game.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) PilotSessions.onJoin(player);
		});
		game.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) PilotSessions.onDisconnect(player);
		});
		game.addListener(EventPriority.HIGHEST, EntityJoinLevelEvent.class, event -> ArmedPillagers.joins(event.getEntity()));
		game.addListener(ServerTickEvent.Post.class, event -> PilotSessions.onServerTick(event.getServer()));
		game.addListener(ServerStartingEvent.class, event -> PilotSessions.onServerStarting(event.getServer()));
		game.addListener(ServerStoppingEvent.class, event -> PilotSessions.onServerStopping(event.getServer()));
		game.addListener(ServerStoppedEvent.class, event -> PilotSessions.onServerStopped(event.getServer()));
	}
}
*///?}
