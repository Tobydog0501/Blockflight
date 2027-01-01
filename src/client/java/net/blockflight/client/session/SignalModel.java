package net.blockflight.client.session;

import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Analog video link model. The range is capped by what the client has loaded around the pilot (render distance)
 * and by the server's limit; signal fades out towards the end of the range, and the blocks between the pilot and the
 * drone eat into it by what they're made of ({@link SignalBlocks}), along the cheapest path the signal can take,
 * straight or bent around them ({@link SignalPaths}); both by how good the drone's video transmitter is ({@link Vtx}).
 * Jammers cut both links regardless of the pilot's signal-loss setting; other drones on the same video channel only add
 * static to the picture.
 *
 * <p>With an Antenna Mast near the pilot the goggles have a second antenna, and take the picture from whichever gets it better.
 */
public final class SignalModel {
	/** What weakens the link the most. */
	public enum Cause { DISTANCE, BLOCKS, JAMMER }

	private double signal = 1;
	private double distance;
	private int range = 160;
	private boolean jammed;
	private double interference;
	private final SignalPaths.Search search = new SignalPaths.Search();
	private final SignalPaths.Search mastSearch = new SignalPaths.Search();
	private @Nullable Vec3 mast;
	private boolean overMast;
	private Cause cause = Cause.DISTANCE;
	/** How much better the other antenna has to be before the goggles switch to it. */
	private static final double SWITCH = 0.01;

	/**
	 * @param mastAntenna the goggles' second antenna, or null
	 * @param lossAmount 0..1: how strongly distance and terrain weaken the link (0 = perfect signal everywhere)
	 * @param failsafeAtEdge whether the link drops completely past the range limit
	 * @param broken the link is gone whatever else is so: the fiber has run out
	 * @param jam 0..1 from jammers (1 = no link at all)
	 * @param interference 0..1 static from other video transmitters on the same channel
	 * @param vtx the drone's video transmitter
	 */
	public void update(Level level, Vec3 pilotEye, @Nullable Vec3 mastAntenna, Vec3 drone, int serverRange, boolean obstruction, double lossAmount,
		boolean failsafeAtEdge, boolean broken, double jam, double interference, Vtx vtx) {
		range = rangeFor(serverRange);

		double dx = drone.x - pilotEye.x;
		double dz = drone.z - pilotEye.z;
		distance = Math.sqrt(dx * dx + dz * dz);
		double amount = Math.max(0, Math.min(1, lossAmount));
		double edge = vtx.edgeLoss(distance, range); // (counts from the pilot, also with a mast: it's the edge of what's loaded)
		double blocks = 0;
		boolean better = false;
		if (obstruction && distance < range && amount > 0) {
			// Past 1 / amount the picture is gone whatever else happens, so the search can stop there.
			SignalPaths.Field field = SignalBlocks.field(level);
			double own = SignalPaths.loss(field, vtx, pilotEye.x, pilotEye.y, pilotEye.z, drone.x, drone.y, drone.z, search, 1 / amount);
			if (mastAntenna != null && !mastAntenna.equals(mast)) mastSearch.reset();
			mast = mastAntenna;
			double other = mastAntenna == null || own <= 0 ? Double.POSITIVE_INFINITY
				: SignalPaths.loss(field, vtx, mastAntenna.x, mastAntenna.y, mastAntenna.z, drone.x, drone.y, drone.z, mastSearch, 1 / amount);
			better = overMast ? other < own + SWITCH : other < own - SWITCH;
			blocks = Math.min(own, other);
		}
		overMast = better;
		cause = jam > amount * Math.max(edge, blocks) ? Cause.JAMMER : distance < range && blocks > edge ? Cause.BLOCKS : Cause.DISTANCE;
		double target = Math.max(0, Math.min(1, 1 - amount * (edge + blocks)));
		target = Math.min(target, 1 - Math.max(0, Math.min(1, jam)));
		jammed = jam >= 0.999;
		boolean cut = (failsafeAtEdge && distance >= range) || jammed || broken;
		if (cut) {
			target = 0;
		}
		// Smooth so the picture doesn't flicker every tick.
		signal += (target - signal) * (target < signal ? 0.5 : 0.25);
		if (cut) {
			signal = 0;
		}
		this.interference += (Math.max(0, Math.min(1, interference)) - this.interference) * 0.3;
	}

	/** Usable range in blocks: what the client has loaded around the pilot, capped by the server. */
	public static int rangeFor(int serverRange) {
		int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
		return Math.max(24, Math.min(serverRange, (renderDistance - 1) * 16));
	}

	public void reset() {
		search.reset();
		mastSearch.reset();
		overMast = false;
		SignalBlocks.clearCache();
		signal = 1;
		interference = 0;
		jammed = false;
	}

	/** Jammers have cut the link completely. */
	public boolean jammed() {
		return jammed;
	}

	/** What takes the most of the signal now. */
	public Cause cause() {
		return cause;
	}

	/** The picture comes in over the Antenna Mast. */
	public boolean overMast() {
		return overMast;
	}

	/** How much snow the picture shows, 0..1: a weak link, plus video from others on the same channel. */
	public double staticLevel() {
		return Math.max(0, Math.min(1, 1 - signal + interference));
	}

	public double signal() {
		return signal;
	}

	public double distance() {
		return distance;
	}

	public int range() {
		return range;
	}

	public boolean lost() {
		return distance >= range;
	}
}
