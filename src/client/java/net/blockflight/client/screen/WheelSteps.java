package net.blockflight.client.screen;

/** Turns what a mouse wheel or a touchpad reports into whole steps, rows of a list or pixels: a wheel sends 1 for a notch, a touchpad many small parts of that. */
final class WheelSteps {
	private double rest;

	int whole(double scrolled) {
		if (scrolled * rest < 0) rest = 0; // the other way now
		rest += scrolled;
		int steps = (int) rest;
		rest -= steps;
		return steps;
	}
}
