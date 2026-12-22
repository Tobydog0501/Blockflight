package net.blockflight.physics;

import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Solid boxes that collide the way Minecraft's block shapes do: up and down first, then the longer sideways move. A move
 * under 1e-7 is no move, and a face the box is already more than 1e-7 past doesn't stop it.
 */
final class BoxWorld implements Collider {
	private static final double EPSILON = 1e-7;
	private final List<double[]> boxes = new ArrayList<>();

	BoxWorld add(double x0, double y0, double z0, double x1, double y1, double z1) {
		boxes.add(new double[] {x0, y0, z0, x1, y1, z1});
		return this;
	}

	@Override
	public Vector3d collide(Vector3d c, Vector3dc half, Vector3d d, Vector3d out) {
		double[] at = new double[6];
		for (int a = 0; a < 3; a++) {
			at[a] = c.get(a) - half.get(a);
			at[a + 3] = c.get(a) + half.get(a);
		}
		boolean near = false;
		for (double[] b : boxes) {
			boolean over = true;
			for (int a = 0; a < 3; a++) {
				over &= b[a] < at[a + 3] + Math.max(0, d.get(a)) && b[a + 3] > at[a] + Math.min(0, d.get(a));
			}
			near |= over;
		}
		if (!near) return out.set(d);
		double[] moved = new double[3];
		int[] order = Math.abs(d.x) < Math.abs(d.z) ? new int[] {1, 2, 0} : new int[] {1, 0, 2};
		for (int a : order) {
			moved[a] = d.get(a) == 0 ? 0 : sweep(a, at, d.get(a));
			at[a] += moved[a];
			at[a + 3] += moved[a];
		}
		return out.set(moved[0], moved[1], moved[2]);
	}

	private double sweep(int a, double[] at, double d) {
		int p = (a + 1) % 3;
		int q = (a + 2) % 3;
		for (double[] b : boxes) {
			if (Math.abs(d) < EPSILON) return 0;
			if (at[p] + EPSILON >= b[p + 3] || at[p + 3] - EPSILON <= b[p] || at[q] + EPSILON >= b[q + 3] || at[q + 3] - EPSILON <= b[q]) continue;
			if (d > 0 && b[a] - at[a + 3] >= -EPSILON) d = Math.min(d, b[a] - at[a + 3]);
			if (d < 0 && b[a + 3] - at[a] <= EPSILON) d = Math.max(d, b[a + 3] - at[a]);
		}
		return Math.abs(d) < EPSILON ? 0 : d;
	}

	@Override
	public boolean inWater(Vector3d c) {
		return false;
	}

	/** How deep the box is in the solid box it overlaps most (0 = in none). */
	double depth(Vector3dc c, Vector3dc half) {
		double worst = 0;
		for (double[] b : boxes) {
			double shallowest = Double.MAX_VALUE;
			for (int a = 0; a < 3; a++) {
				shallowest = Math.min(shallowest, Math.min(b[a + 3] - (c.get(a) - half.get(a)), c.get(a) + half.get(a) - b[a]));
			}
			worst = Math.max(worst, shallowest);
		}
		return worst;
	}
}
