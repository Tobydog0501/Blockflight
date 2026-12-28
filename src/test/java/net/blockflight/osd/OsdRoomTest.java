package net.blockflight.osd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OsdRoomTest {
	private static final Set<OsdElement> OURS = EnumSet.of(OsdElement.RANGE, OsdElement.RECORDING, OsdElement.PAYLOAD, OsdElement.PROPS, OsdElement.WIND);

	@Test
	void whoeverHasRoomStays() {
		OsdConfig c = new OsdConfig();
		OsdRoom.stepAside(c, OURS);
		for (OsdElement e : OsdElement.values()) {
			assertEquals(e.defaultY, c.placement(e).y, 1e-9, e + " covers nothing in our own layout");
		}
	}

	@Test
	void goesToTheNearestFreePlace() {
		OsdConfig c = new OsdConfig();
		c.placement(OsdElement.TIMER).y = 0.10; // on the range display, at 0.08, both on the right
		assertTrue(OsdRoom.cover(c, OsdElement.TIMER, OsdElement.RANGE));
		OsdRoom.stepAside(c, OURS);
		assertFalse(OsdRoom.cover(c, OsdElement.TIMER, OsdElement.RANGE));
		assertEquals(0.10, c.placement(OsdElement.TIMER).y, "only ours move");
		assertTrue(Math.abs(c.placement(OsdElement.RANGE).y - 0.08) < 0.12, "not far: " + c.placement(OsdElement.RANGE).y);
	}

	@Test
	void hiddenOnesTakeNoRoom() {
		OsdConfig c = new OsdConfig();
		c.placement(OsdElement.TIMER).y = 0.08;
		c.placement(OsdElement.TIMER).enabled = false;
		OsdRoom.stepAside(c, OURS);
		assertEquals(0.08, c.placement(OsdElement.RANGE).y, 1e-9);
	}

	/** Whatever comes from a quad: ours cover nothing, as long as they aren't all in the same column without any room left. */
	@Test
	void anyLayout() {
		Random random = new Random(11);
		for (int n = 0; n < 500; n++) {
			OsdConfig c = new OsdConfig();
			c.scale = n % 3 == 0 ? 1.3 : 1;
			for (OsdElement e : OsdElement.values()) {
				if (OURS.contains(e) || e == OsdElement.STATS) continue;
				Placement p = c.placement(e);
				p.enabled = random.nextInt(3) > 0;
				p.x = random.nextDouble();
				p.y = random.nextDouble() * 0.96;
			}
			c.placement(OsdElement.STATS).enabled = false;
			OsdRoom.stepAside(c, OURS);
			for (OsdElement ours : OURS) {
				if (!c.placement(ours).enabled) continue;
				assertTrue(c.placement(ours).y >= 0 && c.placement(ours).y <= 0.97, ours + " is on the picture");
				for (OsdElement e : OsdElement.values()) {
					if (e != ours && c.placement(e).enabled) {
						assertFalse(OsdRoom.cover(c, ours, e), "layout " + n + ": " + ours + " covers " + e);
					}
				}
			}
		}
	}

	/** No room anywhere: it stays where it was. */
	@Test
	void noRoom() {
		OsdConfig c = new OsdConfig();
		c.scale = 2.5;
		OsdElement[] others = {OsdElement.LINK_QUALITY, OsdElement.TIMER, OsdElement.ALTITUDE, OsdElement.MAH_DRAWN, OsdElement.CURRENT, OsdElement.VIDEO_CHANNEL, OsdElement.HOME,
			OsdElement.SPEED, OsdElement.THROTTLE, OsdElement.BATTERY};
		for (int i = 0; i < others.length; i++) {
			c.placement(others[i]).enabled = true;
			c.placement(others[i]).x = 0.95;
			c.placement(others[i]).y = i / 10.0;
		}
		OsdRoom.stepAside(c, EnumSet.of(OsdElement.RANGE));
		assertEquals(0.08, c.placement(OsdElement.RANGE).y, 1e-9);
	}
}
