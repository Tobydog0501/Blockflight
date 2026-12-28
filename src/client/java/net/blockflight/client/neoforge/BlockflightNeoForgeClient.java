package net.blockflight.client.neoforge;

//? if neoforge {
/*import java.util.Set;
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
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.session.FpvSession;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//? if >=1.21.11 {
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
//?}
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
//? if <1.21.11 {
/^import net.blockflight.registry.ModItems;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
^///?}
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/^* NeoForge client entry point. ^/
@Mod(value = Blockflight.MOD_ID, dist = Dist.CLIENT)
public class BlockflightNeoForgeClient {
	/^* Vanilla HUD parts hidden while looking through the goggles (chat, titles and action bar stay). ^/
	private static final Set<Identifier> HIDDEN_IN_FPV = Set.of(
		VanillaGuiLayers.CAMERA_OVERLAYS, VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR,
		VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.AIR_LEVEL,
		VanillaGuiLayers.VEHICLE_HEALTH,
		//? if >=1.21.11 {
		VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND, VanillaGuiLayers.CONTEXTUAL_INFO_BAR,
		//?} else {
		/^VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.EXPERIENCE_BAR,
		^///?}
		VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.SELECTED_ITEM_NAME, VanillaGuiLayers.SPECTATOR_TOOLTIP,
		VanillaGuiLayers.EFFECTS, VanillaGuiLayers.BOSS_OVERLAY, VanillaGuiLayers.SCOREBOARD_SIDEBAR);

	public BlockflightNeoForgeClient(IEventBus modBus, ModContainer container) {
		BlockflightClient.init();

		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			//? if >=1.21.11 {
			event.registerCategory(Bindings.CATEGORY);
			//?}
			Bindings.registerKeys(key -> {
				event.register(key);
				return key;
			});
		});
		//? if >=1.21.11 {
		modBus.addListener(RegisterSpecialModelRendererEvent.class, event -> event.register(MeshItems.ID, MeshItems.Unbaked.CODEC));
		//?} else {
		/^modBus.addListener(RegisterClientExtensionsEvent.class, event -> event.registerItem(new IClientItemExtensions() {
			private MeshItems.@org.jspecify.annotations.Nullable Renderer renderer;

			@Override
			public MeshItems.Renderer getCustomRenderer() {
				if (renderer == null) renderer = new MeshItems.Renderer();
				return renderer;
			}
		}, ModItems.withModels()));
		modBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class, event -> event.enqueueWork(MeshItems::registerProperties));
		^///?}
		modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
			event.registerEntityRenderer(ModEntities.DRONE, DroneRenderer::new);
			ModEntities.OLD_NAMES.forEach(type -> event.registerEntityRenderer(type, DroneRenderer::new));
			event.registerEntityRenderer(ModEntities.DROPPED_WARHEAD, WarheadRenderer::new);
			event.registerEntityRenderer(ModEntities.FIBER, FiberRenderer::new);
			event.registerBlockEntityRenderer(ModBlockEntities.RADAR, RadarRenderer::new);
			event.registerBlockEntityRenderer(ModBlockEntities.RADAR_SCREEN, RadarScreenRenderer::new);
			event.registerBlockEntityRenderer(ModBlockEntities.ALARM, AlarmRenderer::new);
		});

		// The Mods list's Config button opens the Blockflight menu (the one on K).
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new FpvMenuScreen(parent));

		IEventBus game = NeoForge.EVENT_BUS;
		OsdRenderer osd = new OsdRenderer();
		RadarHud radar = new RadarHud();
		// Drawn after all of the HUD, like Fabric's addLast.
		game.addListener(EventPriority.LOWEST, false, RenderGuiEvent.Post.class,
			//? if >=26.1 {
			event -> {
				radar.extractRenderState(event.getGuiGraphics(), event.getPartialTick());
				osd.extractRenderState(event.getGuiGraphics(), event.getPartialTick());
			});
			//?} else {
			/^event -> {
				radar.render(event.getGuiGraphics(), event.getPartialTick());
				osd.render(event.getGuiGraphics(), event.getPartialTick());
			});
			^///?}
		game.addListener(RenderGuiLayerEvent.Pre.class, event -> {
			if (HIDDEN_IN_FPV.contains(event.getName()) && FpvSession.lookingThroughGoggles()) {
				event.setCanceled(true);
			}
		});
		game.addListener(ClientTickEvent.Post.class, event -> BlockflightClient.onClientTick(Minecraft.getInstance()));
		game.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> BlockflightClient.onDisconnect());
		game.addListener(GameShuttingDownEvent.class, event -> BlockflightClient.onStopping());
	}
}
*///?}
