package net.blockflight.client.sound;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.blockflight.block.RfBlocks;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.VoxelWalk;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** How much of a drone's sound is behind walls. Client thread only. */
final class SoundPath {
	/** So far beside the drone (blocks) the sound still gets round an edge: one ray goes to its middle and four to points around it. */
	private static final double AROUND = 1.5;
	private static final double[][] RAYS = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
	private static final double[] OPEN = {};
	/** The solid parts of each block state that sound doesn't get through: what one can't walk through, but for leaves and the like. */
	private static final Reference2ObjectOpenHashMap<BlockState, double[]> SOLID = new Reference2ObjectOpenHashMap<>();

	private SoundPath() {
	}

	/** 0..1: how much of what's at {@code source} is covered for ears at {@code ear}. */
	static double covered(Level level, Vec3 ear, Vec3 source) {
		Vec3 way = source.subtract(ear);
		double length = way.length();
		if (length < 1) return 0;
		Vec3 ahead = way.scale(1 / length);
		Vec3 side = Math.abs(ahead.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(-ahead.z, 0, ahead.x).normalize();
		Vec3 up = side.cross(ahead);
		int blocked = 0;
		for (double[] r : RAYS) {
			if (blocked(level, ear, source.add(side.scale(r[0] * AROUND)).add(up.scale(r[1] * AROUND)))) blocked++;
		}
		return blocked / (double) RAYS.length;
	}

	private static boolean blocked(Level level, Vec3 a, Vec3 b) {
		Vec3 d = b.subtract(a);
		double length = d.length();
		d = d.scale(1 / length);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (VoxelWalk w = new VoxelWalk(a.x, a.y, a.z, d.x, d.y, d.z); ; w.next()) {
			BlockState state = level.getBlockState(pos.set(w.x, w.y, w.z));
			if (!state.isAir()) {
				double[] boxes = SOLID.get(state);
				if (boxes == null) SOLID.put(state, boxes = solid(state));
				double to = Math.min(w.exit, length);
				for (int i = 0; i < boxes.length; i += 6) {
					if (VoxelWalk.chord(a.x - w.x, a.y - w.y, a.z - w.z, d.x, d.y, d.z, w.enter, to,
						boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], boxes[i + 4], boxes[i + 5]) > 0) {
						return true;
					}
				}
			}
			if (w.exit >= length) return false;
		}
	}

	private static double[] solid(BlockState state) {
		RfMaterial material = RfBlocks.material(state);
		return material == RfMaterial.NONE || material == RfMaterial.PLANT || RfBlocks.isMetalBars(state) || RfBlocks.isMetalGrate(state) ? OPEN : RfBlocks.boxes(state);
	}

	/** Forgets the blocks it knows (another world may have other tags). */
	static void clearCache() {
		SOLID.clear();
	}
}
