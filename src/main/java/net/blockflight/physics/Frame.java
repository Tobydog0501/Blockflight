package net.blockflight.physics;

import java.util.function.Supplier;

/**
 * The size of a physical drone (a drone entity). The frame fixes the hardware: weight, motors, size and the LiPo it
 * takes, the same for every pilot (see {@link DroneProfile#withHardware}). It also says how much payload it can lift:
 * the 3" carries none.
 *
 * <p>Freecam rigs have no frame: they fly the pilot's whole profile.
 */
public enum Frame {
	THREE("3in", "3\"", Presets::freestyle3, 0, 0.4F, 0.2F, 0.65F),
	FIVE("5in", "5\"", Presets::freestyle5, 900, 0.5F, 0.25F, 1F),
	SEVEN("7in", "7\"", Presets::longRange7, 1500, 0.65F, 0.3F, 1.35F),
	TEN("10in", "10\"", Presets::heavyLift10, 2400, 0.9F, 0.35F, 1.9F);

	/** Saved and synced as this. */
	public final String id;
	/** "5\"", as the OSD and tooltips show it. */
	public final String label;
	private final DroneProfile hardware;
	/** The heaviest warhead, or dropper load, it can lift (grams). 0 = can't carry any payload. */
	public final double maxPayloadGrams;
	/** The box it can be hit and shot in (blocks). */
	public final float entityWidth;
	public final float entityHeight;
	/** Size of the model, relative to the 5". */
	public final float modelScale;

	Frame(String id, String label, Supplier<DroneProfile> hardware, double maxPayloadGrams, float entityWidth, float entityHeight, float modelScale) {
		this.id = id;
		this.label = label;
		this.hardware = hardware.get();
		this.maxPayloadGrams = maxPayloadGrams;
		this.entityWidth = entityWidth;
		this.entityHeight = entityHeight;
		this.modelScale = modelScale;
	}

	/** The frame's hardware (weight, motors, size, pack) as a profile. Shared: don't change it. */
	public DroneProfile hardware() {
		return hardware;
	}

	/** Whether it can carry a warhead or a dropper (5", 7" and 10"). */
	public boolean carriesPayload() {
		return maxPayloadGrams > 0;
	}

	/** "6S 1300 mAh". */
	public String packName() {
		return hardware.batteryCells + "S " + Math.round(hardware.batteryCapacityMah) + " mAh";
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
