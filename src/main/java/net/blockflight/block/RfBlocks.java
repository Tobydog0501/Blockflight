package net.blockflight.block;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import net.blockflight.physics.RfMaterial;
import net.blockflight.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What blocks are made of, as far as radio waves are concerned (the drones' video signal and the radar beam).
 * Materials come from the block's break sound (metal) and vanilla tags (leaves, dirt, logs, tool tags), so modded
 * blocks get a sensible guess too. Not cached: the callers keep what they work out from it per block state.
 */
public final class RfBlocks {
	/** Break-sound words that mean metal (26.3's iron blocks have their own sound; older ones share "metal"). */
	private static final String[] METAL_SOUNDS = {"metal", "iron", "copper", "chain", "anvil", "netherite", "lantern", "heavy_core", "vault"};

	private RfBlocks() {
	}

	/** What the block is made of, as far as radio waves are concerned. */
	public static RfMaterial material(BlockState state) {
		// (The antennas on a mast aren't in its own way, and a net is mostly holes.)
		if (state.isAir() || state.is(ModBlocks.ANTENNA_MAST) || state.is(ModBlocks.DRONE_NET)) return RfMaterial.NONE;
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
		double volume = 0;
		double[] b = boxes(state);
		for (int i = 0; i < b.length; i += 6) {
			volume += (b[i + 3] - b[i]) * (b[i + 4] - b[i + 1]) * (b[i + 5] - b[i + 2]);
		}
		return Math.min(1, volume);
	}

	/**
	 * The solid parts of the block: x0, y0, z0, x1, y1, z1 of each box of its collision shape, cut off at the block's
	 * edges (a fence's reaches into the block above). Empty for blocks you can walk through.
	 */
	public static double[] boxes(BlockState state) {
		try {
			DoubleArrayList boxes = new DoubleArrayList();
			state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
				double[] b = {Math.max(0, x0), Math.max(0, y0), Math.max(0, z0), Math.min(1, x1), Math.min(1, y1), Math.min(1, z1)};
				if (b[0] < b[3] && b[1] < b[4] && b[2] < b[5]) {
					boxes.addElements(boxes.size(), b);
				}
			});
			return boxes.toDoubleArray();
		} catch (RuntimeException e) {
			// A modded block that needs a real world for its shape: count it as full if it hides what's behind it.
			//? if >=1.21.11 {
			return state.isSolidRender() ? new double[] {0, 0, 0, 1, 1, 1} : new double[0];
			//?} else {
			/*return state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? new double[] {0, 0, 0, 1, 1, 1} : new double[0];
			*///?}
		}
	}

	/** Metal you can see through: iron and copper bars. */
	public static boolean isMetalBars(BlockState state) {
		return state.getBlock() instanceof IronBarsBlock && material(state) == RfMaterial.METAL;
	}

	/** Metal with holes in it: copper grates. */
	public static boolean isMetalGrate(BlockState state) {
		return breakSound(state).contains("grate");
	}

	private static String breakSound(BlockState state) {
		var key = BuiltInRegistries.SOUND_EVENT.getKey(state.getSoundType().getBreakSound());
		return key != null ? key.getPath() : "";
	}
}
