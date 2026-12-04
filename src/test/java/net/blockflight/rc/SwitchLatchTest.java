package net.blockflight.rc;

import static net.blockflight.rc.SwitchMode.HOLD;
import static net.blockflight.rc.SwitchMode.TOGGLE;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SwitchLatchTest {
	/** Feeds one tick of radio input (no key). */
	private static boolean radio(SwitchLatch l, SwitchMode mode, boolean prev, boolean now) {
		return l.update(now, now && !prev, mode, false, false, TOGGLE, true);
	}

	/** Feeds one tick of key input (no radio). */
	private static boolean key(SwitchLatch l, SwitchMode mode, boolean pressed, boolean down) {
		return l.update(false, false, HOLD, pressed, down, mode, true);
	}

	@Test
	void holdFollowsRadio() {
		SwitchLatch l = new SwitchLatch();
		assertFalse(radio(l, HOLD, false, false));
		assertTrue(radio(l, HOLD, false, true));
		assertTrue(radio(l, HOLD, true, true));
		assertFalse(radio(l, HOLD, true, false));
	}

	@Test
	void toggleFlipsOnRisingEdgeOnly() {
		SwitchLatch l = new SwitchLatch();
		assertTrue(radio(l, TOGGLE, false, true)); // press: on
		assertTrue(radio(l, TOGGLE, true, true)); // still held: stays on, no flicker
		assertTrue(radio(l, TOGGLE, true, false)); // release: stays on
		assertTrue(radio(l, TOGGLE, false, false));
		assertFalse(radio(l, TOGGLE, false, true)); // press again: off
		assertFalse(radio(l, TOGGLE, true, false));
	}

	@Test
	void keyToggleAndHold() {
		SwitchLatch l = new SwitchLatch();
		assertTrue(key(l, TOGGLE, true, true));
		assertTrue(key(l, TOGGLE, false, false));
		assertFalse(key(l, TOGGLE, true, true));

		SwitchLatch h = new SwitchLatch();
		assertTrue(key(h, HOLD, true, true));
		assertTrue(key(h, HOLD, false, true));
		assertFalse(key(h, HOLD, false, false));
	}

	@Test
	void ignoresPressesWhenNotAccepted() {
		SwitchLatch l = new SwitchLatch();
		assertFalse(l.update(true, true, TOGGLE, true, true, TOGGLE, false));
		// Hold inputs still count.
		assertTrue(l.update(true, false, HOLD, false, false, TOGGLE, false));
		assertTrue(l.update(false, false, TOGGLE, false, true, HOLD, false));
	}

	@Test
	void clearResetsToggle() {
		SwitchLatch l = new SwitchLatch();
		radio(l, TOGGLE, false, true);
		assertTrue(l.toggled());
		l.clear();
		assertFalse(l.toggled());
		assertFalse(radio(l, TOGGLE, true, false));
	}

	@Test
	void toggleRadioWithHoldKey() {
		SwitchLatch l = new SwitchLatch();
		// Key held turns it on without touching the toggle.
		assertTrue(l.update(false, false, TOGGLE, true, true, HOLD, true));
		assertFalse(l.update(false, false, TOGGLE, false, false, HOLD, true));
		// Radio toggles on; releasing the key doesn't turn it off.
		assertTrue(l.update(true, true, TOGGLE, false, false, HOLD, true));
		assertTrue(l.update(false, false, TOGGLE, true, true, HOLD, true));
		assertTrue(l.update(false, false, TOGGLE, false, false, HOLD, true));
		// Radio toggles off.
		assertFalse(l.update(true, true, TOGGLE, false, false, HOLD, true));
	}
}
