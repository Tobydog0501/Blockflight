package net.blockflight.client.radar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.blockflight.network.ModPayloads.HandheldRadarS2C;
import net.blockflight.network.ModPayloads.RadarS2C;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.network.ModPayloads.SpotsS2C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** The last radar picture the server sent for the map and for the Handheld Radar in the player's hand, and for each Radar Screen nearby. */
public final class RadarPictures {
	/** The server sends one at least every second; without one for this long (ticks) the display has lost its signal. */
	private static final int LOST_TICKS = 60;

	/** Marks come five times a second while there are any, and go when none have come for this long (ticks). */
	private static final int SPOTS_TICKS = 12;

	private record Picture(RadarS2C data, long time) {
	}

	private record Spots(List<Spot> spots, long time) {
	}

	private record Around(HandheldRadarS2C data, long time) {
	}

	private static final Map<BlockPos, Picture> SCREENS = new HashMap<>();
	private static @Nullable Picture handheld;
	private static final Map<BlockPos, Spots> SCREEN_SPOTS = new HashMap<>();
	private static @Nullable Spots handheldSpots;
	/** What the Handheld Radar in the player's hand shows. */
	private static @Nullable Around around;
	/** The level the pictures are from. */
	private static @Nullable ClientLevel level;

	private RadarPictures() {
	}

	/** The level we're in, or null: nothing of another one is kept. */
	private static @Nullable ClientLevel here() {
		ClientLevel now = Minecraft.getInstance().level;
		if (now != null && now != level) {
			clear();
			level = now;
		}
		return now;
	}

	public static void receive(RadarS2C p) {
		ClientLevel now = here();
		if (now == null) {
			return;
		}
		Picture picture = new Picture(p, now.getGameTime());
		if (p.handheld()) {
			handheld = picture;
		} else {
			SCREENS.values().removeIf(old -> lost(old, picture.time));
			SCREENS.put(p.display(), picture);
		}
	}

	public static void receive(SpotsS2C p) {
		ClientLevel now = here();
		if (now == null) {
			return;
		}
		Spots spots = new Spots(p.spots(), now.getGameTime());
		if (p.handheld()) {
			handheldSpots = spots;
		} else {
			SCREEN_SPOTS.values().removeIf(old -> Math.abs(spots.time - old.time) > LOST_TICKS);
			SCREEN_SPOTS.put(p.display(), spots);
		}
	}

	public static void receive(HandheldRadarS2C p) {
		ClientLevel now = here();
		if (now != null) around = new Around(p, now.getGameTime());
	}

	/** The enemies that scouts have marked, on the map in the player's hand. */
	public static List<Spot> handheldSpots() {
		return fresh(handheldSpots);
	}

	/** And on the Radar Screen at this position. */
	public static List<Spot> spots(BlockPos screen) {
		return fresh(SCREEN_SPOTS.get(screen));
	}

	private static List<Spot> fresh(@Nullable Spots s) {
		ClientLevel now = Minecraft.getInstance().level;
		return s == null || now == null || now != level || Math.abs(now.getGameTime() - s.time) > SPOTS_TICKS ? List.of() : s.spots;
	}

	/** What the Handheld Radar in the player's hand shows, or null if nothing has come in. */
	public static @Nullable HandheldRadarS2C around() {
		ClientLevel now = Minecraft.getInstance().level;
		Around a = around;
		return a == null || now == null || now != level || Math.abs(now.getGameTime() - a.time) > LOST_TICKS ? null : a.data;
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
		SCREEN_SPOTS.clear();
		handheld = null;
		handheldSpots = null;
		around = null;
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
