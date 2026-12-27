package net.blockflight.client;

import java.io.IOException;
import net.blockflight.Blockflight;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.UpdateScreen;
import net.blockflight.platform.Platform;
import net.blockflight.update.Release;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.jspecify.annotations.Nullable;

/**
 * Tells the player that a newer version of the mod is out: asks GitHub once when the game starts, in the background, and opens {@link UpdateScreen} the first
 * time the title screen is there.
 */
public final class UpdateNotice {
	/** A newer version that the player hasn't been told about since the start. */
	private static volatile @Nullable Release news;

	private UpdateNotice() {
	}

	/** Asks GitHub, unless the player doesn't want that. The game doesn't wait for the answer. */
	static void ask() {
		if (!ClientConfig.get().updateNotice) return;
		Thread t = new Thread(() -> {
			try {
				String running = Platform.modVersion();
				Release newest = Release.newerThan(running);
				if (newest != null) {
					Blockflight.LOGGER.info("Blockflight {} is out, this is {}: {}", newest.version(), running, newest.jar());
					tell(newest);
				}
			} catch (IOException | InterruptedException | RuntimeException e) {
				Blockflight.LOGGER.info("Could not look for a newer version of Blockflight: {}", e.toString());
			}
		}, "Blockflight update check");
		t.setDaemon(true);
		t.start();
	}

	/** This version is out: the player hears of it at the title screen. */
	public static void tell(Release newest) {
		news = newest;
	}

	/** Every tick, but not in a replay. */
	static void tick(Minecraft mc) {
		Release newest = news;
		if (newest == null || !(Gfx.screen() instanceof TitleScreen title)) return;
		//? if <1.20.2 {
		/*// Here, the title screen is there before the game has loaded.
		if (mc.getOverlay() != null) return;
		*///?}
		news = null;
		ClientConfig config = ClientConfig.get();
		if (config.updateNotice && Release.compare(newest.version(), config.skippedUpdate) > 0) {
			Gfx.setScreen(new UpdateScreen(title, newest));
		}
	}
}
