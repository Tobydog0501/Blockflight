package net.blockflight.client.session;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Analog video link model. The range is capped by what the client has loaded around the pilot (render distance)
 * and by the server's limit; signal fades out over the last 25% of range, and solid blocks between the pilot and
 * the drone eat into it.
 */
public final class SignalModel {
	private double signal = 1;
	private double distance;
	private int range = 160;

	/**
	 * @param lossAmount 0..1: how strongly distance and terrain weaken the link (0 = perfect signal everywhere)
	 * @param failsafeAtEdge whether the link drops completely past the range limit
	 */
	public void update(Level level, Vec3 pilotEye, Vec3 drone, int serverRange, boolean obstruction, double lossAmount, boolean failsafeAtEdge) {
		range = rangeFor(serverRange);

		double dx = drone.x - pilotEye.x;
		double dz = drone.z - pilotEye.z;
		distance = Math.sqrt(dx * dx + dz * dz);
		double loss = smoothstep(range * 0.75, range, distance);
		if (obstruction && distance < range) {
			loss += obstructionLoss(level, pilotEye, drone);
		}
		double target = Math.max(0, Math.min(1, 1 - Math.max(0, Math.min(1, lossAmount)) * loss));
		boolean cut = failsafeAtEdge && distance >= range;
		if (cut) {
			target = 0;
		}
		// Smooth so the picture doesn't flicker every tick.
		signal += (target - signal) * (target < signal ? 0.5 : 0.25);
		if (cut) {
			signal = 0;
		}
	}

	/** Usable range in blocks: what the client has loaded around the pilot, capped by the server. */
	public static int rangeFor(int serverRange) {
		int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
		return Math.max(24, Math.min(serverRange, (renderDistance - 1) * 16));
	}

	private static double obstructionLoss(Level level, Vec3 a, Vec3 b) {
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
			if (level.getBlockState(pos).isSolidRender()) solid++;
		}
		return Math.min(0.6, solid * 0.035);
	}

	private static double smoothstep(double e0, double e1, double x) {
		double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
		return t * t * (3 - 2 * t);
	}

	public void reset() {
		signal = 1;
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
