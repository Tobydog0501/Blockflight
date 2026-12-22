package net.blockflight.client.radar;

import java.util.HashMap;
import java.util.Map;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** The last radar picture the server sent for the map in the player's hand and for each Radar Screen nearby. */
public final class RadarPictures {
	/** The server sends one at least every second; without one for this long (ticks) the display has lost its signal. */
	private static final int LOST_TICKS = 60;

	private record Picture(RadarS2C data, long time) {
	}

	private static final Map<BlockPos, Picture> SCREENS = new HashMap<>();
	private static @Nullable Picture handheld;
	/** The level the pictures are from. */
	private static @Nullable ClientLevel level;

	private RadarPictures() {
	}

	public static void receive(RadarS2C p) {
		ClientLevel now = Minecraft.getInstance().level;
		if (now == null) {
			return;
		}
		if (now != level) {
			clear();
			level = now;
		}
		Picture picture = new Picture(p, now.getGameTime());
		if (p.handheld()) {
			handheld = picture;
		} else {
			SCREENS.values().removeIf(old -> lost(old, picture.time));
			SCREENS.put(p.display(), picture);
		}
	}

	/** The picture on the map in the player's hand, if it's from this radar (a map just picked up may be linked to another). */
	public static @Nullable RadarS2C handheld(@Nullable BlockPos radar) {
		RadarS2C p = fresh(handheld);
		boolean same = p != null && (radar == null ? p.status() == RadarS2C.NO_RADAR : p.status() != RadarS2C.NO_RADAR && p.radar().equals(radar));
		return same ? p : null;
	}

	/** The picture on the Radar Screen at this position, or null if there's none. */
	public static @Nullable RadarS2C screen(BlockPos pos) {
		return fresh(SCREENS.get(pos));
	}

	public static void clear() {
		SCREENS.clear();
		handheld = null;
		level = null;
	}

	private static @Nullable RadarS2C fresh(@Nullable Picture p) {
		ClientLevel now = Minecraft.getInstance().level;
		return p == null || now == null || now != level || lost(p, now.getGameTime()) ? null : p.data;
	}

	private static boolean lost(Picture p, long time) {
		return Math.abs(time - p.time) > LOST_TICKS; // a replay can also jump back
	}
}
