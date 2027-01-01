package net.blockflight.audio;

/** Takes high tones off a sound, as OpenAL's low-pass filter does for the player: a shelf whose middle is at {@link Outdoors#TREBLE_HZ}. */
final class Treble {
	private double b0 = 1;
	private double b1;
	private double b2;
	private double a1;
	private double a2;
	private double x1;
	private double x2;
	private double y1;
	private double y2;
	private double set = 1;

	/** What's left of them, 0..1. */
	void set(double treble, double rate) {
		double g = Math.max(0.001, Math.min(1, treble));
		if (g == set) return;
		set = g;
		double w = 2 * Math.PI * Outdoors.TREBLE_HZ / rate;
		double cos = Math.cos(w);
		double slope = 2 * Math.sqrt(g) * Math.sin(w) / 2 * Math.sqrt(2);
		double a0 = g + 1 - (g - 1) * cos + slope;
		b0 = g * (g + 1 + (g - 1) * cos + slope) / a0;
		b1 = -2 * g * (g - 1 + (g + 1) * cos) / a0;
		b2 = g * (g + 1 + (g - 1) * cos - slope) / a0;
		a1 = 2 * (g - 1 - (g + 1) * cos) / a0;
		a2 = (g + 1 - (g - 1) * cos - slope) / a0;
	}

	float next(float x) {
		double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
		x2 = x1;
		x1 = x;
		y2 = y1;
		y1 = y;
		return (float) y;
	}
}
