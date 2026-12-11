package net.blockflight.fabric;

//? if fabric {
import net.blockflight.Blockflight;
import net.blockflight.registry.ModItems;
import net.blockflight.server.PilotSessions;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
//?} else {
/*import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
*///?}

/** Fabric entry point (fabric.mod.json "main"). */
public class BlockflightFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		Blockflight.registerContent();
		Blockflight.init();

		//? if >=26.1 {
		CreativeModeTabEvents.modifyOutputEvent(ModItems.CREATIVE_TAB).register(output -> ModItems.creativeTabItems(output::accept));
		//?} else {
		/*ItemGroupEvents.modifyEntriesEvent(ModItems.CREATIVE_TAB).register(output -> ModItems.creativeTabItems(output::accept));
		*///?}

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> PilotSessions.onJoin(handler.player));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PilotSessions.onDisconnect(handler.player));
		ServerTickEvents.END_SERVER_TICK.register(PilotSessions::onServerTick);
		ServerLifecycleEvents.SERVER_STOPPING.register(PilotSessions::onServerStopping);
		ServerLifecycleEvents.SERVER_STOPPED.register(PilotSessions::onServerStopped);
	}
}
//?}
