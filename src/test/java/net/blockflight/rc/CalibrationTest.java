package net.blockflight.rc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CalibrationTest {
	@Test
	void bipolarAsymmetric() {
		AxisCalibration c = new AxisCalibration(-0.9, 0.1, 0.95);
		assertEquals(0, c.bipolar(0.1), 1e-9);
		assertEquals(1, c.bipolar(0.95), 1e-9);
		assertEquals(-1, c.bipolar(-0.9), 1e-9);
		assertEquals(1, c.bipolar(2), 1e-9);
	}

	@Test
	void deadbandAndInvert() {
		AxisCalibration c = new AxisCalibration(-1, 0, 1);
		c.deadband = 0.1;
		assertEquals(0, c.bipolar(0.05), 1e-9);
		assertEquals(1, c.bipolar(1), 1e-9);
		assertEquals(0.5, c.bipolar(0.55), 1e-9);
		c.invert = true;
		assertEquals(-1, c.bipolar(1), 1e-9);
	}

	@Test
	void throttleUnipolar() {
		AxisCalibration c = new AxisCalibration(-0.98, 0, 0.98);
		assertEquals(0, c.unipolar(-0.98), 1e-9);
		assertEquals(1, c.unipolar(0.98), 1e-9);
		assertEquals(0.5, c.unipolar(0), 1e-9);
		c.invert = true;
		assertEquals(1, c.unipolar(-0.98), 1e-9);
	}

	@Test
	void stickModeDetection() {
		assertEquals(StickMode.MODE_2, StickMode.detectFromLeftStick(Set.of(Channel.THROTTLE, Channel.YAW)));
		assertEquals(StickMode.MODE_1, StickMode.detectFromLeftStick(Set.of(Channel.PITCH, Channel.YAW)));
		assertEquals(StickMode.MODE_3, StickMode.detectFromLeftStick(Set.of(Channel.PITCH, Channel.ROLL)));
		assertEquals(StickMode.MODE_4, StickMode.detectFromLeftStick(Set.of(Channel.THROTTLE, Channel.ROLL)));
		assertNull(StickMode.detectFromLeftStick(Set.of(Channel.THROTTLE)));
		assertNull(StickMode.detectFromLeftStick(Set.of(Channel.THROTTLE, Channel.PITCH)));
	}

	@Test
	void pickAxis() {
		float[] rest = {0, 0, -1, 0};
		float[] ext = {0.1f, -0.9f, -1, 0.3f};
		assertEquals(1, ChannelDetector.pickAxis(rest, ext, Set.of(), 0.4));
		assertEquals(-1, ChannelDetector.pickAxis(rest, ext, Set.of(1), 0.4));
		assertEquals(3, ChannelDetector.pickAxis(rest, ext, Set.of(1), 0.2));
	}
}
