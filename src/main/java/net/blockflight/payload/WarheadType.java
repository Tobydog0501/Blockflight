package net.blockflight.payload;

/**
 * What a warhead does when it goes off (see the server's WarheadEffects):
 * <ul>
 *   <li>{@link #HE}: blast plus fragments, which hit whatever the blast point can see. Cover protects. Only a small
 *   crater; the fragments shatter glass.</li>
 *   <li>{@link #THERMAL}: a thermobaric pressure wave that flows around corners and builds up between walls. Strongest in
 *   enclosed spaces.</li>
 *   <li>{@link #AP}: a shaped charge along the warhead's axis: a crater where it hits, a jet that holes the wall and a
 *   cone of spall behind it.</li>
 * </ul>
 */
public enum WarheadType {
	HE("he", "HE"),
	THERMAL("thermal", "THERMAL"),
	AP("ap", "AP");

	/** Saved as this, and the start of the item id ("he_warhead"). */
	public final String id;
	/** As the OSD shows it. */
	public final String osdName;

	WarheadType(String id, String osdName) {
		this.id = id;
		this.osdName = osdName;
	}

	public static WarheadType byId(String id) {
		for (WarheadType t : values()) {
			if (t.id.equals(id)) return t;
		}
		return HE;
	}

	public static WarheadType byOrdinal(int ordinal) {
		WarheadType[] all = values();
		return ordinal >= 0 && ordinal < all.length ? all[ordinal] : HE;
	}
}
