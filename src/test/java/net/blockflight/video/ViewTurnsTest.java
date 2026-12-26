package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ViewTurnsTest {
	/** What a recording got: the pictures of each view, the video frames they were for, and the most pictures drawn before one screen frame. */
	private static final class Filmed {
		final int[] pictures;
		final long[] last;
		/** The longest any view went without a new picture, in video frames. */
		long longestGap;
		int mostAtOnce;

		Filmed(int views) {
			pictures = new int[views];
			last = new long[views];
		}
	}

	/** Runs a screen at {@code fps} from {@code from} to {@code to} seconds with every view to be drawn. */
	private static Filmed film(ViewTurns turns, int views, int videoFps, double from, double to, double fps) {
		Filmed f = new Filmed(views);
		Arrays.fill(f.last, (long) (from * videoFps));
		boolean[] all = new boolean[views];
		Arrays.fill(all, true);
		for (long k = (long) Math.ceil(from * fps); k < to * fps; k++) {
			double now = k / fps + 1e-6;
			int[] next = turns.next(now, all);
			f.mostAtOnce = Math.max(f.mostAtOnce, next.length);
			long slot = (long) (now * videoFps);
			for (int v : next) {
				turns.drew(v, now);
				f.pictures[v]++;
				f.longestGap = Math.max(f.longestGap, slot - f.last[v]);
				f.last[v] = slot;
			}
		}
		return f;
	}

	@Test
	void everyViewGetsAPictureForEveryVideoFrame() {
		for (double screen : new double[] {60, 75, 100, 144, 165, 240}) {
			for (int views = 1; views <= 3; views++) {
				ViewTurns turns = new ViewTurns(views, 60, 240);
				film(turns, views, 60, 0, 2, screen); // until it knows how fast the screen is
				Filmed f = film(turns, views, 60, 2, 12, screen);
				for (int n : f.pictures) {
					assertTrue(n >= 595 && n <= 601, views + " views on a " + screen + " fps screen: " + Arrays.toString(f.pictures) + " pictures in 10 s");
				}
				assertFalse(turns.reduced());
			}
		}
	}

	@Test
	void aFastScreenSpreadsThePicturesOut() {
		ViewTurns turns = new ViewTurns(2, 60, 240);
		film(turns, 2, 60, 0, 2, 144);
		assertEquals(1, film(turns, 2, 60, 2, 6, 144).mostAtOnce, "at 144 fps two views never have to share a screen frame");
		turns = new ViewTurns(2, 60, 240);
		film(turns, 2, 60, 0, 2, 60);
		assertEquals(2, film(turns, 2, 60, 2, 6, 60).mostAtOnce, "at 60 fps they always do");
	}

	@Test
	void theVideosGiveWayWhenTheScreenIsTooSlow() {
		ViewTurns turns = new ViewTurns(2, 60, 240);
		film(turns, 2, 60, 0, 2.5, 40);
		assertFalse(turns.reduced(), "not at once");
		film(turns, 2, 60, 2.5, 3.5, 40);
		assertTrue(turns.reduced(), "a screen at 40 fps for more than 2 s is too slow");
		// Now that there is less to draw, the screen is faster.
		Filmed f = film(turns, 2, 60, 4, 14, 90);
		assertEquals(1, f.mostAtOnce);
		for (int n : f.pictures) assertTrue(n >= 298 && n <= 301, "30 pictures a second from then on: " + Arrays.toString(f.pictures) + " in 10 s");
		assertTrue(f.longestGap <= 3, "evenly spaced, but a view waited " + f.longestGap + " video frames");
		assertTrue(turns.reduced(), "until the recording ends");
	}

	@Test
	void aVerySlowScreenSharesItOut() {
		ViewTurns turns = new ViewTurns(2, 60, 240);
		film(turns, 2, 60, 0, 5, 40);
		Filmed f = film(turns, 2, 60, 5, 15, 40);
		assertEquals(1, f.mostAtOnce, "never more than one per screen frame");
		assertEquals(400, f.pictures[0] + f.pictures[1], 2);
		assertTrue(Math.abs(f.pictures[0] - f.pictures[1]) <= 2, "both get as many: " + Arrays.toString(f.pictures));
	}

	@Test
	void theOthersGoOnWhenOneViewFails() {
		ViewTurns turns = new ViewTurns(3, 60, 240);
		boolean[] all = {true, true, true};
		assertArrayEquals(new int[] {0, 1, 2}, turns.next(0.001, all));
		turns.drew(0, 0.001);
		turns.drew(2, 0.001);
		assertArrayEquals(new int[] {}, turns.keep(new boolean[] {true, false, true}).next(0.002, new boolean[] {true, true}), "both have theirs");
		assertArrayEquals(new int[] {0}, turns.keep(new boolean[] {false, true, true}).next(0.002, new boolean[] {true, true}), "the second one hasn't");

		film(turns, 3, 60, 0.1, 4, 40);
		assertTrue(turns.reduced());
		turns = turns.keep(new boolean[] {true, false, true});
		assertTrue(turns.reduced(), "what gave way stays that way until the recording ends");
		Filmed f = film(turns, 2, 60, 4, 14, 90);
		assertEquals(1, f.mostAtOnce);
		for (int n : f.pictures) assertTrue(n >= 298 && n <= 301, Arrays.toString(f.pictures));
	}

	@Test
	void aScreenThatIsLimitedIsNotTooSlow() {
		ViewTurns turns = new ViewTurns(2, 60, 30);
		Filmed f = film(turns, 2, 60, 0, 10, 29.7);
		assertFalse(turns.reduced(), "30 fps is all the player wants");
		for (int n : f.pictures) assertEquals(297, n, 3, "every view gets a picture with every screen frame: " + Arrays.toString(f.pictures));
		film(turns, 2, 60, 10, 14, 20);
		assertTrue(turns.reduced(), "but 20 of 30 is too slow");
	}

	@Test
	void hitchesAndTheStartDontCount() {
		ViewTurns turns = new ViewTurns(1, 60, 240);
		boolean[] one = {true};
		double now = 0;
		// Encoders starting: a slow first second.
		for (; now < 1; now += 0.1) turns.next(now, one);
		// Then fast, but frozen for a second now and then.
		for (int k = 0; k < 2000; k++) {
			now += k % 100 == 99 ? 1 : 1 / 120.0;
			turns.next(now, one);
		}
		assertFalse(turns.reduced());
	}

	@Test
	void aSlowScreenWithNothingExtraToDrawIsNotTheVideosFault() {
		ViewTurns turns = new ViewTurns(2, 60, 240);
		for (double now = 0; now < 10; now += 1 / 20.0) assertEquals(0, turns.next(now, new boolean[2]).length);
		assertFalse(turns.reduced());
	}

	@Test
	void aThirtyFpsVideoKeepsItsFrameRate() {
		ViewTurns turns = new ViewTurns(2, 30, 240);
		film(turns, 2, 30, 0, 5, 40);
		assertFalse(turns.reduced(), "30 pictures a second is all it has");
		Filmed f = film(turns, 2, 30, 5, 15, 70);
		for (int n : f.pictures) assertTrue(n >= 298 && n <= 301, Arrays.toString(f.pictures));
		assertEquals(1, f.mostAtOnce, "but only one per screen frame now");
	}

	@Test
	void whatTheScreenShowsIsLeftOut() {
		ViewTurns turns = new ViewTurns(3, 60, 240);
		assertArrayEquals(new int[] {1, 2}, turns.next(0.001, new boolean[] {false, true, true}));
		turns.drew(1, 0.001);
		turns.drew(2, 0.004);
		// The one on the screen changes: the view that has had no picture yet comes first.
		int[] next = turns.next(0.018, new boolean[] {true, false, true});
		assertEquals(0, next[0]);
	}

	@Test
	void aPictureThatTookLongCountsForWhenItWasTaken() {
		ViewTurns turns = new ViewTurns(2, 60, 240);
		boolean[] both = {true, true};
		assertArrayEquals(new int[] {0, 1}, turns.next(0.001, both));
		turns.drew(0, 0.001);
		turns.drew(1, 0.035); // two video frames later
		assertArrayEquals(new int[] {0}, turns.next(0.040, both), "the second one has its picture for this video frame already");
	}
}
