package net.blockflight.osd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import org.junit.jupiter.api.Test;

class OsdConfigTest {
	@Test
	void sanitizeFillsMissingElementsAndClamps() {
		OsdConfig c = new OsdConfig();
		c.elements = new HashMap<>();
		c.elements.put(OsdElement.TIMER, new Placement(false, 3.0, -1.0));
		c.elements.put(OsdElement.SPEED, null);
		c.opacity = 7;
		c.scale = 0.01;
		c.staticStrength = Double.NaN;
		c.color = 0xAB123456;
		c.textStyle = null;
		c.sanitize();

		assertEquals(OsdElement.values().length, c.elements.size());
		Placement t = c.placement(OsdElement.TIMER);
		assertFalse(t.enabled);
		assertEquals(1.0, t.x);
		assertEquals(0.0, t.y);
		assertEquals(OsdElement.SPEED.defaultX, c.placement(OsdElement.SPEED).x);
		assertEquals(1.0, c.opacity);
		assertEquals(0.5, c.scale);
		assertEquals(1.0, c.staticStrength);
		assertEquals(0x123456, c.color);
		assertEquals(OsdConfig.TextStyle.SHADOW, c.textStyle);
	}

	/** Up to 0.9.6 "DISARMED" lay over the compass on a large GUI scale. Whoever left it there gets the new place, whoever has moved it keeps theirs. */
	@Test
	void disarmedMovesOffTheCompass() {
		for (int height : new int[] {240, 270, 360, 540}) {
			int compassBottom = (int) Math.round(OsdElement.HEADING.defaultY * height) + 20;
			assertTrue(Math.round(OsdElement.ARM_STATUS.defaultY * height) >= compassBottom, "clear of the compass at a height of " + height);
		}
		OsdConfig old = new OsdConfig();
		old.version = 1;
		old.placement(OsdElement.ARM_STATUS).y = 0.08;
		assertEquals(OsdElement.ARM_STATUS.defaultY, old.sanitize().placement(OsdElement.ARM_STATUS).y);
		assertEquals(OsdConfig.CURRENT_VERSION, old.version);
		OsdConfig moved = new OsdConfig();
		moved.version = 1;
		moved.placement(OsdElement.ARM_STATUS).x = 0.4;
		moved.placement(OsdElement.ARM_STATUS).y = 0.08;
		assertEquals(0.08, moved.sanitize().placement(OsdElement.ARM_STATUS).y);
		OsdConfig chosen = new OsdConfig();
		chosen.placement(OsdElement.ARM_STATUS).y = 0.08;
		assertEquals(0.08, chosen.sanitize().placement(OsdElement.ARM_STATUS).y, "since then it's the player's choice");
	}

	@Test
	void resetLayoutRestoresDefaults() {
		OsdConfig c = new OsdConfig();
		c.placement(OsdElement.HOME).x = 0.1;
		c.placement(OsdElement.HOME).enabled = false;
		c.resetLayout();
		assertEquals(OsdElement.HOME.defaultX, c.placement(OsdElement.HOME).x);
		assertTrue(c.placement(OsdElement.HOME).enabled);
	}

	@Test
	void anchorRoundTrip() {
		int screen = 427;
		for (OsdElement e : OsdElement.values()) {
			for (int w : new int[] {10, 37, 120}) {
				int left = e.left(0.37, w, screen);
				double x = e.anchorX(left, w, screen);
				assertEquals(left, e.left(x, w, screen), e + " width " + w);
			}
		}
	}

	@Test
	void opacityToArgb() {
		OsdConfig c = new OsdConfig();
		c.opacity = 0.5;
		assertEquals(0x80FFFFFF, c.argb(0xFFFFFF));
		assertEquals(OsdConfig.ColorPreset.GREEN, OsdConfig.ColorPreset.of(0x50FF50));
		assertEquals(OsdConfig.ColorPreset.CUSTOM, OsdConfig.ColorPreset.of(0x123456));
	}

	@Test
	void zeroFourElementsDefaults() {
		// An OSD layout from before 0.4.0 gets the new elements at their defaults.
		OsdConfig c = new OsdConfig();
		c.elements = new HashMap<>();
		c.elements.put(OsdElement.TIMER, new Placement(true, 0.5, 0.5));
		c.sanitize();
		assertTrue(c.placement(OsdElement.BATTERY).enabled);
		assertTrue(c.placement(OsdElement.MAH_DRAWN).enabled);
		assertFalse(c.placement(OsdElement.CURRENT).enabled);
		assertFalse(c.placement(OsdElement.WIND).enabled);
		assertFalse(c.placement(OsdElement.VIDEO_CHANNEL).enabled);
		assertFalse(c.perCellVoltage);
	}
}
