package net.blockflight.block.entity;

import net.blockflight.Blockflight;
import net.blockflight.block.AlarmBlock;
import net.blockflight.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A Drone Alarm: goes off while it has a redstone signal or the radar it's linked to tracks a drone that isn't a friend. */
public class AlarmBlockEntity extends RadarLinkedBlockEntity {
	/**
	 * assets/blockflight/sounds.json. Not in the registry: Minecraft sends such a sound by name, and a client without
	 * the mod just doesn't play it.
	 */
	private static final SoundEvent SIREN = SoundEvent.createVariableRangeEvent(Blockflight.id("alarm"));
	/** Heard 16 blocks away per unit of volume: 64 blocks. */
	private static final float VOLUME = 4F;
	/** Length of each of the siren's two tones. */
	private static final int TONE_TICKS = 8;
	/** How often it asks its radar. */
	private static final int LISTEN_TICKS = 4;

	private boolean radarAlarm;

	public AlarmBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ALARM, pos, state);
	}

	@Override
	public void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
		long time = level.getGameTime();
		if (time % LISTEN_TICKS == 0) {
			RadarBlockEntity radar = RadarBlockEntity.find(level, link());
			radarAlarm = radar != null && radar.hostile();
			state = update(level, pos, state);
		}
		if (state.getValue(AlarmBlock.POWERED) && time % TONE_TICKS == 0) {
			boolean high = time / TONE_TICKS % 2 == 0;
			level.playSound(null, pos, SIREN, SoundSource.BLOCKS, VOLUME, high ? 1.4F : 1.05F);
		}
	}

	/** Switches the alarm on or off to match its redstone signal and its radar. Returns its state now. */
	public BlockState update(ServerLevel level, BlockPos pos, BlockState state) {
		boolean on = radarAlarm || level.hasNeighborSignal(pos);
		if (on != state.getValue(AlarmBlock.POWERED)) {
			state = state.setValue(AlarmBlock.POWERED, on);
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
		return state;
	}
}
