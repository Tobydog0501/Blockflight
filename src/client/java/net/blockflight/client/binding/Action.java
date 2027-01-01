package net.blockflight.client.binding;

import com.mojang.blaze3d.platform.InputConstants;
import net.blockflight.rc.SwitchMode;
import org.jspecify.annotations.Nullable;

/**
 * Things a radio switch, button or key can do.
 * ON_OFF actions have a state. The radio binding and the key each work in {@link SwitchMode#HOLD} (on while the
 * switch is in range / the key is held, like Betaflight modes) or {@link SwitchMode#TOGGLE} (each press flips it),
 * chosen per action in Switch Bindings.
 * TRIGGER actions fire once when the switch enters its range or the key is pressed.
 */
public enum Action {
	ARM("arm", InputConstants.KEY_N, SwitchMode.HOLD, SwitchMode.TOGGLE),
	/** Self-level. With keyboard and mouse it's the other way round: every flight starts in angle mode, and this switches to acro. */
	ANGLE_MODE("angle_mode", InputConstants.KEY_M, SwitchMode.HOLD, SwitchMode.TOGGLE),
	HORIZON_MODE("horizon_mode", InputConstants.UNKNOWN.getValue(), SwitchMode.HOLD, SwitchMode.TOGGLE),
	TURTLE("turtle", InputConstants.UNKNOWN.getValue(), SwitchMode.HOLD, SwitchMode.TOGGLE),
	BEEPER("beeper", InputConstants.UNKNOWN.getValue(), SwitchMode.HOLD, SwitchMode.HOLD),
	RESET("reset", InputConstants.KEY_R),
	TOGGLE_GOGGLES("goggles", InputConstants.KEY_H),
	QUICK_DEPLOY("quick_deploy", InputConstants.KEY_B),
	CAMERA_VIEW("camera_view", InputConstants.KEY_V),
	TOGGLE_OSD("osd", InputConstants.UNKNOWN.getValue()),
	/** DVR: by default a press starts recording and the next one stops it. */
	RECORD("record", InputConstants.KEY_J, SwitchMode.TOGGLE, SwitchMode.TOGGLE),
	/**
	 * Drones with a warhead or a dropper: makes the payload live (impact fuse, Detonate, Drop). Independent of motor
	 * arming.
	 */
	ARM_PAYLOAD("arm_payload", InputConstants.KEY_Y, SwitchMode.HOLD, SwitchMode.TOGGLE),
	/** Kamikaze drones: sets off an armed payload. */
	DETONATE("detonate", InputConstants.KEY_U),
	/** Payload dropper: releases the next warhead (the payload must be armed). */
	DROP("drop", InputConstants.KEY_G),
	/** Points the FPV camera straight down, top of the picture toward the heading: to aim the dropper. */
	CAMERA_DOWN("camera_down", InputConstants.KEY_Z, SwitchMode.HOLD, SwitchMode.TOGGLE),
	/** GPS Rescue: the quad flies itself home and lands while this is on. */
	GPS_RESCUE("gps_rescue", InputConstants.UNKNOWN.getValue(), SwitchMode.HOLD, SwitchMode.TOGGLE),
	/** Watch the video of the pilot on your channel (goggles on, not flying), or stop watching. */
	WATCH("watch", InputConstants.KEY_I),
	/**
	 * Replay Mod: pause / play the replay. Hold: on = paused. Toggle: each press flips it. No key, Replay Mod has P.
	 */
	REPLAY_PAUSE("replay_pause", InputConstants.UNKNOWN.getValue(), SwitchMode.TOGGLE, SwitchMode.TOGGLE);

	public enum Kind { ON_OFF, TRIGGER }

	public final Kind kind;
	public final String id;
	public final int defaultKey;
	/** Default modes for ON_OFF actions (null for TRIGGER actions). */
	public final @Nullable SwitchMode defaultRadioMode;
	public final @Nullable SwitchMode defaultKeyMode;

	/** A TRIGGER action. */
	Action(String id, int defaultKey) {
		this.kind = Kind.TRIGGER;
		this.id = id;
		this.defaultKey = defaultKey;
		this.defaultRadioMode = null;
		this.defaultKeyMode = null;
	}

	/** An ON_OFF action. */
	Action(String id, int defaultKey, SwitchMode radioMode, SwitchMode keyMode) {
		this.kind = Kind.ON_OFF;
		this.id = id;
		this.defaultKey = defaultKey;
		this.defaultRadioMode = radioMode;
		this.defaultKeyMode = keyMode;
	}

	public String translationKey() {
		return "key.blockflight." + id;
	}
}
