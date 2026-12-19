package net.blockflight.physics;

import java.util.function.Supplier;

/**
 * The size of a physical drone (a drone entity). The frame fixes the hardware: weight, motors, size and the LiPo it
 * takes, the same for every pilot (see {@link DroneProfile#withHardware}). It also says how much payload it can lift:
 * by default the 3" carries none. Server owners can change each frame's hardware ({@link FrameSpecs}); the values
 * here are the defaults.
 *
 * <p>Freecam rigs have no frame: they fly the pilot's whole profile.
 */
public enum Frame {
	THREE("3in", "3\"", Presets::freestyle3, 0, 0.4F, 0.2F, 0.65F, Vtx.MW25),
	FIVE("5in", "5\"", Presets::freestyle5, 900, 0.5F, 0.25F, 1F, Vtx.MW400),
	SEVEN("7in", "7\"", Presets::longRange7, 1500, 0.65F, 0.3F, 1.35F, Vtx.W1),
	TEN("10in", "10\"", Presets::heavyLift10, 2400, 0.9F, 0.35F, 1.9F, Vtx.W1);

	/** Saved and synced as this. */
	public final String id;
	/** "5\"", as the OSD and tooltips show it. */
	public final String label;
	private final DroneProfile defaultHardware;
	/** The payload limit unless the server changes it (grams). */
	public final double defaultMaxPayloadGrams;
	/** The box it can be hit and shot in (blocks). */
	public final float entityWidth;
	public final float entityHeight;
	/** Size of the model, relative to the 5". */
	public final float modelScale;
	/** The video transmitter it comes with unless the server changes it. */
	public final Vtx defaultVtx;

	Frame(String id, String label, Supplier<DroneProfile> hardware, double maxPayloadGrams, float entityWidth, float entityHeight, float modelScale,
		Vtx defaultVtx) {
		this.id = id;
		this.label = label;
		this.defaultHardware = hardware.get();
		this.defaultMaxPayloadGrams = maxPayloadGrams;
		this.entityWidth = entityWidth;
		this.entityHeight = entityHeight;
		this.modelScale = modelScale;
		this.defaultVtx = defaultVtx;
	}

	/**
	 * The frame's hardware (weight, motors, size, pack) as a profile, as the server set it. Shared: don't change it. A new
	 * object whenever the server changes the frames.
	 */
	public DroneProfile hardware() {
		return FrameSpecs.profile(this);
	}

	/** The built-in hardware (the preset), what {@link #hardware()} is unless the server changes it. Shared: don't change it. */
	public DroneProfile defaultHardware() {
		return defaultHardware;
	}

	/** The heaviest warhead, or dropper load, it can lift (grams). 0 = can't carry any payload. */
	public double maxPayloadGrams() {
		return FrameSpecs.spec(this).maxPayloadGrams;
	}

	/** Whether it can carry a warhead or a dropper (by default the 5", 7" and 10"). */
	public boolean carriesPayload() {
		return maxPayloadGrams() > 0;
	}

	/** The video transmitter it comes with (as the server set it), used unless a better one is fitted. */
	public Vtx vtx() {
		return FrameSpecs.spec(this).vtx();
	}

	/** "6S 1300 mAh". */
	public String packName() {
		DroneProfile hw = hardware();
		return hw.batteryCells + "S " + Math.round(hw.batteryCapacityMah) + " mAh";
	}

	public static Frame byOrdinal(int ordinal) {
		Frame[] all = values();
		return ordinal >= 0 && ordinal < all.length ? all[ordinal] : FIVE;
	}

	/** The frame with this id, or the 5" (drones from before 0.6.0). */
	public static Frame byId(String id) {
		for (Frame f : values()) {
			if (f.id.equals(id)) return f;
		}
		return FIVE;
	}
}
