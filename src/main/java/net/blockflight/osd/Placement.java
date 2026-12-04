package net.blockflight.osd;

/** Where an OSD element sits and whether it is shown. */
public final class Placement {
	public boolean enabled;
	/** Normalized anchor x, 0..1. */
	public double x;
	/** Normalized top y, 0..1. */
	public double y;

	public Placement() {
	}

	public Placement(boolean enabled, double x, double y) {
		this.enabled = enabled;
		this.x = x;
		this.y = y;
	}

	public Placement copy() {
		return new Placement(enabled, x, y);
	}

	Placement clamp() {
		x = OsdConfig.clamp(Double.isFinite(x) ? x : 0.5, 0, 1);
		y = OsdConfig.clamp(Double.isFinite(y) ? y : 0.5, 0, 1);
		return this;
	}
}
