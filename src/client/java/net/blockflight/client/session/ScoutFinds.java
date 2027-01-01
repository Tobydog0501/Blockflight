package net.blockflight.client.session;

import java.util.List;
import net.blockflight.network.ModPayloads.ScoutS2C;
import net.minecraft.client.Minecraft;

/** The enemies that the drone we fly has marked with its Scout Component, as the server last said. */
public final class ScoutFinds {
	/** It says so four times a second while there are any. */
	private static final int LOST_TICKS = 15;
	/** Somebody who was there when the server last looked (ticks). */
	private static final int NOW = 2;

	private static List<ScoutS2C.Find> finds = List.of();
	private static long received;

	private ScoutFinds() {
	}

	public static void receive(ScoutS2C p) {
		finds = p.finds();
		received = time();
	}

	/** All that are marked now. */
	public static List<ScoutS2C.Find> marked() {
		return Math.abs(time() - received) > LOST_TICKS ? List.of() : finds;
	}

	/** Whether it sees them right now; else it's where they were. */
	public static boolean seen(ScoutS2C.Find find) {
		return find.ago() <= NOW;
	}

	static void clear() {
		finds = List.of();
	}

	private static long time() {
		var level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}
}
