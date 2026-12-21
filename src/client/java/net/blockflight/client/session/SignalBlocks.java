package net.blockflight.client.session;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.blockflight.physics.RfMaterial;
import net.blockflight.physics.SignalPaths;
import net.blockflight.physics.Vtx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What each block does to the video signal: its material ({@link RfMaterial}) times how much of the block it fills
 * (a slab half, a door a fifth, a flower nothing), plus the water in it, which costs what the server's rule says.
 * Materials come from the block's break sound (metal) and vanilla tags (leaves, dirt, logs, tool tags), so modded
 * blocks get a sensible guess too. Cached per block state; client thread only.
 */
public final class SignalBlocks {
	/** Loss per block for the 400 mW VTX: the non-metal part (better VTXs lose less) and the metal part. */
	private record Rf(double dielectric, double conductor) {
	}

	/** Break-sound words that mean metal (26.3's iron blocks have their own sound; older ones share "metal"). */
	private static final String[] METAL_SOUNDS = {"metal", "iron", "copper", "chain", "anvil", "netherite", "lantern", "heavy_core", "vault"};
	private static final Rf NOTHING = new Rf(0, 0);
	private static final Reference2ObjectOpenHashMap<BlockState, Rf> CACHE = new Reference2ObjectOpenHashMap<>();
	private static int waterLossPercent = RfMaterial.DEFAULT_WATER_LOSS_PERCENT;

	private SignalBlocks() {
	}

	/** The server's water rule: signal the 400 mW VTX loses per block of water (0..100 %). */
	public static void setWaterLossPercent(int percent) {
		int p = Math.max(0, Math.min(100, percent));
		if (p != waterLossPercent) {
			waterLossPercent = p;
			CACHE.clear();
		}
	}

	public static int waterLossPercent() {
		return waterLossPercent;
	}

	/** Back to the default water rule (left a server, or the server doesn't send one). */
	public static void resetRules() {
		setWaterLossPercent(RfMaterial.DEFAULT_WATER_LOSS_PERCENT);
	}

	/** Forget the cached blocks (tags may have changed since: a new world, a reload). */
	public static void clearCache() {
		CACHE.clear();
	}

	/** The world as the signal sees it. Below the bottom of the world counts as stone, so no path sneaks under it. */
	public static SignalPaths.Field field(Level level) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int minY = level.getMinY();
		return (x, y, z, vtx) -> {
			if (y < minY) {
				return vtx.blockLoss(RfMaterial.STONE.loss, 0);
			}
			BlockState state = level.getBlockState(pos.set(x, y, z));
			if (state.isAir()) {
				return 0;
			}
			Rf rf = rf(state);
			return rf == NOTHING ? 0 : vtx.blockLoss(rf.dielectric, rf.conductor);
		};
	}

	/** Signal {@code vtx} loses per block of path through this block (for tests and debugging). */
	public static double loss(BlockState state, Vtx vtx) {
		Rf rf = rf(state);
		return vtx.blockLoss(rf.dielectric, rf.conductor);
	}

	private static Rf rf(BlockState state) {
		Rf rf = CACHE.get(state);
		if (rf == null) {
			rf = compute(state);
			CACHE.put(state, rf);
		}
		return rf;
	}

	private static Rf compute(BlockState state) {
		double fill = fill(state);
		RfMaterial m = fill > 0 ? material(state) : RfMaterial.NONE;
		double dielectric = m.conductor ? 0 : m.loss * fill;
		double conductor = m.conductor ? m.loss * fill : 0;
		FluidState fluid = state.getFluidState();
		if (!fluid.isEmpty()) {
			if (fluid.is(FluidTags.WATER)) {
				dielectric += waterLossPercent / 100.0 * (1 - fill);
			} else if (fluid.is(FluidTags.LAVA)) {
				dielectric += RfMaterial.STONE.loss * (1 - fill);
			}
		}
		return dielectric == 0 && conductor == 0 ? NOTHING : new Rf(dielectric, conductor);
	}

	/** What the block is made of, as far as the signal is concerned. */
	public static RfMaterial material(BlockState state) {
		if (state.isAir()) return RfMaterial.NONE;
		String sound = breakSound(state);
		for (String word : METAL_SOUNDS) {
			if (sound.contains(word)) return RfMaterial.METAL;
		}
		if (sound.contains("glass")) return RfMaterial.GLASS;
		if (sound.contains("snow") || sound.contains("wool") || state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL)) {
			return RfMaterial.PLANT;
		}
		if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return RfMaterial.SOIL;
		if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.MINEABLE_WITH_AXE)) return RfMaterial.WOOD;
		if (state.is(BlockTags.MINEABLE_WITH_HOE)) return RfMaterial.PLANT;
		return RfMaterial.STONE;
	}

	/** How much of the block is solid, 0..1: the volume of its collision shape inside the block. */
	public static double fill(BlockState state) {
		try {
			VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			if (shape.isEmpty()) return 0;
			double[] volume = {0};
			shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> volume[0] += inside(x0, x1) * inside(y0, y1) * inside(z0, z1));
			return Math.min(1, volume[0]);
		} catch (RuntimeException e) {
			// A modded block that needs a real world for its shape: count it as full if it hides what's behind it.
			//? if >=1.21.11 {
			return state.isSolidRender() ? 1 : 0;
			//?} else {
			/*return state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 1 : 0;
			*///?}
		}
	}

	private static double inside(double a, double b) {
		return Math.max(0, Math.min(1, b) - Math.max(0, a));
	}

	private static String breakSound(BlockState state) {
		var key = BuiltInRegistries.SOUND_EVENT.getKey(state.getSoundType().getBreakSound());
		return key != null ? key.getPath() : "";
	}
}
