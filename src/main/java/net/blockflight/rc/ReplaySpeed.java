package net.blockflight.rc;

/**
 * Replay speed from a pot (e.g. S1 on a RadioMaster Pocket), in the steps of Replay Mod's speed slider: 0..8 are
 * 0.1x..0.9x, 9 is 1x, 10..36 are 1.25x..7.75x. The pot's center is 1x; the lower half slows down to 0.1x, the upper
 * half speeds up to 7.75x.
 */
public final class ReplaySpeed {
	/** Replay Mod's slider has 37 steps. */
	public static final int MAX_STEP = 36;
	/** The 1x step. */
	public static final int NORMAL_STEP = 9;
	/** Half-width of the 1x zone around the pot's center (0..1 travel), so a pot without a detent can find it. */
	static final double CENTER_ZONE = 0.03;

	private ReplaySpeed() {
	}

	/** Slider step for a pot position 0..1 (bottom..top). */
	public static int step(double pot) {
		if (!Double.isFinite(pot)) {
			return NORMAL_STEP;
		}
		pot = Math.max(0, Math.min(1, pot));
		double low = 0.5 - CENTER_ZONE;
		double high = 0.5 + CENTER_ZONE;
		if (pot < low) {
			return (int) Math.round(pot / low * NORMAL_STEP);
		}
		if (pot > high) {
			return NORMAL_STEP + (int) Math.round((pot - high) / (1 - high) * (MAX_STEP - NORMAL_STEP));
		}
		return NORMAL_STEP;
	}

	/** The speed of a slider step, as Replay Mod computes it (GuiReplayOverlay.getSpeedSliderValue). */
	public static double speed(int step) {
		int v = step + 1;
		return v <= 9 ? v / 10.0 : 1 + 0.25 * (v - 10);
	}

	/** "0.5x", "1x", "7.75x". */
	public static String label(int step) {
		double s = speed(step);
		String text = s == Math.rint(s) ? Integer.toString((int) s) : Double.toString(s);
		return text + "x";
	}
}
