package net.blockflight.client.session;

import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Analog video link model. The range is capped by what the client has loaded around the pilot (render distance)
 * and by the server's limit; signal fades out towards the end of the range, and the blocks between the pilot and the
 * drone eat into it by what they're made of ({@link SignalBlocks}), along the cheapest path the signal can take,
 * straight or bent around them ({@link SignalPaths}); both by how good the drone's video transmitter is ({@link Vtx}).
 * Jammers cut both links regardless of the pilot's signal-loss setting; other drones on the same video channel only add
 * static to the picture.
 */
public final class SignalModel {
	private double signal = 1;
	private double distance;
	private int range = 160;
	private boolean jammed;
	private double interference;
	private final SignalPaths.Search search = new SignalPaths.Search();

	/**
	 * @param lossAmount 0..1: how strongly distance and terrain weaken the link (0 = perfect signal everywhere)
	 * @param failsafeAtEdge whether the link drops completely past the range limit
	 * @param jam 0..1 from jammers (1 = no link at all)
	 * @param interference 0..1 static from other video transmitters on the same channel
	 * @param vtx the drone's video transmitter
	 */
	public void update(Level level, Vec3 pilotEye, Vec3 drone, int serverRange, boolean obstruction, double lossAmount, boolean failsafeAtEdge,
		double jam, double interference, Vtx vtx) {
		range = rangeFor(serverRange);

		double dx = drone.x - pilotEye.x;
		double dz = drone.z - pilotEye.z;
		distance = Math.sqrt(dx * dx + dz * dz);
		double amount = Math.max(0, Math.min(1, lossAmount));
		double loss = vtx.edgeLoss(distance, range);
		if (obstruction && distance < range && amount > 0) {
			// Past 1 / amount the picture is gone whatever else happens, so the search can stop there.
			loss += SignalPaths.loss(SignalBlocks.field(level), vtx, pilotEye.x, pilotEye.y, pilotEye.z, drone.x, drone.y, drone.z,
				search, 1 / amount);
		}
		double target = Math.max(0, Math.min(1, 1 - amount * loss));
		target = Math.min(target, 1 - Math.max(0, Math.min(1, jam)));
		jammed = jam >= 0.999;
		boolean cut = (failsafeAtEdge && distance >= range) || jammed;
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
		SignalBlocks.clearCache();
		signal = 1;
		interference = 0;
		jammed = false;
	}

	/** Jammers have cut the link completely. */
	public boolean jammed() {
		return jammed;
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
