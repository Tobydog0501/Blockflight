package net.blockflight.block;

import net.blockflight.physics.RfMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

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
