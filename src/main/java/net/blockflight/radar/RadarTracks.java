package net.blockflight.radar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a Drone Radar makes of its echoes. An echo has to stay high enough above the radar for longer than the delay to
 * become a track. The antenna turns once a second, and a track's plotted position is where the drone was when the beam
 * last swept over it. A track without an echo coasts (stays where it was plotted) for two seconds before it's dropped.
 */
public final class RadarTracks {
	/** One turn of the antenna. */
	public static final int SWEEP_TICKS = 20;
	/** How long a track outlives its last echo. */
	public static final int COAST_TICKS = 40;

	/** An echo this tick: where the drone is from the radar (blocks; x east, y up, z south), and whose it is. */
	public record Echo(UUID id, double dx, double dy, double dz, boolean friend) {
	}

	/** A plotted track: where it is from the radar, how high above it, and whether it's a friend. */
	public record Contact(float dx, float dz, int height, boolean friend) {
	}

	/** A plotted track that isn't a friend: for how many ticks it has been one, and how many ticks ago its last echo was (0 = the radar sees it now). */
	public record Enemy(UUID id, int tracked, int lost) {
		public boolean seen() {
			return lost == 0;
		}
	}

	private static final class Track {
		/** Ticks in a row with an echo, until it's confirmed. */
		int seen;
		boolean confirmed;
		/** Ticks since the last echo. */
		int lost;
		/** Ticks on the scope as an enemy. */
		int hostile;
		boolean friend;
		Contact plotted;
	}

	private final Map<UUID, Track> tracks = new HashMap<>();
	private List<Contact> contacts = List.of();
	private List<Enemy> enemies = List.of();

	/**
	 * Once a tick, with this tick's echoes. Below {@code minHeight} above the radar, echoes drown in the ground clutter
	 * and don't count.
	 */
	public void update(long time, List<Echo> echoes, double minHeight, int delayTicks) {
		update(time, echoes, minHeight, delayTicks, 0, 0);
	}

	/** The same for a radar that's carried around: the echoes and what's plotted are from a fixed point, and the radar is {@code rx, rz} from there now. */
	public void update(long time, List<Echo> echoes, double minHeight, int delayTicks, double rx, double rz) {
		if (echoes.isEmpty() && tracks.isEmpty()) {
			return;
		}
		Set<UUID> heard = new HashSet<>();
		for (Echo e : echoes) {
			if (e.dy < minHeight || !heard.add(e.id)) {
				continue;
			}
			Track t = tracks.computeIfAbsent(e.id, id -> new Track());
			t.lost = 0;
			t.friend = e.friend;
			if (!t.confirmed && ++t.seen > delayTicks) {
				t.confirmed = true;
			}
			if (swept(time, e.dx - rx, e.dz - rz)) {
				t.plotted = new Contact((float) e.dx, (float) e.dz, (int) Math.round(e.dy), e.friend);
			}
		}
		List<Contact> now = new ArrayList<>();
		List<Enemy> foes = new ArrayList<>();
		for (Iterator<Map.Entry<UUID, Track>> it = tracks.entrySet().iterator(); it.hasNext();) {
			Map.Entry<UUID, Track> entry = it.next();
			Track t = entry.getValue();
			if (!heard.contains(entry.getKey()) && (!t.confirmed || ++t.lost > COAST_TICKS)) {
				it.remove();
				continue;
			}
			if (t.confirmed && t.plotted != null) {
				now.add(t.plotted);
				if (t.friend) {
					t.hostile = 0;
				} else {
					foes.add(new Enemy(entry.getKey(), ++t.hostile, t.lost));
				}
			}
		}
		contacts = List.copyOf(now);
		enemies = List.copyOf(foes);
	}

	/** Forgets everything (the radar was switched off). */
	public void clear() {
		tracks.clear();
		contacts = List.of();
		enemies = List.of();
	}

	/** The plotted tracks. */
	public List<Contact> contacts() {
		return contacts;
	}

	/** The plotted tracks that aren't friends. */
	public List<Enemy> enemies() {
		return enemies;
	}

	/** Whether any plotted track isn't a friend. */
	public boolean hostile() {
		return !enemies.isEmpty();
	}

	/** Where the beam points at this game time, in degrees clockwise from north. */
	public static double sweepDegrees(double time) {
		double turn = time / SWEEP_TICKS;
		return 360 * (turn - Math.floor(turn));
	}

	/** Bearing of a point from the radar, in degrees clockwise from north (0..360). */
	public static double bearing(double dx, double dz) {
		double deg = Math.toDegrees(Math.atan2(dx, -dz));
		return deg < 0 ? deg + 360 : deg;
	}

	/** Whether the beam sweeps over this point during the tick that starts at {@code time}. */
	static boolean swept(long time, double dx, double dz) {
		int sector = (int) (bearing(dx, dz) / 360 * SWEEP_TICKS) % SWEEP_TICKS;
		return sector == Math.floorMod(time, SWEEP_TICKS);
	}
}
