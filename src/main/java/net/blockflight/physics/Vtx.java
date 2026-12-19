package net.blockflight.physics;

import org.jspecify.annotations.Nullable;

/**
 * Video transmitters, worst to best. Every frame comes with one ({@link FrameSpec#vtx}, server-editable); the 1 W and
 * 1.3 GHz ones are also parts you can fit to upgrade it. A stronger VTX loses less signal to the blocks between the
 * pilot and the drone (lower frequencies get through walls far better) and holds a clean picture closer to the edge of
 * range, but draws more from the pack while armed.
 *
 * <p>The signal model: each solid block sampled on the pilot → drone line (one sample per 0.75 blocks) costs
 * {@link #LOSS_PER_SAMPLE} × {@link #wallLoss}, up to {@link #wallCap}; on top of that the signal fades out from
 * {@link #fadeStart} of the range to the range limit. The client's "signal loss" setting scales the sum.
 */
public enum Vtx {
	/** A micro VTX (3" default). */
	MW25("25mw", "25 mW", 1.5, 0.8, 0.60, 0),
	/** The usual 5.8 GHz VTX (5" default): the signal model from before 0.7.0. */
	MW400("400mw", "400 mW", 1.0, 0.6, 0.75, 0),
	/** A 1 W 5.8 GHz VTX (7" and 10" default; also a part). */
	W1("1w", "1 W", 0.6, 0.45, 0.85, 7),
	/** A 1.3 GHz long-range VTX (a part): goes through buildings. */
	GHZ1_3("1g3", "1.3 GHz", 0.25, 0.3, 0.90, 13);

	/** What one solid block sample on the line costs the 400 mW VTX. */
	public static final double LOSS_PER_SAMPLE = 0.035;

	/** Saved and synced as this. */
	public final String id;
	/** "1.3 GHz", for tooltips and screens. */
	public final String label;
	/** Wall loss relative to the 400 mW VTX. */
	public final double wallLoss;
	/** The most the blocks in the way can take off the signal (0..1). */
	public final double wallCap;
	/** Fraction of the range where the signal starts fading out. */
	public final double fadeStart;
	/** Power drawn from the pack while armed, on top of the flight controller and a stock VTX (watts). */
	public final double extraWatts;

	Vtx(String id, String label, double wallLoss, double wallCap, double fadeStart, double extraWatts) {
		this.id = id;
		this.label = label;
		this.wallLoss = wallLoss;
		this.wallCap = wallCap;
		this.fadeStart = fadeStart;
		this.extraWatts = extraWatts;
	}

	/** Signal lost to {@code solidSamples} solid blocks sampled on the line (0..{@link #wallCap}). */
	public double obstructionLoss(int solidSamples) {
		return Math.min(wallCap, Math.max(0, solidSamples) * LOSS_PER_SAMPLE * wallLoss);
	}

	/** Signal lost to distance: 0 until {@link #fadeStart} of the range, 1 at the range limit (smooth). */
	public double edgeLoss(double distance, double range) {
		double e0 = range * fadeStart;
		double t = range <= e0 ? (distance >= range ? 1 : 0) : Math.max(0, Math.min(1, (distance - e0) / (range - e0)));
		return t * t * (3 - 2 * t);
	}

	/** Whether this one gets a better picture than {@code other}. */
	public boolean betterThan(Vtx other) {
		return ordinal() > other.ordinal();
	}

	/** The VTX with this id, or {@code fallback}. */
	public static @Nullable Vtx byId(@Nullable String id, @Nullable Vtx fallback) {
		for (Vtx v : values()) {
			if (v.id.equals(id)) return v;
		}
		return fallback;
	}

	/** The VTX with this ordinal, or null (none fitted). */
	public static @Nullable Vtx byOrdinal(int ordinal) {
		Vtx[] all = values();
		return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
	}
}
