package net.blockflight.radar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** When an echo becomes a point on the scope ({@link RadarTracks}). */
class RadarTracksTest {
	private static final UUID A = new UUID(0, 1);
	private static final UUID B = new UUID(0, 2);
	private final RadarTracks tracks = new RadarTracks();
	private long time;

	private static RadarTracks.Echo echo(UUID id, double dx, double dy, double dz) {
		return new RadarTracks.Echo(id, dx, dy, dz, false);
	}

	private void tick(int delay, RadarTracks.Echo... echoes) {
		tracks.update(time++, List.of(echoes), 3, delay);
	}

	/** Ticks until the first contact, or -1 after {@code max}. */
	private int ticksToDetect(int delay, int max, RadarTracks.Echo echo) {
		for (int i = 1; i <= max; i++) {
			tick(delay, echo);
			if (!tracks.contacts().isEmpty()) return i;
		}
		return -1;
	}

	@Test
	void detectedOnlyAfterMoreThanTheDelay() {
		assertEquals(21, ticksToDetect(20, 100, echo(A, 10, 5, 0)), "more than 20 ticks");
		assertTrue(tracks.hostile());
		tracks.clear();
		assertEquals(61, ticksToDetect(60, 100, echo(A, 10, 5, 0)));
	}

	@Test
	void withNoDelayItShowsOnTheFirstSweep() {
		int ticks = ticksToDetect(0, 100, echo(A, -10, 5, 0));
		assertTrue(ticks >= 1 && ticks <= RadarTracks.SWEEP_TICKS, "within one turn: " + ticks);
	}

	@Test
	void tooLowIsNeverDetected() {
		assertEquals(-1, ticksToDetect(20, 400, echo(A, 10, 2.9, 0)));
		assertEquals(21, ticksToDetect(20, 400, echo(A, 10, 3, 0)), "exactly at the height counts");
	}

	@Test
	void dippingBelowStartsTheCountAgain() {
		for (int round = 0; round < 10; round++) {
			for (int i = 0; i < 20; i++) tick(20, echo(A, 10, 5, 0));
			assertTrue(tracks.contacts().isEmpty(), "never up for more than a second at a time");
			tick(20, echo(A, 10, 1, 0));
		}
		for (int i = 0; i < 20; i++) tick(20, echo(A, 10, 5, 0));
		tick(20); // no echo at all
		assertEquals(21, ticksToDetect(20, 100, echo(A, 10, 5, 0)));
	}

	@Test
	void theBeamPlotsWhereTheDroneWasWhenItPassed() {
		assertEquals(21, ticksToDetect(20, 100, echo(A, 10, 5, 0)));
		int moves = 0;
		float last = tracks.contacts().get(0).dx();
		for (int i = 0; i < 100; i++) {
			tick(20, echo(A, 11 + i, 5 + i, 0));
			float now = tracks.contacts().get(0).dx();
			if (now != last) moves++;
			last = now;
		}
		assertEquals(5, moves, "once per turn of the antenna");
	}

	@Test
	void aLostTrackCoastsForTwoSeconds() {
		ticksToDetect(20, 100, echo(A, 10, 5, 0));
		RadarTracks.Contact seen = tracks.contacts().get(0);
		for (int i = 0; i < RadarTracks.COAST_TICKS; i++) {
			tick(20);
			assertEquals(List.of(seen), tracks.contacts());
			assertTrue(tracks.hostile());
		}
		tick(20);
		assertTrue(tracks.contacts().isEmpty());
		assertFalse(tracks.hostile());
		assertEquals(21, ticksToDetect(20, 100, echo(A, 10, 5, 0)), "it has to be confirmed again");
	}

	@Test
	void aShortGapDoesntLoseAConfirmedTrack() {
		ticksToDetect(20, 100, echo(A, 10, 5, 0));
		for (int i = 0; i < 200; i++) {
			tick(20, i % 40 < 30 ? new RadarTracks.Echo[0] : new RadarTracks.Echo[] {echo(A, 10, 5, 0)});
			assertEquals(1, tracks.contacts().size());
		}
	}

	@Test
	void friendsShowButRaiseNoAlarm() {
		RadarTracks.Echo friend = new RadarTracks.Echo(A, 10, 5.4, -3, true);
		ticksToDetect(20, 100, friend);
		assertEquals(List.of(new RadarTracks.Contact(10, -3, 5, true)), tracks.contacts());
		assertFalse(tracks.hostile());
		for (int i = 0; i < 40; i++) tick(20, friend, echo(B, 0, 20, 30));
		assertEquals(2, tracks.contacts().size());
		assertTrue(tracks.hostile(), "someone else's drone next to a friend's");
		for (int i = 0; i <= RadarTracks.COAST_TICKS; i++) tick(20, friend);
		assertEquals(1, tracks.contacts().size());
		assertFalse(tracks.hostile());
	}

	/** Something that acts on an enemy needs to know how long it has been there, and whether the radar sees it right now. */
	@Test
	void enemiesSayHowLongAndWhetherTheyAreSeen() {
		ticksToDetect(20, 100, echo(A, 10, 5, 0));
		assertEquals(List.of(new RadarTracks.Enemy(A, 1, 0)), tracks.enemies(), "counted from when it shows");
		for (int i = 1; i <= 30; i++) {
			tick(20, echo(A, 10 + i, 5, 0));
			assertEquals(List.of(new RadarTracks.Enemy(A, 1 + i, 0)), tracks.enemies());
			assertTrue(tracks.enemies().get(0).seen());
		}
		// Out of sight: it stays an enemy while the track coasts, but it isn't seen.
		for (int i = 1; i <= RadarTracks.COAST_TICKS; i++) {
			tick(20);
			assertEquals(List.of(new RadarTracks.Enemy(A, 31 + i, i)), tracks.enemies());
			assertFalse(tracks.enemies().get(0).seen());
		}
		tick(20);
		assertTrue(tracks.enemies().isEmpty());
	}

	/** A friend that becomes an enemy (the radar's switch) has only just been found, however long it has been tracked. */
	@Test
	void theTimeAsAnEnemyStartsWhenItBecomesOne() {
		RadarTracks.Echo friend = new RadarTracks.Echo(A, 10, 5, 0, true);
		for (int i = 0; i < 100; i++) tick(20, friend);
		assertEquals(1, tracks.contacts().size());
		assertTrue(tracks.enemies().isEmpty());
		tick(20, echo(A, 10, 5, 0));
		assertEquals(1, tracks.enemies().get(0).tracked());
		tick(20, echo(A, 10, 5, 0));
		assertEquals(2, tracks.enemies().get(0).tracked());
		tick(20, friend);
		assertTrue(tracks.enemies().isEmpty());
		assertFalse(tracks.hostile());
		tick(20, echo(A, 10, 5, 0));
		assertEquals(1, tracks.enemies().get(0).tracked());
	}

	@Test
	void theSameDroneTwiceCountsOnce() {
		for (int i = 0; i < 20; i++) tick(20, echo(A, 10, 5, 0), echo(A, 10, 5, 0));
		assertTrue(tracks.contacts().isEmpty());
	}

	@Test
	void bearingsRunClockwiseFromNorth() {
		assertEquals(0, RadarTracks.bearing(0, -10), 1e-9);
		assertEquals(90, RadarTracks.bearing(10, 0), 1e-9);
		assertEquals(180, RadarTracks.bearing(0, 10), 1e-9);
		assertEquals(270, RadarTracks.bearing(-10, 0), 1e-9);
		assertEquals(0, RadarTracks.sweepDegrees(40), 1e-9);
		assertEquals(90, RadarTracks.sweepDegrees(45), 1e-9);
		// Every bearing is swept exactly once a turn, by the tick that starts where the drawn beam is.
		for (int deg = 1; deg < 360; deg += 7) {
			double dx = Math.sin(Math.toRadians(deg));
			double dz = -Math.cos(Math.toRadians(deg));
			int hits = 0;
			for (long t = 1000; t < 1000 + RadarTracks.SWEEP_TICKS; t++) {
				if (RadarTracks.swept(t, dx, dz)) {
					hits++;
					double from = RadarTracks.sweepDegrees(t);
					assertTrue(from - 1e-6 <= deg && deg < from + 360.0 / RadarTracks.SWEEP_TICKS + 1e-6, deg + " at " + from);
				}
			}
			assertEquals(1, hits, "bearing " + deg);
		}
	}
}
