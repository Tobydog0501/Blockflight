package net.blockflight.client.record;

/** The game renderer, which draws the extra pictures of a recording ({@code GameRendererMixin}). */
public interface WorldDrawer {
	/**
	 * Draws the world once, complete but without hand, HUD and screen effects, into the picture that the screen is about to be drawn in. The camera asks
	 * {@link ExtraViews} where it has to be.
	 *
	 * @param finished called when the picture is there, and before anything else is drawn
	 */
	void blockflight$drawWorld(Runnable finished);

	/** The picture broke off in the middle. Nothing of it may be left behind for the screen, which is drawn next. */
	void blockflight$brokeOff();
}
