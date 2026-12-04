package net.blockflight.rc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InputActivityTest {
	private static final byte[] NO_BUTTONS = new byte[0];

	@Test
	void firstCallOnlySnapshots() {
		InputActivity a = new InputActivity();
		assertFalse(a.update(new float[] {0.5F, 0}, NO_BUTTONS));
		assertFalse(a.update(new float[] {0.5F, 0}, NO_BUTTONS));
	}

	@Test
	void ignoresJitterButNotSticks() {
		InputActivity a = new InputActivity();
		a.update(new float[] {0, -1}, NO_BUTTONS);
		assertFalse(a.update(new float[] {0.01F, -0.99F}, NO_BUTTONS), "gimbal jitter is not input");
		assertTrue(a.update(new float[] {0.1F, -1}, NO_BUTTONS), "a real stick move is input");
		assertFalse(a.update(new float[] {0.11F, -1}, NO_BUTTONS), "the snapshot follows the stick");
	}

	@Test
	void slowDriftEventuallyCounts() {
		InputActivity a = new InputActivity();
		a.update(new float[] {0}, NO_BUTTONS);
		boolean any = false;
		for (int i = 1; i <= 10; i++) {
			any |= a.update(new float[] {i * 0.005F}, NO_BUTTONS);
		}
		assertTrue(any, "a slow but steady stick movement must count at some point");
	}

	@Test
	void buttonsAndDeviceChanges() {
		InputActivity a = new InputActivity();
		a.update(new float[] {0}, new byte[] {0, 0});
		assertTrue(a.update(new float[] {0}, new byte[] {0, 1}), "a switch flip is input");
		assertFalse(a.update(new float[] {0}, new byte[] {0, 1}));
		assertTrue(a.update(new float[] {0, 0}, new byte[] {0, 1}), "a different axis count means a new device");
	}

	@Test
	void resetStartsOver() {
		InputActivity a = new InputActivity();
		a.update(new float[] {0}, NO_BUTTONS);
		a.reset();
		assertFalse(a.update(new float[] {1}, NO_BUTTONS), "after reset the next call only snapshots");
	}
}
