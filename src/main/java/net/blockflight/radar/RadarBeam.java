package net.blockflight.radar;

import net.blockflight.physics.Frame;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.VoxelWalk;

/**
 * Whether a Drone Radar's beam gets an echo back from a drone. From the radar equation: the echo falls with the fourth
 * power of the distance, grows with the drone's radar cross section, and passes everything in between twice. So the
 * range goes with the square root of the drone's size, and {@code L} dB of blocks in the way divide it by 10^(L/20).
 */
public final class RadarBeam {
	/** Loss of the beam, one way, in dB per block of path through a block. */
	public interface Field {
		double dbPerBlock(int x, int y, int z);
	}

	/** Water at 10 GHz: opaque. */
	public static final double WATER_DB = 3000;
	/** The frame size the server's radar range is for (inches): the biggest one. */
	private static final double REFERENCE_INCHES = 10;

	private RadarBeam() {
	}

	/**
	 * One-way loss (dB) of a 10 GHz (X-band) beam through a full block. Solids from ITU-R P.2040's material table with
	 * its loss formula 1636 x conductivity / sqrt(permittivity) dB/m: concrete, medium dry ground, wood, glass. Leaves
	 * from Weissberger's foliage model (about 1 dB/m).
	 */
	public static double db(RfMaterial material) {
		return switch (material) {
			case NONE -> 0;
			case PLANT -> 1;
			case GLASS -> 51;
			case WOOD -> 64;
			case STONE -> 200;
			case SOIL -> 700;
			case METAL -> 100_000;
		};
	}

	/** How far this frame is seen, as a part of the radar's range (which is for the 10"). */
	public static double sizeFactor(Frame frame) {
		double inches = switch (frame) {
			case THREE -> 3;
			case FIVE -> 5;
			case SEVEN -> 7;
			case TEN -> 10;
		};
		return Math.sqrt(inches / REFERENCE_INCHES);
	}

	/** Whether a radar at a with this range gets an echo from a drone of this size at b. */
	public static boolean sees(Field field, double range, Frame frame, double ax, double ay, double az, double bx, double by, double bz) {
		double reach = range * sizeFactor(frame);
		double dx = bx - ax;
		double dy = by - ay;
		double dz = bz - az;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist > reach) {
			return false;
		}
		if (dist < 1e-6) {
			return true;
		}
		// What the blocks on the way may take before the echo is too weak.
		double budget = 20 * Math.log10(reach / dist);
		VoxelWalk w = new VoxelWalk(ax, ay, az, dx / dist, dy / dist, dz / dist);
		double loss = 0;
		while (true) {
			loss += field.dbPerBlock(w.x, w.y, w.z) * (Math.min(w.exit, dist) - w.enter);
			if (loss > budget) {
				return false;
			}
			if (w.exit >= dist) {
				return true;
			}
			w.next();
		}
	}
}
