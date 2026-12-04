package net.blockflight.rc;

/**
 * On/off state of one action, fed by a radio binding and a key that can each work in {@link SwitchMode#HOLD}
 * or {@link SwitchMode#TOGGLE} mode. Both inputs share one toggle, so either can switch it off again.
 */
public final class SwitchLatch {
	private boolean toggled;

	/**
	 * Advances one tick and returns whether the action is on.
	 *
	 * @param radioActive   the radio binding is in its ON position right now
	 * @param radioRising   the radio binding entered its ON position this tick
	 * @param keyPressed    the key was pressed this tick
	 * @param keyDown       the key is held right now
	 * @param acceptToggles whether presses may flip the toggle (false while a screen is open)
	 */
	public boolean update(boolean radioActive, boolean radioRising, SwitchMode radioMode,
		boolean keyPressed, boolean keyDown, SwitchMode keyMode, boolean acceptToggles) {
		if (acceptToggles) {
			if (radioMode == SwitchMode.TOGGLE && radioRising) toggled = !toggled;
			if (keyMode == SwitchMode.TOGGLE && keyPressed) toggled = !toggled;
		}
		return toggled
			|| (radioMode == SwitchMode.HOLD && radioActive)
			|| (keyMode == SwitchMode.HOLD && keyDown);
	}

	public boolean toggled() {
		return toggled;
	}

	public void clear() {
		toggled = false;
	}
}
