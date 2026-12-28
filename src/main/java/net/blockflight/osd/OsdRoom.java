package net.blockflight.osd;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Keeps OSD elements from covering each other after a layout has come from somewhere else. Goes by how big they usually are, on a picture of 16:9 at the smallest GUI size. */
public final class OsdRoom {
	private static final int WIDTH = 427;
	private static final int HEIGHT = 240;
	/** How far an element goes at a time to look for a free place (pixels). */
	private static final int STEP = 3;

	private OsdRoom() {
	}

	private record Box(int x, int y, int w, int h) {
		boolean covers(Box o) {
			return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
		}
	}

	/** Its usual width, for text with its longest usual content. */
	private static int width(OsdElement e) {
		return switch (e) {
			case FLIGHT_MODE, TIMER -> 30;
			case BATTERY, CURRENT -> 36;
			case MAH_DRAWN, VIDEO_CHANNEL, WIND -> 44;
			case SPEED, THROTTLE, ALTITUDE, HOME, VERTICAL_SPEED, RANGE -> 54;
			case LINK_QUALITY -> 62;
			case RECORDING, ARM_STATUS -> 72;
			case PROFILE_NAME, PAYLOAD, STICKS -> 78;
			case WARNINGS -> 96;
			case STATS -> 110;
			case HEADING -> 120;
			case PROPS -> 19;
		};
	}

	private static int height(OsdElement e) {
		return switch (e) {
			case ARM_STATUS, WARNINGS -> 14;
			case HEADING -> 20;
			case PROPS -> 19;
			case STICKS -> 30;
			case STATS -> 80;
			default -> 10;
		};
	}

	private static Box box(OsdConfig c, OsdElement e, double y) {
		int w = (int) Math.ceil(width(e) * c.scale);
		int h = (int) Math.ceil(height(e) * c.scale);
		int x = Math.max(0, Math.min(WIDTH - w, e.left(c.placement(e).x, w, WIDTH)));
		return new Box(x, Math.max(0, Math.min(HEIGHT - h, (int) Math.round(y * HEIGHT))), w, h);
	}

	/** Moves these elements up or down to the nearest place where they cover none of the others. The others stay, and so does one that finds no room. */
	public static void stepAside(OsdConfig c, Set<OsdElement> movable) {
		List<Box> taken = new ArrayList<>();
		for (OsdElement e : OsdElement.values()) {
			if (c.placement(e).enabled && !movable.contains(e)) taken.add(box(c, e, c.placement(e).y));
		}
		for (OsdElement e : OsdElement.values()) {
			Placement p = c.placement(e);
			if (!p.enabled || !movable.contains(e)) continue;
			double lowest = (double) (HEIGHT - box(c, e, 0).h) / HEIGHT;
			double best = p.y;
			search:
			for (int away = 0; away <= HEIGHT; away += STEP) {
				for (int way : new int[] {1, -1}) {
					double y = p.y + (double) (way * away) / HEIGHT;
					if (away > 0 && (y < 0 || y > lowest)) continue;
					Box there = box(c, e, y);
					if (taken.stream().noneMatch(there::covers)) {
						best = y;
						break search;
					}
				}
			}
			p.y = best;
			taken.add(box(c, e, best));
		}
	}

	/** Whether these two would cover each other. */
	static boolean cover(OsdConfig c, OsdElement a, OsdElement b) {
		return box(c, a, c.placement(a).y).covers(box(c, b, c.placement(b).y));
	}
}
