package net.blockflight.rc;

import java.util.Set;

/**
 * Transmitter stick modes. Each stick has a vertical and a horizontal channel.
 * Mode 2 (throttle + yaw on the left) is by far the most common for FPV.
 */
public enum StickMode {
	MODE_1(1, Channel.PITCH, Channel.YAW, Channel.THROTTLE, Channel.ROLL),
	MODE_2(2, Channel.THROTTLE, Channel.YAW, Channel.PITCH, Channel.ROLL),
	MODE_3(3, Channel.PITCH, Channel.ROLL, Channel.THROTTLE, Channel.YAW),
	MODE_4(4, Channel.THROTTLE, Channel.ROLL, Channel.PITCH, Channel.YAW);

	public final int number;
	public final Channel leftVertical;
	public final Channel leftHorizontal;
	public final Channel rightVertical;
	public final Channel rightHorizontal;

	StickMode(int number, Channel lv, Channel lh, Channel rv, Channel rh) {
		this.number = number;
		this.leftVertical = lv;
		this.leftHorizontal = lh;
		this.rightVertical = rv;
		this.rightHorizontal = rh;
	}

	public static StickMode of(int number) {
		for (StickMode m : values()) {
			if (m.number == number) return m;
		}
		return MODE_2;
	}

	/**
	 * Works out the mode from the channels that moved while the pilot moved only the LEFT stick.
	 * Returns null if the set doesn't match exactly one mode.
	 */
	public static StickMode detectFromLeftStick(Set<Channel> moved) {
		StickMode match = null;
		for (StickMode m : values()) {
			if (moved.size() == 2 && moved.contains(m.leftVertical) && moved.contains(m.leftHorizontal)) {
				if (match != null) return null;
				match = m;
			}
		}
		return match;
	}
}
