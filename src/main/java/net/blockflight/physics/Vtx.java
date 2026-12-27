package net.blockflight.physics;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Video transmitters, worst to best. Every frame comes with one ({@link FrameSpec#vtx}, server-editable); the 1 W and
 * 1.3 GHz ones are also parts you can fit to upgrade it. A stronger VTX loses less signal to the blocks between the
 * pilot and the drone and to bending around them (lower frequencies get through walls and diffract far better), and
 * holds a clean picture closer to the edge of range, but draws more from the pack while armed.
 *
 * <p>The signal model ({@link SignalPaths}): each block on the way costs its material's loss per block of path
 * ({@link RfMaterial}) times {@link #wallLoss}, except metal, which costs every VTX the same; a path that bends around
 * an obstacle costs {@link #bendLoss}. There is no cap: a sealed metal box, deep water or a deep cave takes the whole
 * picture. On top of that the signal fades out from {@link #fadeStart} of the range to the range limit. The client's
 * "signal loss" setting scales the sum.
 */
public enum Vtx {
	/** A micro VTX (3" default). */
	MW25("25mw", "25 mW", 1.5, 0.60, 0),
	/** The usual 5.8 GHz VTX (5" default): what the other VTXs and the material losses are measured against. */
	MW400("400mw", "400 mW", 1.0, 0.75, 0),
	/** A 1 W 5.8 GHz VTX (7" and 10" default; also a part). */
	W1("1w", "1 W", 0.6, 0.85, 7),
	/** A 1.3 GHz long-range VTX (a part): goes through buildings. */
	GHZ1_3("1g3", "1.3 GHz", 0.25, 0.90, 13),
	/**
	 * Not a transmitter: a spool of glass fiber (a part) that unwinds behind the drone and carries the video and the pilot's commands. Nothing on the way weakens
	 * it, nothing jams it and nobody else sees the picture, until it's used up (DroneEntity).
	 */
	FIBER("fiber", "fiber", 0, 1, 0);

	/** What bending 90 degrees around an obstacle costs the 400 mW VTX (in proportion to the angle). */
	public static final double BEND_LOSS_PER_RIGHT_ANGLE = 0.4;

	/** Saved and synced as this. */
	public final String id;
	/** "1.3 GHz", for tooltips and screens. */
	public final String label;
	/** Loss to non-metal blocks and to bends, relative to the 400 mW VTX. */
	public final double wallLoss;
	/** Fraction of the range where the signal starts fading out. */
	public final double fadeStart;
	/** Power drawn from the pack while armed, on top of the flight controller and a stock VTX (watts). */
	public final double extraWatts;

	Vtx(String id, String label, double wallLoss, double fadeStart, double extraWatts) {
		this.id = id;
		this.label = label;
		this.wallLoss = wallLoss;
		this.fadeStart = fadeStart;
		this.extraWatts = extraWatts;
	}

	/**
	 * Signal lost per block of path through a block whose non-metal part costs the 400 mW VTX {@code dielectric} and
	 * whose metal part costs {@code conductor} (see {@link RfMaterial}).
	 */
	public double blockLoss(double dielectric, double conductor) {
		return this == FIBER ? 0 : dielectric * wallLoss + conductor;
	}

	/** Signal lost to bending {@code radians} around an obstacle (0 for a straight line). */
	public double bendLoss(double radians) {
		return BEND_LOSS_PER_RIGHT_ANGLE * wallLoss * Math.max(0, radians) / (Math.PI / 2);
	}

	/** Signal lost to distance: 0 until {@link #fadeStart} of the range, 1 at the range limit (smooth). */
	public double edgeLoss(double distance, double range) {
		double e0 = range * fadeStart;
		double t = range <= e0 ? (distance >= range ? 1 : 0) : Math.max(0, Math.min(1, (distance - e0) / (range - e0)));
		return t * t * (3 - 2 * t);
	}

	/** The ones that transmit by radio, which a frame can come with. */
	public static List<Vtx> radios() {
		return List.of(MW25, MW400, W1, GHZ1_3);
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
