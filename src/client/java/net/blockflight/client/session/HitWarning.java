package net.blockflight.client.session;

import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Somebody hurts the pilot's body while the pilot looks through the goggles: the edge of the picture turns red for a moment, more so the more it hurt. The hearts
 * and everything else that would tell them can't be seen from there.
 */
public final class HitWarning {
	private static final double SECONDS = 0.6;
	/** What a hit of half a heart looks like, and one of five hearts or more (0..1). */
	private static final double WEAKEST = 0.45;
	private static final float WORST = 10;

	private static @Nullable LocalPlayer body;
	private static float health;
	private static float absorption;
	private static long hitNanos;
	private static double strength;

	private HitWarning() {
	}

	/** Every client tick: whether the body has lost health since the last one. */
	public static void tick() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || ReplayModCompat.inReplay()) {
			body = null;
			return;
		}
		float now = player.getHealth();
		float extra = player.getAbsorptionAmount();
		if (player == body) {
			// Golden hearts also go when their time is up, which doesn't hurt.
			float lost = Math.max(0, health - now) + (player.hurtTime > 0 ? Math.max(0, absorption - extra) : 0);
			if (lost > 0 && ClientConfig.get().hitWarning && FpvSession.lookingThroughGoggles()) hit(lost);
		}
		body = player;
		health = now;
		absorption = extra;
	}

	private static void hit(float lost) {
		double fresh = WEAKEST + (1 - WEAKEST) * Math.min(1, lost / WORST);
		strength = Math.max(fresh, strength());
		hitNanos = System.nanoTime();
	}

	/** How red the edge is now, 0..1. */
	public static double strength() {
		double left = 1 - (System.nanoTime() - hitNanos) / 1e9 / SECONDS;
		return left <= 0 || left > 1 || !FpvSession.lookingThroughGoggles() ? 0 : strength * Math.sqrt(left);
	}
}
