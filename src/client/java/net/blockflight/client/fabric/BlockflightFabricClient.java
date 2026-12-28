package net.blockflight.client.fabric;

//? if fabric {
import net.blockflight.Blockflight;
import net.blockflight.client.BlockflightClient;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.radar.AlarmRenderer;
import net.blockflight.client.radar.RadarHud;
import net.blockflight.client.radar.RadarRenderer;
import net.blockflight.client.radar.RadarScreenRenderer;
import net.blockflight.client.render.DroneRenderer;
import net.blockflight.client.render.FiberRenderer;
import net.blockflight.client.render.MeshItems;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.client.render.WarheadRenderer;
import net.blockflight.client.session.FpvSession;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
*///?}

/** Fabric client entry point (fabric.mod.json "client"). */
public class BlockflightFabricClient implements ClientModInitializer {
	/** Vanilla HUD parts hidden while looking through the goggles (chat, titles and action bar stay). */
	//? if >=26.1 {
	private static final Identifier[] HIDDEN_IN_FPV = {
		VanillaHudElements.MISC_OVERLAYS, VanillaHudElements.CROSSHAIR, VanillaHudElements.SPECTATOR_MENU,
		VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
		VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
		VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP,
		VanillaHudElements.MOB_EFFECTS, VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD,
	};
	//?} else {
	/*private static final Identifier[] HIDDEN_IN_FPV = {
		VanillaHudElements.MISC_OVERLAYS, VanillaHudElements.CROSSHAIR, VanillaHudElements.SPECTATOR_MENU,
		VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
		VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
		VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP,
		VanillaHudElements.STATUS_EFFECTS, VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD,
	};
	*///?}

	@Override
	public void onInitializeClient() {
		BlockflightClient.init();
		//? if >=26.1 {
		Bindings.registerKeys(KeyMappingHelper::registerKeyMapping);
		//?} else {
		/*Bindings.registerKeys(KeyBindingHelper::registerKeyBinding);
		*///?}
		SpecialModelRenderers.ID_MAPPER.put(MeshItems.ID, MeshItems.Unbaked.CODEC);
		EntityRendererRegistry.register(ModEntities.DRONE, DroneRenderer::new);
		ModEntities.OLD_NAMES.forEach(type -> EntityRendererRegistry.register(type, DroneRenderer::new));
		EntityRendererRegistry.register(ModEntities.DROPPED_WARHEAD, WarheadRenderer::new);
		EntityRendererRegistry.register(ModEntities.FIBER, FiberRenderer::new);
		BlockEntityRenderers.register(ModBlockEntities.RADAR, RadarRenderer::new);
		BlockEntityRenderers.register(ModBlockEntities.RADAR_SCREEN, RadarScreenRenderer::new);
		BlockEntityRenderers.register(ModBlockEntities.ALARM, AlarmRenderer::new);

		//? if <26.1 {
		/*// Its texture has holes. (Newer versions see that themselves, and NeoForge and Forge read it in the model.)
		net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap.putBlock(net.blockflight.registry.ModBlocks.DRONE_NET,
			net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);
		*///?}

		HudElementRegistry.addLast(Blockflight.id("radar"), new RadarHud());
		HudElementRegistry.addLast(Blockflight.id("osd"), new OsdRenderer());
		for (Identifier id : HIDDEN_IN_FPV) {
			HudElementRegistry.replaceElement(id, original -> (HudElement) (graphics, delta) -> {
				if (!FpvSession.lookingThroughGoggles()) {
					//? if >=26.1 {
					original.extractRenderState(graphics, delta);
					//?} else {
					/*original.render(graphics, delta);
					*///?}
				}
			});
		}

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> BlockflightClient.onDisconnect());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BlockflightClient.onStopping());
		ClientTickEvents.END_CLIENT_TICK.register(BlockflightClient::onClientTick);
	}
}
//?}
