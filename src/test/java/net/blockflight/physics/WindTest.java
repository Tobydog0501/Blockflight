package net.blockflight.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class WindTest {
	@Test
	void sameTimeAndPlaceSameWind() {
		Vector3d a = Wind.at(123456.5, 10, -40, 12, 1, 1, 0.5, new Vector3d());
		Vector3d b = Wind.at(123456.5, 10, -40, 12, 1, 1, 0.5, new Vector3d());
		assertEquals(a, b);
		assertTrue(a.length() > 0.1);
	}

	@Test
	void calmWhenOffOrOnTheGround() {
		assertEquals(0, Wind.at(5000, 0, 0, 12, 1, 0, 0.5, new Vector3d()).length());
		assertEquals(0, Wind.at(5000, 0, 0, 0.1, 1, 1, 0.5, new Vector3d()).length());
	}

	@Test
	void strongerHigherUp() {
		assertEquals(1.0, Wind.heightFactor(10), 1e-9);
		assertEquals(0.34, Wind.heightFactor(1), 0.02);
		assertEquals(1.46, Wind.heightFactor(50), 0.02);
		assertEquals(1.8, Wind.heightFactor(1000), 1e-9);
		double low = Wind.at(9000, 0, 0, 2, 1, 1, 0, new Vector3d()).length();
		double high = Wind.at(9000, 0, 0, 40, 1, 1, 0, new Vector3d()).length();
		assertTrue(high > low * 2, low + " -> " + high);
	}

	@Test
	void weatherMakesItWindier() {
		assertEquals(1.0, Wind.weatherFactor(0, 0), 1e-9);
		assertEquals(1.6, Wind.weatherFactor(1, 0), 1e-9);
		assertEquals(2.5, Wind.weatherFactor(1, 1), 1e-9);
		double clear = Wind.at(777, 0, 0, 10, Wind.weatherFactor(0, 0), 1, 0, new Vector3d()).length();
		double storm = Wind.at(777, 0, 0, 10, Wind.weatherFactor(1, 1), 1, 0, new Vector3d()).length();
		assertEquals(clear * 2.5, storm, 1e-9);
	}

	@Test
	void averagesAboutTheBaseSpeedAndGusts() {
		double sum = 0;
		double min = Double.MAX_VALUE;
		double max = 0;
		int n = 0;
		for (double t = 0; t < 24000 * 20; t += 97) {
			double v = Wind.at(t, 0, 0, 10, 1, 1, 0.5, new Vector3d()).length();
			sum += v;
			min = Math.min(min, v);
			max = Math.max(max, v);
			n++;
		}
		double mean = sum / n;
		assertEquals(Wind.BASE_SPEED, mean, 0.8, "mean over 20 days");
		assertTrue(max > min * 3, "it varies: " + min + ".." + max);
	}

	@Test
	void changesSmoothly() {
		Vector3d a = Wind.at(30000, 0, 0, 10, 1, 1, 1, new Vector3d());
		Vector3d b = Wind.at(30001, 0, 0, 10, 1, 1, 1, new Vector3d());
		assertTrue(a.distance(b) < 0.3, "one tick apart: " + a.distance(b));
		assertNotEquals(a, Wind.at(30000 + 24000 * 3.5, 0, 0, 10, 1, 1, 1, new Vector3d()));
	}

	@Test
	void windPushesAFallingQuad() {
		DroneProfile p = Presets.freestyle5();
		p.batteryEnabled = false;
		DroneState s = new DroneState();
		s.pos.set(0, 1000, 0);
		FlightInput in = new FlightInput();
		in.wind.set(8, 0, 0);
		DronePhysics phys = new DronePhysics(2);
		for (int i = 0; i < 500 * 20; i++) {
			phys.step(s, in, p, Collider.NONE);
		}
		assertEquals(8, s.vel.x, 0.5, "drifts with the wind");
	}
}
