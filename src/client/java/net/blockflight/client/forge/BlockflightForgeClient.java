package net.blockflight.client.forge;

//? if forge {
/*import java.util.Set;
import net.blockflight.client.BlockflightClient;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.radar.RadarHud;
import net.blockflight.client.radar.RadarRenderer;
import net.blockflight.client.radar.RadarScreenRenderer;
import net.blockflight.client.render.DroneModel;
import net.blockflight.client.render.DroneRenderer;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;

/^* Forge (1.20.1) client entry point, called by BlockflightForge on the client. ^/
public final class BlockflightForgeClient {
	/^* Vanilla HUD parts hidden while looking through the goggles (chat, titles and action bar stay). ^/
	private static final Set<Identifier> HIDDEN_IN_FPV = Set.of(
		VanillaGuiOverlay.VIGNETTE.id(), VanillaGuiOverlay.SPYGLASS.id(), VanillaGuiOverlay.HELMET.id(),
		VanillaGuiOverlay.FROSTBITE.id(), VanillaGuiOverlay.PORTAL.id(), VanillaGuiOverlay.CROSSHAIR.id(),
		VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
		VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(),
		VanillaGuiOverlay.JUMP_BAR.id(), VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.ITEM_NAME.id(),
		VanillaGuiOverlay.POTION_ICONS.id(), VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), VanillaGuiOverlay.SCOREBOARD.id());

	private BlockflightForgeClient() {
	}

	public static void init(IEventBus modBus) {
		BlockflightClient.init();

		modBus.addListener((RegisterKeyMappingsEvent event) -> Bindings.registerKeys(key -> {
			event.register(key);
			return key;
		}));
		modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
			event.registerLayerDefinition(DroneModel.LAYER, DroneModel::createLayer));
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(ModEntities.DRONE, DroneRenderer::new);
			event.registerEntityRenderer(ModEntities.KAMIKAZE_DRONE, DroneRenderer::new);
			event.registerEntityRenderer(ModEntities.CREATIVE_KAMIKAZE_DRONE, DroneRenderer::new);
			event.registerEntityRenderer(ModEntities.DROPPED_WARHEAD, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
			event.registerBlockEntityRenderer(ModBlockEntities.RADAR, RadarRenderer::new);
			event.registerBlockEntityRenderer(ModBlockEntities.RADAR_SCREEN, RadarScreenRenderer::new);
		});

		// The Mods list's Config button opens the Blockflight menu (the one on K).
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
			() -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new FpvMenuScreen(parent)));

		IEventBus game = MinecraftForge.EVENT_BUS;
		OsdRenderer osd = new OsdRenderer();
		RadarHud radar = new RadarHud();
		// Drawn after all of the HUD, like Fabric's addLast.
		game.addListener(EventPriority.LOWEST, false, RenderGuiEvent.Post.class,
			event -> {
				radar.render(event.getGuiGraphics(), event.getPartialTick());
				osd.render(event.getGuiGraphics(), event.getPartialTick());
			});
		game.addListener((RenderGuiOverlayEvent.Pre event) -> {
			if (HIDDEN_IN_FPV.contains(event.getOverlay().id()) && FpvSession.lookingThroughGoggles()) {
				event.setCanceled(true);
			}
		});
		game.addListener((ViewportEvent.ComputeCameraAngles event) -> {
			if (FpvCamera.viewRoll != 0) event.setRoll(FpvCamera.viewRoll);
		});
		game.addListener((TickEvent.ClientTickEvent event) -> {
			if (event.phase == TickEvent.Phase.END) BlockflightClient.onClientTick(Minecraft.getInstance());
		});
		game.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> BlockflightClient.onDisconnect());
		game.addListener((GameShuttingDownEvent event) -> BlockflightClient.onStopping());
	}
}
*///?}
