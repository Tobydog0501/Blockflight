package net.blockflight.payload;

import java.util.List;
import net.blockflight.physics.Frame;
import org.jspecify.annotations.Nullable;

/**
 * What a drone may carry. A frame that carries payloads (5", 7", 10") takes either one warhead (a kamikaze) or a
 * payload dropper with up to {@link #MAX_BOMBS} warheads, never both. Warheads count against the frame's weight limit;
 * the dropper itself doesn't. A fiber spool counts too, and goes with either.
 */
public final class Loadout {
	public static final int MAX_BOMBS = 5;
	/** The dropper's release mechanism. Adds weight but doesn't count against the payload limit. */
	public static final double DROPPER_GRAMS = 100;
	/** A spool of fiber with its holder. */
	public static final double SPOOL_GRAMS = 300;

	/** Why a part doesn't fit (translation key suffix). */
	public enum Problem {
		NO_PAYLOAD("no_payload"),
		TOO_HEAVY("too_heavy"),
		HAS_DROPPER("has_dropper"),
		HAS_WARHEAD("has_warhead"),
		DROPPER_FULL("dropper_full");

		public final String key;

		Problem(String key) {
			this.key = "message.blockflight.payload." + key;
		}
	}

	private Loadout() {
	}

	/** Can this warhead be mounted as the drone's kamikaze warhead (replacing the one it has, if any)? */
	public static @Nullable Problem canMount(Frame frame, boolean hasDropper, Warhead warhead, boolean hasSpool) {
		if (!frame.carriesPayload()) return Problem.NO_PAYLOAD;
		if (hasDropper) return Problem.HAS_DROPPER;
		if (warhead.limitGrams() + spool(hasSpool) > frame.maxPayloadGrams() + 1e-6) return Problem.TOO_HEAVY;
		return null;
	}

	/** Can a dropper be fitted? */
	public static @Nullable Problem canFitDropper(Frame frame, boolean hasWarhead) {
		if (!frame.carriesPayload()) return Problem.NO_PAYLOAD;
		if (hasWarhead) return Problem.HAS_WARHEAD;
		return null;
	}

	/** Can one more warhead go into the dropper? */
	public static @Nullable Problem canLoad(Frame frame, List<Warhead> loaded, Warhead warhead, boolean hasSpool) {
		if (!frame.carriesPayload()) return Problem.NO_PAYLOAD;
		if (loaded.size() >= MAX_BOMBS) return Problem.DROPPER_FULL;
		double used = spool(hasSpool);
		for (Warhead w : loaded) used += w.limitGrams();
		if (used + warhead.limitGrams() > frame.maxPayloadGrams() + 1e-6) return Problem.TOO_HEAVY;
		return null;
	}

	/** Can a fiber spool be fitted next to what it carries already? */
	public static @Nullable Problem canFitSpool(Frame frame, @Nullable Warhead warhead, @Nullable List<Warhead> loaded) {
		if (!frame.carriesPayload()) return Problem.NO_PAYLOAD;
		double used = SPOOL_GRAMS + (warhead != null ? warhead.limitGrams() : 0);
		if (loaded != null) for (Warhead w : loaded) used += w.limitGrams();
		return used > frame.maxPayloadGrams() + 1e-6 ? Problem.TOO_HEAVY : null;
	}

	private static double spool(boolean has) {
		return has ? SPOOL_GRAMS : 0;
	}

	/** Everything the drone carries on top of its frame (grams): the warhead, or the dropper and its load, and the fiber spool. */
	public static double payloadGrams(@Nullable Warhead warhead, @Nullable List<Warhead> dropper, boolean hasSpool) {
		double g = spool(hasSpool) + (warhead != null ? warhead.grams() : 0);
		if (dropper != null) {
			g += DROPPER_GRAMS;
			for (Warhead w : dropper) g += w.grams();
		}
		return g;
	}
}
