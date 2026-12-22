package net.blockflight.entity;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.physics.LightBeam;
import net.blockflight.physics.VoxelWalk;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * A drone's flashlight (vision "Flashlight"), server side: puts the lights of a {@link LightBeam} into the world as
 * invisible light blocks, which every player sees, and takes them away again. They only go into air or a water source
 * (waterlogged), never replace anything else.
 *
 * <p>Moving a light makes the server and every client nearby work out the light around its old and new place and redraw
 * those chunks, so that's what is kept rare: each tick looks after one light only (the spot every other tick), and a
 * light stays where it is until it should be {@link #MOVE_DISTANCE} blocks away. A hovering drone's lights cost nothing.
 */
final class DroneFlashlight {
	/** Tells clients, but no neighbor or shape updates: never sets off observers, redstone, falling blocks or water. */
	private static final int LIGHT_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** Which light each tick looks after. */
	private static final int[] TURNS = {0, 1, 0, 2};
	/** A light moves once its place is this far (blocks) from where it is. */
	private static final double MOVE_DISTANCE = 2;
	/** If a light's place is taken (tall grass, a slab), it goes up to this many blocks back towards the drone. */
	private static final int STEP_BACK = 3;
	/** In the open, a light this far (blocks) above the ground reaches nothing, so there is none. */
	private static final int MAX_HEIGHT = 15;

	private final @Nullable BlockPos[] lights = new BlockPos[LightBeam.LIGHTS];
	private int turn;

	/** Where light number {@code index} is (0 = the spot), or null. */
	@Nullable BlockPos light(int index) {
		return lights[index];
	}

	/** Where all its lights are. */
	List<BlockPos> lights() {
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos pos : lights) {
			if (pos != null) out.add(pos);
		}
		return out;
	}

	/** Shines from {@code eye} along the unit {@code axis}: moves at most one light. */
	void tick(ServerLevel level, Vec3 eye, Vec3 axis, int brightness) {
		int index = TURNS[turn++ % TURNS.length];
		double hit = firstSurface(level, eye, axis);
		LightBeam.Light light = LightBeam.light(index, hit, brightness);
		BlockPos place = light != null ? place(level, eye, axis, light.distance(), index) : null;
		if (place != null && hit > LightBeam.RANGE
			&& place.getY() - level.getHeight(Heightmap.Types.MOTION_BLOCKING, place.getX(), place.getZ()) > MAX_HEIGHT) {
			place = null;
		}
		if (place == null) {
			clear(level, index);
			return;
		}
		BlockPos old = lights[index];
		if (old != null && old.distSqr(place) < MOVE_DISTANCE * MOVE_DISTANCE && level.getBlockState(old).is(Blocks.LIGHT)) {
			return;
		}
		boolean water = level.getBlockState(place).is(Blocks.WATER);
		BlockState state = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, light.level()).setValue(LightBlock.WATERLOGGED, water);
		// The new one first, so it's never dark in between.
		boolean placed = level.setBlock(place, state, LIGHT_FLAGS);
		clear(level, index);
		if (placed) {
			lights[index] = place;
		}
	}

	/** Takes every light away. */
	void clear(Level level) {
		for (int i = 0; i < lights.length; i++) {
			clear(level, i);
		}
	}

	/** Takes the lights within {@code reach} blocks of a point away. */
	void clearNear(Level level, Vec3 center, double reach) {
		for (int i = 0; i < lights.length; i++) {
			BlockPos pos = lights[i];
			if (pos != null && Vec3.atCenterOf(pos).distanceToSqr(center) <= reach * reach) {
				clear(level, i);
			}
		}
	}

	/** Takes a light away (back to air, or water if it was waterlogged), if it is still there. */
	private void clear(Level level, int index) {
		BlockPos pos = lights[index];
		if (pos == null) {
			return;
		}
		lights[index] = null;
		if (level.isClientSide() || !level.isLoaded(pos)) {
			return;
		}
		BlockState state = level.getBlockState(pos);
		if (state.is(Blocks.LIGHT)) {
			level.setBlock(pos, state.getValue(LightBlock.WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), LIGHT_FLAGS);
		}
	}

	/**
	 * How far along the beam the first thing it can't shine through is (glass and water let it through), or infinity if
	 * there's none in range. Never loads chunks: the beam ends where they do.
	 */
	private static double firstSurface(ServerLevel level, Vec3 eye, Vec3 axis) {
		Vec3 end = eye.add(axis.scale(LightBeam.RANGE));
		VoxelWalk w = new VoxelWalk(eye.x, eye.y, eye.z, axis.x, axis.y, axis.z);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		while (w.enter < LightBeam.RANGE) {
			if (!level.isLoaded(pos.set(w.x, w.y, w.z))) {
				break;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) {
				var hit = state.getVisualShape(level, pos, CollisionContext.empty()).clip(eye, end, pos);
				if (hit != null) {
					return hit.getLocation().distanceTo(eye);
				}
			}
			w.next();
		}
		return Double.POSITIVE_INFINITY;
	}

	/** The block for a light {@code distance} along the beam, or the nearest one before it that can hold it, or null. */
	private @Nullable BlockPos place(ServerLevel level, Vec3 eye, Vec3 axis, double distance, int index) {
		for (int back = 0; back <= STEP_BACK; back++) {
			BlockPos pos = BlockPos.containing(eye.add(axis.scale(Math.max(0, distance - back))));
			if (level.isLoaded(pos)) {
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || (state.is(Blocks.WATER) && state.getFluidState().isSource())
					|| (pos.equals(lights[index]) && state.is(Blocks.LIGHT))) {
					return pos;
				}
			}
		}
		return null;
	}
}
