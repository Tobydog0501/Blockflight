package net.blockflight.radar;

import net.blockflight.physics.Frame;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.VoxelWalk;
import org.jspecify.annotations.Nullable;

/**
 * Whether a Drone Radar's beam gets an echo back from a drone. From the radar equation: the echo falls with the fourth
 * power of the distance, grows with the drone's radar cross section, and passes everything in between twice. So the
 * range goes with the square root of the drone's size, and {@code L} dB of blocks in the way divide it by 10^(L/20).
 *
 * <p>The beam is as wide as the antenna at one end and the drone at the other, close to its real width (the first
 * Fresnel zone) at these distances. It's traced as {@value #RAYS} rays across that width, whose fields add up: with half of
 * them covered, the range is half, the 6 dB that diffraction theory gives level with an edge. Bending further round
 * edges is left out: at 3 cm wavelength, one block behind an edge there's next to nothing left.
 */
public final class RadarBeam {
	/** The world as the beam sees it: what's in a block's place, or null for nothing. */
	public interface Field {
		@Nullable Cell cell(int x, int y, int z);
	}

	/**
	 * What a block does to the beam, one way: {@code db} per block of path through its solid parts, {@code crossingDb}
	 * once when the beam meets them at all (bars and grates, which it passes through the gaps of), and
	 * {@code fluidDb} per block of path through the fluid in it, which stands {@code fluidHeight} high. {@code boxes} are
	 * the solid parts: x0, y0, z0, x1, y1, z1 of each, within the block.
	 */
	public record Cell(double db, double crossingDb, double[] boxes, double fluidDb, double fluidHeight) {
		private static final double[] FULL = {0, 0, 0, 1, 1, 1};

		/** A full cube of a material. */
		public static Cell full(double db) {
			return new Cell(db, 0, FULL, 0, 0);
		}
	}

	/** Water at 10 GHz: opaque. */
	public static final double WATER_DB = 3000;
	/** Ice is nearly clear: its loss tangent is about 1/3000. */
	public static final double ICE_DB = 0.5;
	/** Iron and copper bars: 55 % open (their texture), and the gaps are far wider than the 3 cm wavelength. */
	public static final double BARS_DB = openDb(0.55);
	/** A copper grate: 30 % open, through its front and its back. */
	public static final double GRATE_DB = 2 * openDb(0.30);

	/** The frame size the server's radar range is for (inches): the biggest one. */
	private static final double REFERENCE_INCHES = 10;
	/** The antenna panel (blocks), as RadarRenderer draws it. */
	private static final double ANTENNA_WIDTH = 14 / 16.0;
	private static final double ANTENNA_HEIGHT = 7 / 16.0;
	/** A 3 x 3 bundle. */
	private static final int RAYS = 9;
	/** A ray that lost this much (dB) adds nothing. */
	private static final double DEAD_DB = 60;

	private RadarBeam() {
	}

	/** Loss (dB) of a metal sheet with this part of it open: the field that gets through is that part of the whole. */
	private static double openDb(double open) {
		return -20 * Math.log10(open);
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

	/** Whether a radar with its antenna's center at a, and this range, gets an echo from a drone of this size at b. */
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
		dx /= dist;
		dy /= dist;
		dz /= dist;
		// Across the beam: p level, u up (square to both).
		double flat = Math.sqrt(dx * dx + dz * dz);
		double px = flat < 1e-6 ? 1 : -dz / flat;
		double pz = flat < 1e-6 ? 0 : dx / flat;
		double ux = -pz * dy;
		double uy = pz * dx - px * dz;
		double uz = px * dy;
		// The part of the field that gets through is what's left of the range, so it must be at least dist / reach.
		double needed = RAYS * dist / reach - 1e-9;
		double sum = 0;
		for (int i = 0; i < RAYS; i++) {
			int n = (i + RAYS / 2) % RAYS; // the middle one first
			double across = (n % 3 - 1) / 3.0;
			double up = (n / 3 - 1) / 3.0;
			double a = across * ANTENNA_WIDTH;
			double au = up * ANTENNA_HEIGHT;
			double b = across * frame.entityWidth;
			double bu = up * frame.entityHeight;
			sum += ray(field, ax + px * a + ux * au, ay + uy * au, az + pz * a + uz * au,
				bx + px * b + ux * bu, by + uy * bu, bz + pz * b + uz * bu);
			if (sum >= needed) {
				return true;
			}
			if (sum + RAYS - 1 - i < needed) {
				return false;
			}
		}
		return false;
	}

	/** The part of the field (0..1) one ray keeps from a to b. */
	static double ray(Field field, double ax, double ay, double az, double bx, double by, double bz) {
		double dx = bx - ax;
		double dy = by - ay;
		double dz = bz - az;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist < 1e-6) {
			return 1;
		}
		dx /= dist;
		dy /= dist;
		dz /= dist;
		VoxelWalk w = new VoxelWalk(ax, ay, az, dx, dy, dz);
		double loss = 0;
		while (true) {
			Cell c = field.cell(w.x, w.y, w.z);
			if (c != null) {
				double ox = ax - w.x;
				double oy = ay - w.y;
				double oz = az - w.z;
				double to = Math.min(w.exit, dist);
				double solid = 0;
				double[] b = c.boxes;
				for (int i = 0; i + 5 < b.length; i += 6) {
					solid += chord(ox, oy, oz, dx, dy, dz, w.enter, to, b[i], b[i + 1], b[i + 2], b[i + 3], b[i + 4], b[i + 5]);
				}
				loss += c.db * solid + (solid > 0 ? c.crossingDb : 0);
				if (c.fluidDb > 0) {
					loss += c.fluidDb * chord(ox, oy, oz, dx, dy, dz, w.enter, to, 0, 0, 0, 1, c.fluidHeight, 1);
				}
				if (loss > DEAD_DB) {
					return 0;
				}
			}
			if (w.exit >= dist) {
				return loss == 0 ? 1 : Math.pow(10, -loss / 20);
			}
			w.next();
		}
	}

	/** How much of the ray o + t d, t in from..to, is inside a box. */
	private static double chord(double ox, double oy, double oz, double dx, double dy, double dz, double from, double to,
		double x0, double y0, double z0, double x1, double y1, double z1) {
		if (dx != 0) {
			double p = (x0 - ox) / dx;
			double q = (x1 - ox) / dx;
			from = Math.max(from, Math.min(p, q));
			to = Math.min(to, Math.max(p, q));
		} else if (ox < x0 || ox > x1) {
			return 0;
		}
		if (dy != 0) {
			double p = (y0 - oy) / dy;
			double q = (y1 - oy) / dy;
			from = Math.max(from, Math.min(p, q));
			to = Math.min(to, Math.max(p, q));
		} else if (oy < y0 || oy > y1) {
			return 0;
		}
		if (dz != 0) {
			double p = (z0 - oz) / dz;
			double q = (z1 - oz) / dz;
			from = Math.max(from, Math.min(p, q));
			to = Math.min(to, Math.max(p, q));
		} else if (oz < z0 || oz > z1) {
			return 0;
		}
		return Math.max(0, to - from);
	}
}
