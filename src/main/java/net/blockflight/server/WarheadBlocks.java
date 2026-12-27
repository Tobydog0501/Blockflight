package net.blockflight.server;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.payload.ApJet;
import net.blockflight.payload.BlastSpace;
import net.blockflight.payload.BlockSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The blocks around an HE blast or an AP charge: what they see ({@link Space}) and how the ones they break go. */
final class WarheadBlocks {
	/** Up to this many of a stack are merged into one dropped item, like vanilla explosions do. */
	private static final int MERGE = 16;
	/** At most this many of a blast's blocks show their break particles (a packet each, to everyone near). */
	private static final int MAX_BREAK_EFFECTS = 200;

	private WarheadBlocks() {
	}

	/**
	 * Breaks these blocks, those that are still there and breakable. TNT among them is lit with a short fuse, like any
	 * explosion does. {@code drops}: the rest drop their items (merged into stacks); {@code particles}: they show their
	 * break particles, or an even share of them if there are more than {@link #MAX_BREAK_EFFECTS}.
	 */
	static void destroy(ServerLevel level, BlockSet blocks, boolean drops, boolean particles, @Nullable Entity culprit) {
		List<ItemStack> stacks = new ArrayList<>();
		List<BlockPos> where = new ArrayList<>();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int effectEvery = (blocks.size() + MAX_BREAK_EFFECTS - 1) / MAX_BREAK_EFFECTS;
		int[] broken = {0};
		blocks.forEach((x, y, z) -> {
			cursor.set(x, y, z);
			BlockState state = level.getBlockState(cursor);
			if (state.isAir() || state.getDestroySpeed(level, cursor) < 0) return;
			BlockPos pos = cursor.immutable();
			if (state.getBlock() instanceof TntBlock && tntExplodes(level)) {
				level.removeBlock(pos, false);
				PrimedTnt tnt = new PrimedTnt(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, culprit instanceof LivingEntity living ? living : null);
				int fuse = tnt.getFuse();
				tnt.setFuse(level.getRandom().nextInt(fuse / 4) + fuse / 8);
				level.addFreshEntity(tnt);
				return;
			}
			if (drops) {
				BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
				for (ItemStack stack : Block.getDrops(state, level, pos, blockEntity)) {
					collect(stacks, where, stack, pos);
				}
			}
			if (particles && broken[0]++ % effectEvery == 0) level.levelEvent(2001, pos, Block.getId(state));
			level.removeBlock(pos, false);
		});
		for (int i = 0; i < stacks.size(); i++) {
			Block.popResource(level, where.get(i), stacks.get(i));
		}
	}

	private static void collect(List<ItemStack> stacks, List<BlockPos> where, ItemStack stack, BlockPos pos) {
		for (int i = 0; i < stacks.size() && !stack.isEmpty(); i++) {
			if (ItemEntity.areMergable(stacks.get(i), stack)) {
				stacks.set(i, ItemEntity.merge(stacks.get(i), stack, MERGE));
			}
		}
		if (!stack.isEmpty()) {
			stacks.add(stack);
			where.add(pos);
		}
	}

	/** The tntExplodes game rule (1.21.11 and up; older versions always let TNT go off). */
	private static boolean tntExplodes(ServerLevel level) {
		//? if >=1.21.11 {
		return level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.TNT_EXPLODES);
		//?} else {
		/*return true;
		*///?}
	}

	/**
	 * The level as a warhead sees it. Open: nothing to collide with. Resistance: infinity for blocks nothing breaks
	 * (bedrock, barriers, light blocks), else for AP ({@code jet}) the block's {@link ApJet#toughness}, and for HE its blast
	 * resistance. For HE any block with a liquid in it is closed and unbreakable, so a blast under water leaves the blocks
	 * alone, as TNT does.
	 */
	static final class Space implements BlastSpace {
		private final ServerLevel level;
		private final boolean jet;
		private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		// The last block read: rays ask about the same block twice in a row.
		private int lastX;
		private int lastY;
		private int lastZ;
		private @Nullable BlockState last;

		private Space(ServerLevel level, boolean jet) {
			this.level = level;
			this.jet = jet;
		}

		static Space forHe(ServerLevel level) {
			return new Space(level, false);
		}

		static Space forAp(ServerLevel level) {
			return new Space(level, true);
		}

		private BlockState state(int x, int y, int z) {
			if (last == null || x != lastX || y != lastY || z != lastZ) {
				last = level.getBlockState(cursor.set(x, y, z));
				lastX = x;
				lastY = y;
				lastZ = z;
			} else {
				cursor.set(x, y, z);
			}
			return last;
		}

		@Override
		public boolean open(int x, int y, int z) {
			BlockState state = state(x, y, z);
			if (!jet && !state.getFluidState().isEmpty()) return false;
			return WarheadEffects.obstacle(level, cursor, state).isEmpty();
		}

		@Override
		public float resistance(int x, int y, int z) {
			BlockState state = state(x, y, z);
			if (!jet && !state.getFluidState().isEmpty()) return Float.POSITIVE_INFINITY;
			if (state.isAir()) return Float.NaN;
			float hardness = state.getDestroySpeed(level, cursor);
			if (hardness < 0) return Float.POSITIVE_INFINITY;
			float resistance = state.getBlock().getExplosionResistance();
			return jet ? ApJet.toughness(resistance, hardness) : resistance;
		}
	}
}
