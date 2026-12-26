package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FilmZoomTest {
	private static final double DT = 1 / 60.0;
	private static final double ASPECT = 16 / 9.0;
	private static final double FIVE_INCH = 0.3;

	/** How wide a drone is in a 1080p picture (pixels). */
	private static double pixels(double width, double distance, double fov) {
		return 1920 * width / (2 * distance * Math.tan(Math.toRadians(fov) / 2) * ASPECT);
	}

	private static double after(FilmZoom zoom, double seconds, double distance, boolean hidden) {
		double fov = 0;
		for (double t = 0; t < seconds; t += DT) fov = zoom.next(70, ASPECT, distance, FIVE_INCH, hidden, DT);
		return fov;
	}

	@Test
	void theDroneStaysAsBig() {
		for (double usual : new double[] {50, 70, 110}) {
			for (double width : new double[] {0.19, FIVE_INCH, 0.56}) {
				for (double distance : new double[] {20, 60, 100}) {
					double fov = new FilmZoom().next(usual, ASPECT, distance, width, false, DT);
					assertEquals(48, pixels(width, distance, fov), 0.01, width + " wide at " + distance + " blocks, usual field of view " + usual);
				}
			}
		}
	}

	@Test
	void upCloseThereIsNoZoom() {
		assertEquals(70, new FilmZoom().next(70, ASPECT, 2, FIVE_INCH, false, DT), 1e-9);
		assertEquals(70, new FilmZoom().fov(70), 1e-9, "nor before the first picture");
	}

	@Test
	void itHasAnEnd() {
		assertEquals(FilmZoom.LEAST_FOV, new FilmZoom().next(70, ASPECT, 400, FIVE_INCH, false, DT), 1e-9);
		assertTrue(new FilmZoom().next(70, ASPECT, 155, FIVE_INCH, false, DT) > FilmZoom.LEAST_FOV);
	}

	@Test
	void followsADroneThatFliesAway() {
		FilmZoom zoom = new FilmZoom();
		double last = 70;
		for (double d = 3; d < 100; d += 20 * DT) {
			double fov = zoom.next(70, ASPECT, d, FIVE_INCH, false, DT);
			assertTrue(fov <= last + 1e-9 && last / fov < 1.08, "smoothly, but it went from " + last + " to " + fov);
			last = fov;
		}
		assertEquals(48, pixels(FIVE_INCH, 100, after(zoom, 4, 100, false)), 0.5);
	}

	@Test
	void zoomsOutWhileSomethingHidesIt() {
		FilmZoom zoom = new FilmZoom();
		double in = zoom.next(70, ASPECT, 80, FIVE_INCH, false, DT);
		assertEquals(in, after(zoom, 0.5, 80, true), 1e-6, "passing behind a tree changes nothing");
		assertEquals(in, after(zoom, 0.5, 80, false), 1e-6);
		assertTrue(after(zoom, 5, 80, true) > 69, "but a hill does");
		assertEquals(in, after(zoom, 6, 80, false), 0.01, "and it zooms in again");
	}
}
