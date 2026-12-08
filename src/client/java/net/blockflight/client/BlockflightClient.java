package net.blockflight.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
*///?}
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.blockflight.Blockflight;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.render.DroneModel;
import net.blockflight.client.render.DroneRenderer;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.render.OsdRenderer;
import net.blockflight.client.screen.BlastPowerScreen;
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.screen.ServerRulesScreen;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.item.CreativeKamikazeDroneItem;
import net.blockflight.network.ModPayloads;
import net.blockflight.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class BlockflightClient implements ClientModInitializer {
	/** Vanilla HUD parts hidden while looking through the goggles (chat, titles and action bar stay). */
	private static final Identifier[] HIDDEN_IN_FPV = {
		VanillaHudElements.MISC_OVERLAYS, VanillaHudElements.CROSSHAIR, VanillaHudElements.SPECTATOR_MENU,
		VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
		VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
		//? if >=26.1 {
		VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP,
		VanillaHudElements.MOB_EFFECTS, VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD,
		//?} else {
		/*VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP,
		VanillaHudElements.STATUS_EFFECTS, VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD,
		*///?}
	};

	@Override
	public void onInitializeClient() {
		ClientConfig.load();
		ProfileStore.load();
		Bindings.registerKeys();

		//? if >=26.1 {
		ModelLayerRegistry.registerModelLayer(DroneModel.LAYER, DroneModel::createLayer);
		//?} else {
		/*EntityModelLayerRegistry.registerModelLayer(DroneModel.LAYER, DroneModel::createLayer);
		*///?}
		EntityRendererRegistry.register(ModEntities.DRONE, DroneRenderer::new);
		EntityRendererRegistry.register(ModEntities.KAMIKAZE_DRONE, DroneRenderer::new);
		EntityRendererRegistry.register(ModEntities.CREATIVE_KAMIKAZE_DRONE, DroneRenderer::new);
		CreativeKamikazeDroneItem.openBlastPowerScreen = hand -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				Gfx.setScreen(BlastPowerScreen.forHand(mc.player, hand));
			}
		};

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

		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.SessionStartS2C.TYPE, (p, ctx) -> FpvSession.get().onSessionStart(p));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.SessionEndS2C.TYPE, (p, ctx) -> FpvSession.get().onSessionEnd(p));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.ServerRulesS2C.TYPE, (p, ctx) -> FpvSession.get().onServerRules(p));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.ServerRules2S2C.TYPE, (p, ctx) -> FpvSession.get().onServerRules2(p));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.DroneWearS2C.TYPE, (p, ctx) -> FpvSession.get().onWearStart(p));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.RulesS2C.TYPE, (p, ctx) -> ServerRulesScreen.onRules(p));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			VideoReceiver.get().stop();
			FpvSession.get().onDisconnect();
		});

		Recorder.init();
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Recorder.get().shutdown());

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			FpvSession.get().tick();
			VideoReceiver.get().tick();
			Recorder.get().tick(client);
			DroneSounds.tick();
			while (Bindings.openMenu.consumeClick()) {
				//? if >=26.1 {
				if (client.gui.screen() == null) {
					client.gui.setScreen(new FpvMenuScreen(null));
				//?} else {
				/*if (client.screen == null) {
					client.setScreen(new FpvMenuScreen(null));
				*///?}
				}
			}
		});
	}
}
