package net.blockflight.client.session;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.network.ModPayloads.ConditionsS2C;
import org.jspecify.annotations.Nullable;

/**
 * What the air and the video link are like: how much signal distance and blocks take, how much snow there is, the wind, and whether everything is fully bright. Those
 * are settings in the K menu. On a server with fair play on, real drones don't go by them but by the server, so that everybody flies (and watches) under the
 * same conditions. A Freecam always goes by the settings: it's a camera on the player's own computer.
 */
public final class Conditions {
	/** Everything as it really is, with the server's wind. */
	private record Fair(ClientConfig.WindSettings wind) {
	}

	private static @Nullable Fair fair;

	private Conditions() {
	}

	/** The server's rule has arrived. */
	public static void onRules(ConditionsS2C p) {
		if (!p.fairPlay()) {
			fair = null;
			return;
		}
		ClientConfig.WindSettings wind = new ClientConfig.WindSettings(); // its defaults: gusts, and more of it in bad weather
		wind.enabled = p.windPercent() > 0;
		wind.strength = Math.max(0, Math.min(200, p.windPercent())) / 100.0;
		fair = new Fair(wind);
	}

	/** Left the server. The next one may not have such a rule (no mod, or older than 0.10.0). */
	public static void reset() {
		fair = null;
	}

	/** Whether real drones go by the server's conditions here, not by the player's settings. */
	public static boolean fairPlay() {
		return fair != null;
	}

	/** Whether this kind of drone does. */
	private static boolean fair(FpvSession.Kind kind) {
		return kind == FpvSession.Kind.ENTITY && fair != null;
	}

	/** How strongly distance and blocks weaken the link, 0..1. */
	static double signalLoss(FpvSession.Kind kind) {
		// Freecam is a camera, not a radio link: no static from distance or blocks; only the range limit applies.
		return kind == FpvSession.Kind.FREECAM ? 0 : fair(kind) ? 1 : ClientConfig.get().signalLoss;
	}

	/** Whether blocks do at all. */
	static boolean blocksWeakenSignal(FpvSession.Kind kind) {
		return fair(kind) || ClientConfig.get().signalObstruction;
	}

	/** How much of the snow on the picture is drawn, 0..1. */
	public static double staticStrength(FpvSession.Kind kind) {
		return fair(kind) ? 1 : OsdStore.get().staticStrength;
	}

	static ClientConfig.WindSettings wind(FpvSession.Kind kind) {
		Fair f = fair;
		return f != null && kind == FpvSession.Kind.ENTITY ? f.wind : ClientConfig.get().wind;
	}

	/** Whether the pilot sees everything fully lit (vision "Full bright"). */
	static boolean fullBright(FpvSession.Kind kind) {
		return !fair(kind) && ClientConfig.get().vision == ClientConfig.Vision.FULL_BRIGHT;
	}
}
