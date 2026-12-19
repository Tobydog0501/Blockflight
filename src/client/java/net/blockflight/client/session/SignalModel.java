package net.blockflight.client.session;

import net.blockflight.physics.Vtx;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Analog video link model. The range is capped by what the client has loaded around the pilot (render distance)
 * and by the server's limit; signal fades out towards the end of the range, and solid blocks between the pilot and
 * the drone eat into it, both by how good the drone's video transmitter is ({@link Vtx}). Jammers cut both links regardless of the pilot's signal-loss setting; other drones on the
 * same video channel only add static to the picture.
 */
public final class SignalModel {
	private double signal = 1;
	private double distance;
	private int range = 160;
	private boolean jammed;
	private double interference;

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
		double loss = vtx.edgeLoss(distance, range);
		if (obstruction && distance < range) {
			loss += vtx.obstructionLoss(solidSamples(level, pilotEye, drone));
		}
		double target = Math.max(0, Math.min(1, 1 - Math.max(0, Math.min(1, lossAmount)) * loss));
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

	/** Solid blocks sampled on the line from a to b (one sample per 0.75 blocks, each block once). */
	private static int solidSamples(Level level, Vec3 a, Vec3 b) {
		double len = a.distanceTo(b);
		int samples = (int) Math.min(96, Math.ceil(len / 0.75));
		if (samples <= 1) return 0;
		int solid = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos last = null;
		for (int i = 1; i < samples; i++) {
			double t = i / (double) samples;
			pos.set(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
			if (pos.equals(last)) continue;
			last = pos.immutable();
			//? if >=1.21.11 {
			if (level.getBlockState(pos).isSolidRender()) solid++;
			//?} else {
			/*if (level.getBlockState(pos).isSolidRender(level, pos)) solid++;
			*///?}
		}
		return solid;
	}

	public void reset() {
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
