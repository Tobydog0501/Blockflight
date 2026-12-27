package net.blockflight.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.Frame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** The parts of a drone that can be hit ({@link DroneHitboxes}), and the bounding box that asks them ({@link DroneBox}). */
class DroneHitboxesTest {
	private static final int FL = DroneState.FRONT_LEFT;
	private static final int FR = DroneState.FRONT_RIGHT;
	private static final int RL = DroneState.REAR_LEFT;
	private static final int RR = DroneState.REAR_RIGHT;
	private static final Quaterniond LEVEL = new Quaterniond();

	private static DroneHitboxes bare(Frame frame) {
		return DroneHitboxes.of(frame, null, 0, -1, 0);
	}

	private static DroneHitboxes.Box box(DroneHitboxes parts, int part) {
		return parts.boxes().stream().filter(b -> b.part() == part).findFirst().orElseThrow();
	}

	private static Vector3d middle(DroneHitboxes.Box b) {
		return new Vector3d((b.x0() + b.x1()) / 2, (b.y0() + b.y1()) / 2, (b.z0() + b.z1()) / 2);
	}

	private static Quaterniond anyAttitude(Random random) {
		return new Quaterniond(random.nextGaussian(), random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
	}

	/** Centimetres on a 5", from the quad's centre along the world's axes. */
	private static Vector3d cm(double x, double y, double z) {
		return new Vector3d(x / 100, y / 100, z / 100);
	}

	@Test
	void fivePartsThatDontOverlap() {
		for (Frame f : Frame.values()) {
			DroneHitboxes parts = bare(f);
			assertEquals(5, parts.boxes().size());
			for (int a = 0; a < 5; a++) {
				DroneHitboxes.Box p = parts.boxes().get(a);
				assertEquals(a - 1, p.part(), "the frame, then the props in DroneState's order");
				for (int b = a + 1; b < 5; b++) {
					DroneHitboxes.Box q = parts.boxes().get(b);
					assertTrue(p.x1() <= q.x0() || q.x1() <= p.x0() || p.z1() <= q.z0() || q.z1() <= p.z0(), f + ": parts " + a + " and " + b);
				}
			}
			assertTrue(middle(box(parts, FL)).x < 0 && middle(box(parts, FL)).z < 0, "front = -Z, left = -X");
			assertTrue(middle(box(parts, RR)).x > 0 && middle(box(parts, RR)).z > 0);
			assertEquals(box(parts, FR).x1() - box(parts, FL).x0(), DroneHitboxes.width(f), 1e-6);
			assertTrue(DroneHitboxes.width(f) < f.entityWidth, f + ": smaller than the room it needs");
		}
		assertEquals(0.296, DroneHitboxes.width(Frame.FIVE), 1e-6);
	}

	@Test
	void theFrameReachesAroundItsPayloadAndBrokenPropsAreGone() {
		DroneHitboxes.Box bare = box(bare(Frame.FIVE), DroneHitboxes.FRAME);
		for (WarheadType type : WarheadType.values()) {
			DroneHitboxes.Box small = box(DroneHitboxes.of(Frame.FIVE, type, 300, -1, 0), DroneHitboxes.FRAME);
			DroneHitboxes.Box big = box(DroneHitboxes.of(Frame.FIVE, type, 2400, -1, 0), DroneHitboxes.FRAME);
			assertTrue(small.y0() < bare.y0() && big.y0() < small.y0(), type + ": the heavier the warhead, the further down");
			assertTrue(big.z0() < bare.z0(), type + ": and it sticks out ahead");
			assertEquals(bare.y1(), big.y1(), 1e-12);
		}
		double empty = box(DroneHitboxes.of(Frame.FIVE, null, 0, 0, 0), DroneHitboxes.FRAME).y0();
		double loaded = box(DroneHitboxes.of(Frame.FIVE, null, 600, 2, 0), DroneHitboxes.FRAME).y0();
		assertTrue(empty < bare.y0() && loaded < empty, "a dropper hangs down, further with bombs in it");

		DroneHitboxes.Box spool = box(DroneHitboxes.of(Frame.FIVE, null, 0, -1, 0, true), DroneHitboxes.FRAME);
		assertTrue(spool.z1() > bare.z1() + 0.04 && spool.z0() == bare.z0(), "a fiber spool sticks out behind");

		DroneHitboxes damaged = DroneHitboxes.of(Frame.FIVE, null, 0, -1, 1 << FR | 1 << RL);
		assertEquals(3, damaged.boxes().size());
		assertTrue(damaged.boxes().stream().noneMatch(b -> b.part() == FR || b.part() == RL));
	}

	@Test
	void aShotHitsThePartItGoesThroughHoweverTheDroneIsTurned() {
		Random random = new Random(1);
		for (Frame f : Frame.values()) {
			DroneHitboxes parts = bare(f);
			for (int i = 0; i < 200; i++) {
				Quaterniond rot = anyAttitude(random);
				for (DroneHitboxes.Box b : parts.boxes()) {
					// Along the drone's own up axis there's only one part on any line.
					Vector3d from = rot.transform(middle(b).add(0, 2, 0));
					Vector3d to = rot.transform(middle(b).add(0, -2, 0));
					assertEquals(b.part(), parts.partOn(rot, from, to, 0));
					double t = parts.firstHit(rot, 0, from, to);
					assertEquals(2 - (b.y1() - b.y0()) / 2, t * 4, 1e-9, "at the part's surface");
					assertEquals(-1, parts.firstHit(rot, 0, from, new Vector3d(from).lerp(to, t - 0.01)), "and not before");
				}
			}
		}
	}

	@Test
	void theFirstPartCounts() {
		DroneHitboxes parts = bare(Frame.FIVE);
		assertEquals(FL, parts.partOn(LEVEL, cm(-300, 1, -8.5), cm(300, 1, -8.5), 0.35), "from the left");
		assertEquals(FR, parts.partOn(LEVEL, cm(300, 1, -8.5), cm(-300, 1, -8.5), 0.35), "from the right");
		assertEquals(DroneHitboxes.FRAME, parts.partOn(LEVEL, cm(-300, 1, 0), cm(300, 1, 0), 0.35), "between the props, at the body");
		DroneHitboxes withoutLeft = DroneHitboxes.of(Frame.FIVE, null, 0, -1, 1 << FL);
		assertEquals(FR, withoutLeft.partOn(LEVEL, cm(-300, 1, -8.5 - 3), cm(300, 1, -8.5 - 3), 0.35), "through where a prop was");
	}

	@Test
	void aNearMissHitsTheNearestPart() {
		DroneHitboxes parts = bare(Frame.FIVE);
		// Straight down ahead of the body, between the front props: 1.9 cm from the right one, 2.5 from the left, 3.5 from the body.
		Vector3d from = cm(0.3, 100, -12);
		Vector3d to = cm(0.3, -100, -12);
		assertEquals(-1, parts.firstHit(LEVEL, 0, from, to), "a gap is a gap");
		assertEquals(-1, parts.firstHit(LEVEL, 0.018, from, to));
		assertTrue(parts.firstHit(LEVEL, 0.02, from, to) > 0, "unless the shot is thick enough");
		assertEquals(DroneHitboxes.NONE, parts.partOn(LEVEL, from, to, 0.018));
		assertEquals(FR, parts.partOn(LEVEL, from, to, 0.35));
		assertEquals(FL, parts.partOn(LEVEL, cm(-0.3, 100, -12), cm(-0.3, -100, -12), 0.35));
		assertEquals(DroneHitboxes.FRAME, parts.partOn(LEVEL, cm(0, 100, -9), cm(0, -100, -9), 0.35), "right in front of the nose");
		assertEquals(DroneHitboxes.NONE, parts.partOn(LEVEL, cm(80, 100, 0), cm(80, -100, 0), 0.35), "far off");
		assertEquals(DroneHitboxes.NONE, parts.partOn(LEVEL, cm(0, 300, 0), cm(0, 100, 0), 0.35), "it hasn't got there yet");
	}

	@Test
	void theOuterBoxJustHoldsEverything() {
		Random random = new Random(2);
		for (int i = 0; i < 500; i++) {
			Quaterniond rot = anyAttitude(random);
			DroneHitboxes parts = DroneHitboxes.of(Frame.values()[i % 4], i % 3 == 0 ? null : WarheadType.values()[i % 3], 900, -1, random.nextInt(16));
			double[] bounds = parts.bounds(rot);
			double[] seen = {9, 9, 9, -9, -9, -9};
			for (DroneHitboxes.Box b : parts.boxes()) {
				for (int c = 0; c < 8; c++) {
					Vector3d corner = rot.transform(new Vector3d((c & 1) == 0 ? b.x0() : b.x1(), (c & 2) == 0 ? b.y0() : b.y1(), (c & 4) == 0 ? b.z0() : b.z1()));
					for (int a = 0; a < 3; a++) {
						seen[a] = Math.min(seen[a], corner.get(a));
						seen[a + 3] = Math.max(seen[a + 3], corner.get(a));
					}
				}
			}
			for (int a = 0; a < 6; a++) {
				assertEquals(seen[a], bounds[a], 1e-12);
			}
		}
	}

	@Test
	void minecraftFindsTheParts() {
		// On its side, nose to the north, left side up: the props are a wall across, the body sticks out to both sides.
		Quaterniond rot = new Quaterniond().rotateZ(-Math.PI / 2);
		DroneBox box = DroneBox.of(bare(Frame.FIVE), new Vec3(10, 70, -5), rot);
		assertEquals(10 - 0.015, box.minX, 1e-9);
		assertEquals(10 + 0.04, box.maxX, 1e-9);
		assertEquals(70 + 0.148, box.maxY, 1e-9);
		assertEquals(0.296, box.maxZ - box.minZ, 1e-9);

		Vec3 west = new Vec3(8, 70, -5);
		Vec3 east = new Vec3(12, 70, -5);
		assertEquals(10 - 0.015, box.clip(west, east).orElseThrow().x, 1e-9, "the belly");
		assertEquals(DroneHitboxes.FRAME, box.partOn(west, east, 0));
		Vec3 gap = new Vec3(0, 0, -0.12);
		assertTrue(((AABB) box).contains(new Vec3(10, 70, -5).add(gap)), "inside the outer box");
		assertTrue(box.clip(west.add(gap), east.add(gap)).isEmpty(), "but between the front props, where there's nothing");
		assertTrue(box.clip(west.add(0, 0.085, 0.085), east.add(0, 0.085, 0.085)).isPresent());
		assertEquals(RL, box.partOn(west.add(0, 0.085, 0.085), east.add(0, 0.085, 0.085), 0), "left is up");

		// An arrow is 0.3 thick.
		AABB thick = box.inflate(0.3);
		assertInstanceOf(DroneBox.class, thick);
		assertEquals(box.minX - 0.3, thick.minX, 1e-9);
		assertEquals(10 - 0.015 - 0.3, thick.clip(west, east).orElseThrow().x, 1e-9);
		assertTrue(thick.clip(west.add(gap), east.add(gap)).isPresent());
		assertTrue(thick.clip(west.add(0, 0.5, 0), east.add(0, 0.5, 0)).isEmpty());
		assertEquals(new Vec3(10, 70.2, -5), thick.clip(new Vec3(10, 70.2, -5), east).orElseThrow(), "it starts within its reach: a hit there");
		assertInstanceOf(DroneBox.class, thick.deflate(0.3));

		// A TaCZ bullet looks at the target like this (HitboxHelper.getFixedBoundingBox).
		AABB tacz = box.expandTowards(0, 0, 0).expandTowards(0, 0, 0).move(Vec3.ZERO);
		assertTrue(tacz.clip(west, east).isPresent());
		assertTrue(tacz.clip(west.add(gap), east.add(gap)).isEmpty());

		// Moved along, and as a plain box for whatever isn't a shot.
		AABB moved = box.move(1, 2, 3);
		assertEquals(11 - 0.015, moved.clip(west.add(1, 2, 3), east.add(1, 2, 3)).orElseThrow().x, 1e-9);
		assertTrue(moved.clip(west, east).isEmpty());
		assertFalse(box.inflate(0.1, 0.05, 0.1) instanceof DroneBox);
		assertFalse(box.expandTowards(0, -1, 0) instanceof DroneBox);
		assertEquals(box.minY - 1, box.expandTowards(0, -1, 0).minY, 1e-9);
	}

	@Test
	void arrowsBreakPropsAndTheRestChipsThem() {
		assertEquals(1, DroneHitboxes.propLoss(true, 2));
		assertEquals(0.7F, DroneHitboxes.propLoss(false, 7), 1e-6);
		assertEquals(0.1F, DroneHitboxes.propLoss(false, 0), 1e-6, "a snowball");
		assertEquals(1, DroneHitboxes.propLoss(false, 40));
		assertEquals(1, DroneHitboxes.propLoss(false, Float.NaN), "never a broken number");
	}
}
