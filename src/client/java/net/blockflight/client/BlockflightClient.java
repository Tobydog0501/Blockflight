package net.blockflight.client;

import net.blockflight.block.entity.AlarmBlockEntity;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.net.ClientNet;
import net.blockflight.client.radar.FinderReading;
import net.blockflight.client.radar.RadarPictures;
import net.blockflight.client.record.Recorder;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.render.Mesh;
import net.blockflight.client.screen.BlastPowerScreen;
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.screen.ServerRulesScreen;
import net.blockflight.client.session.Conditions;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.HitWarning;
import net.blockflight.client.session.ReplayControls;
import net.blockflight.client.session.ScoutFinds;
import net.blockflight.client.session.SignalBlocks;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.client.sound.FinderSound;
import net.blockflight.config.Json;
import net.blockflight.entity.FiberEntity;
import net.blockflight.item.CreativeWarheadItem;
import net.blockflight.item.RadioItem;
import net.blockflight.network.ModPayloads;
import net.blockflight.physics.FrameSpecs;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Client setup shared by both mod loaders. The loader's client entry point (BlockflightFabricClient /
 * BlockflightNeoForgeClient) registers the keys, renderers and HUD, and calls the {@code on...} hooks below.
 */
public final class BlockflightClient {
	private BlockflightClient() {
	}

	/** Config, packet handlers, the DVR and the look for a newer version. Call before {@link Bindings#registerKeys}. */
	public static void init() {
		ClientConfig.load();
		ProfileStore.load();
		Mesh.preload();

		CreativeWarheadItem.openScreen = hand -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				Gfx.setScreen(BlastPowerScreen.forHand(mc.player, hand));
			}
		};

		AlarmBlockEntity.siren = DroneSounds::ring;

		FiberEntity.localPlayerCuts = () -> {
			Minecraft mc = Minecraft.getInstance();
			return mc.player != null && FiberEntity.shears(mc.player) != null;
		};

		// A Replay Mod replay plays back the recorded player's packets too: a recorded flight must not start (or end
		// the viewer's own freecam flight), so session packets are only for live games.
		ClientNet.receive(ModPayloads.SessionStartS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FpvSession.get().onSessionStart(p);
		});
		ClientNet.receive(ModPayloads.SessionEndS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FpvSession.get().onSessionEnd(p);
		});
		ClientNet.receive(ModPayloads.VideoLostS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FpvSession.get().onVideoLost();
		});
		ClientNet.receive(ModPayloads.ServerRulesS2C.TYPE, p -> FpvSession.get().onServerRules(p));
		ClientNet.receive(ModPayloads.ServerRules2S2C.TYPE, p -> FpvSession.get().onServerRules2(p));
		ClientNet.receive(ModPayloads.DroneWearS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FpvSession.get().onWear(p);
		});
		ClientNet.receive(ModPayloads.RulesS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) ServerRulesScreen.onRules(p);
		});
		// Replays fly Freecam only, which has no frame.
		ClientNet.receive(ModPayloads.FrameSpecsS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) onFrameSpecs(p.json());
		});
		ClientNet.receive(ModPayloads.SignalRulesS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) SignalBlocks.setWaterLossPercent(p.waterLossPercent());
		});
		ClientNet.receive(ModPayloads.ConditionsS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) Conditions.onRules(p);
		});
		ClientNet.receive(ModPayloads.FreecamCheckS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FpvSession.get().onFreecamCheck(p);
		});
		// A replay shows the radar as it was recorded.
		ClientNet.receive(ModPayloads.RadarS2C.TYPE, p -> RadarPictures.receive(p));
		ClientNet.receive(ModPayloads.SpotsS2C.TYPE, p -> RadarPictures.receive(p));
		ClientNet.receive(ModPayloads.HandheldRadarS2C.TYPE, p -> RadarPictures.receive(p));
		ClientNet.receive(ModPayloads.ScoutS2C.TYPE, ScoutFinds::receive);
		ClientNet.receive(ModPayloads.PilotS2C.TYPE, p -> RadioItem.pilotsDrones = p.armed());
		ClientNet.receive(ModPayloads.FinderS2C.TYPE, p -> {
			if (!ReplayModCompat.inReplay()) FinderReading.receive(p);
		});

		Recorder.init();
		UpdateNotice.ask();
	}

	/** End of every client tick. */
	public static void onClientTick(Minecraft client) {
		if (!ReplayModCompat.inReplay()) {
			tickMod(client);
			UpdateNotice.tick(client);
		}
		if (client.player != null) {
			for (Json.Broken b : Json.takeBroken()) {
				Gfx.chat(Component.translatable("message.blockflight.broken_file", b.file(), b.why(), b.keptAs()).withStyle(ChatFormatting.YELLOW));
			}
		}
	}

	/** The server's frame hardware. */
	private static void onFrameSpecs(String json) {
		try {
			FrameSpecs.set(FrameSpecs.parse(json));
		} catch (RuntimeException e) {
			net.blockflight.Blockflight.LOGGER.warn("Unreadable frame hardware from the server, flying the defaults", e);
			FrameSpecs.reset();
		}
	}

	/** Left a world or server. */
	public static void onDisconnect() {
		VideoReceiver.get().stop();
		RadarPictures.clear();
		FinderReading.clear();
		RadioItem.pilotsDrones = -1;
		FpvSession.get().onDisconnect();
		// The next server may not send any (no mod, or older than 0.6.1).
		FrameSpecs.reset();
	}

	/** The game is closing. */
	public static void onStopping() {
		Recorder.get().shutdown();
	}

	/** Everything the mod does once per tick. */
	private static void tickMod(Minecraft client) {
		HitWarning.tick();
		FpvSession.get().tick();
		VideoReceiver.get().tick();
		Recorder.get().tick(client);
		DroneSounds.tick();
		FinderReading.tick(ReplayModCompat.inReplay() ? null : client.player);
		FinderSound.update();
		if (ReplayModCompat.inReplay()) {
			ReplayControls.tick();
		} else {
			ReplayControls.reset();
		}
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
	}

	/** Length of a tick, in nanoseconds. */
	private static final long TICK_NANOS = 50_000_000L;
	/** When the next replay tick is due (System.nanoTime), or 0 when no replay is open. */
	private static long nextReplayTick;

	/**
	 * Called every frame, right before the camera is placed. Replay Mod stops game ticks while a replay is paused and
	 * slows them down in slow motion, but the radio, the keys, the DVR and the flight must keep going at full speed:
	 * in a replay the mod ticks on its own 20 Hz real-time clock instead of the game's.
	 */
	public static void onFrame() {
		Minecraft mc = Minecraft.getInstance();
		if (ReplayModCompat.inReplay()) {
			Bindings.pollReplayKeys();
			long now = System.nanoTime();
			if (nextReplayTick == 0 || now - nextReplayTick > 5 * TICK_NANOS) {
				nextReplayTick = now; // first frame, or the game hung: don't catch up
			}
			for (int i = 0; i < 3 && now - nextReplayTick >= 0; i++) {
				tickMod(mc);
				nextReplayTick += TICK_NANOS;
			}
		} else {
			nextReplayTick = 0;
		}
		FpvSession.get().onFrame();
	}
}
