package net.blockflight.forge;

//? if forge {
/*import net.blockflight.Blockflight;
import net.blockflight.compat.ArmedPillagers;
import net.blockflight.network.Net;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModEntities;
import net.blockflight.registry.ModItems;
import net.blockflight.registry.ModTabs;
import net.blockflight.server.PilotSessions;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

/^* Forge (1.20.1) entry point (mods.toml). ^/
@Mod(Blockflight.MOD_ID)
public class BlockflightForge {
	public BlockflightForge() {
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		Blockflight.init();
		Net.register();

		// The registries are only open during their RegisterEvent. Loading a registry class registers its entries.
		modBus.addListener((RegisterEvent event) -> {
			if (event.getRegistryKey().equals(Registries.BLOCK)) ModBlocks.init();
			else if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) ModBlockEntities.init();
			else if (event.getRegistryKey().equals(Registries.ENTITY_TYPE)) ModEntities.init();
			else if (event.getRegistryKey().equals(Registries.ITEM)) ModItems.init();
			else if (event.getRegistryKey().equals(Registries.POINT_OF_INTEREST_TYPE)) ModBlocks.registerPoi();
			else if (event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) ModTabs.init();
		});

		IEventBus game = MinecraftForge.EVENT_BUS;
		game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) PilotSessions.onJoin(player);
		});
		game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) PilotSessions.onDisconnect(player);
		});
		game.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent event) -> ArmedPillagers.joins(event.getEntity()));
		game.addListener((TickEvent.ServerTickEvent event) -> {
			if (event.phase == TickEvent.Phase.END) PilotSessions.onServerTick(event.getServer());
		});
		game.addListener((ServerStartingEvent event) -> PilotSessions.onServerStarting(event.getServer()));
		game.addListener((ServerStoppingEvent event) -> PilotSessions.onServerStopping(event.getServer()));
		game.addListener((ServerStoppedEvent event) -> PilotSessions.onServerStopped(event.getServer()));

		// The client half lives in the client source set, which this one can't name.
		if (FMLEnvironment.dist == Dist.CLIENT) {
			try {
				Class.forName("net.blockflight.client.forge.BlockflightForgeClient")
					.getMethod("init", IEventBus.class).invoke(null, modBus);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Couldn't start Blockflight's client side", e);
			}
		}
	}
}
*///?}
