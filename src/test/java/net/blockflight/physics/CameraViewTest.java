package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** What's in a drone's picture, and where. */
class CameraViewTest {
	private static final double ASPECT = CameraView.ASPECT;

	@Test
	void theMiddleAndTheEdges() {
		CameraView north = new CameraView(new Quaterniond(), 90, ASPECT);
		Vector3d p = new Vector3d();
		north.project(0, 0, -10, p);
		assertEquals(0, p.x, 1e-9);
		assertEquals(0, p.y, 1e-9);
		assertEquals(10, p.z, 1e-9);
		// 90 degrees wide: as far to the side as ahead is the edge. Up and down it's less, as the picture is wider than high.
		assertEquals(1, north.project(10, 0, -10, p).x, 1e-9);
		assertEquals(-1, north.project(-10, 0, -10, p).x, 1e-9);
		assertEquals(1, north.project(0, 10 / ASPECT, -10, p).y, 1e-9);
		assertTrue(north.shows(9.9, 0, -10) && north.shows(0, -5.6, -10));
		assertFalse(north.shows(10.1, 0, -10) || north.shows(0, 5.7, -10));
		assertFalse(north.shows(0, 0, 10), "behind it");
		assertFalse(north.shows(0, 0, 0), "in the camera itself");
	}

	@Test
	void itTurnsWithTheCamera() {
		CameraView east = new CameraView(new Quaterniond().rotateY(Math.toRadians(-90)), 110, ASPECT);
		assertTrue(east.shows(10, 0, 0));
		assertFalse(east.shows(0, 0, -10) || east.shows(-10, 0, 0));
		// Tilted up by 30 degrees, what's on its level is in the lower half.
		Vector3d p = new CameraView(new Quaterniond().rotateX(Math.toRadians(30)), 110, ASPECT).project(0, 0, -10, new Vector3d());
		assertTrue(p.y < -0.5 && p.y > -1, "" + p.y);
	}

	@Test
	void straightDown() {
		// Banked and pitched, the camera under it still looks straight down, with the heading at the top of the picture.
		Quaterniond drone = new Quaterniond().rotateY(Math.toRadians(-90)).rotateX(Math.toRadians(-40)).rotateZ(Math.toRadians(25));
		CameraView down = new CameraView(CameraView.down(drone), 110, ASPECT);
		Vector3d below = down.project(0, -20, 0, new Vector3d());
		assertEquals(0, below.x, 1e-9);
		assertEquals(0, below.y, 1e-9);
		Vector3d ahead = down.project(5, -20, 0, new Vector3d());
		assertTrue(ahead.y > 0.2 && Math.abs(ahead.x) < 0.06, "it flies east: " + ahead);
		assertFalse(down.shows(30, 0, 0));
	}
}
