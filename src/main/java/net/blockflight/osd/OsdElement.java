package net.blockflight.osd;

/**
 * Movable OSD items. Default positions are normalized screen coordinates (0..1): x is the anchor point
 * (interpreted according to {@link Align}), y is the top of the item.
 */
public enum OsdElement {
	FLIGHT_MODE("Flight mode", 0.02, 0.03, Align.LEFT, true),
	PROFILE_NAME("Profile name", 0.02, 0.08, Align.LEFT, true),
	ARM_STATUS("Armed / disarmed", 0.50, 0.105, Align.CENTER, true),
	WARNINGS("Warnings", 0.50, 0.17, Align.CENTER, true),
	HEADING("Compass", 0.50, 0.015, Align.CENTER, true),
	LINK_QUALITY("Link quality", 0.98, 0.03, Align.RIGHT, true),
	RANGE("Range", 0.98, 0.08, Align.RIGHT, true),
	VERTICAL_SPEED("Vertical speed", 0.02, 0.84, Align.LEFT, false),
	SPEED("Speed", 0.02, 0.89, Align.LEFT, true),
	THROTTLE("Throttle", 0.02, 0.94, Align.LEFT, true),
	HOME("Home arrow", 0.50, 0.94, Align.CENTER, true),
	ALTITUDE("Altitude", 0.98, 0.89, Align.RIGHT, true),
	TIMER("Flight timer", 0.98, 0.94, Align.RIGHT, true),
	STICKS("Stick overlay", 0.50, 0.74, Align.CENTER, false),
	RECORDING("DVR (REC)", 0.98, 0.13, Align.RIGHT, true),
	/** Kamikaze drones only: payload safe / armed. */
	PAYLOAD("Payload", 0.02, 0.13, Align.LEFT, true),
	/** Pack voltage (or average cell voltage, see OsdConfig.perCellVoltage). */
	BATTERY("Battery voltage", 0.02, 0.79, Align.LEFT, true),
	MAH_DRAWN("mAh drawn", 0.98, 0.84, Align.RIGHT, true),
	CURRENT("Current (A)", 0.98, 0.79, Align.RIGHT, false),
	/** Wind speed, with an arrow showing where it blows relative to the camera. */
	WIND("Wind", 0.50, 0.89, Align.CENTER, false),
	/** Video channel (R1..R8). */
	VIDEO_CHANNEL("Video channel", 0.98, 0.18, Align.RIGHT, false),
	/** The four props as squares, nose up, coloured by health; shown once one is damaged. */
	PROPS("Props", 0.02, 0.70, Align.LEFT, true),
	/** The last flight in numbers ({@link FlightStats}), from disarming until the next arming. */
	STATS("Flight summary", 0.02, 0.28, Align.LEFT, true);

	public enum Align { LEFT, CENTER, RIGHT }

	public final String displayName;
	public final double defaultX;
	public final double defaultY;
	public final Align align;
	public final boolean defaultEnabled;

	OsdElement(String displayName, double defaultX, double defaultY, Align align, boolean defaultEnabled) {
		this.displayName = displayName;
		this.defaultX = defaultX;
		this.defaultY = defaultY;
		this.align = align;
		this.defaultEnabled = defaultEnabled;
	}

	public Placement defaultPlacement() {
		return new Placement(defaultEnabled, defaultX, defaultY);
	}

	/** Left edge in pixels of an item of the given width anchored at normalized x on a screen of the given width. */
	public int left(double x, int itemWidth, int screenWidth) {
		int ax = (int) Math.round(x * screenWidth);
		return switch (align) {
			case LEFT -> ax;
			case CENTER -> ax - itemWidth / 2;
			case RIGHT -> ax - itemWidth;
		};
	}

	/** Inverse of {@link #left}: the normalized anchor x for an item whose left edge is at the given pixel. */
	public double anchorX(int left, int itemWidth, int screenWidth) {
		int ax = switch (align) {
			case LEFT -> left;
			case CENTER -> left + itemWidth / 2;
			case RIGHT -> left + itemWidth;
		};
		return screenWidth <= 0 ? 0 : (double) ax / screenWidth;
	}
}
