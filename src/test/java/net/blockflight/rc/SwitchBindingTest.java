package net.blockflight.rc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SwitchBindingTest {
	@Test
	void theButtonThatHasBeenPressed() {
		byte[] before = {0, 1, 0};
		assertEquals(-1, SwitchBinding.pressed(new byte[] {0, 1, 0}, before), "nothing has changed");
		assertEquals(2, SwitchBinding.pressed(new byte[] {0, 1, 1}, before));
		assertEquals(0, SwitchBinding.pressed(new byte[] {1, 1, 1}, before), "the first of two");
		assertEquals(-1, SwitchBinding.pressed(new byte[0], before), "the radio is gone");
	}

	@Test
	void aSwitchThatWasOnAlready() {
		byte[] before = {0, 1};
		assertEquals(-1, SwitchBinding.pressed(new byte[] {0, 1}, before));
		assertEquals(-1, SwitchBinding.pressed(new byte[] {0, 0}, before), "off isn't a press");
		assertEquals(1, SwitchBinding.pressed(new byte[] {0, 1}, before), "on again is");
	}
}
