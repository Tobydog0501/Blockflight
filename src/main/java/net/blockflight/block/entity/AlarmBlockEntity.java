package net.blockflight.block.entity;

import java.util.function.Consumer;
import net.blockflight.block.AlarmBlock;
import net.blockflight.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A Drone Alarm: goes off while it has a redstone signal or the radar it's linked to tracks a drone that isn't a friend. */
public class AlarmBlockEntity extends RadarLinkedBlockEntity {
	/** How often it asks its radar. */
	private static final int LISTEN_TICKS = 4;

	/** Set by the client: sounds the siren. Called every tick there for each alarm that's on. */
	public static Consumer<AlarmBlockEntity> siren = alarm -> {
	};

	private boolean radarAlarm;

	public AlarmBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ALARM, pos, state);
	}

	@Override
	public void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
		if (level.getGameTime() % LISTEN_TICKS == 0) {
			RadarBlockEntity radar = RadarBlockEntity.find(level, link());
			radarAlarm = radar != null && radar.hostile();
			update(level, pos, state);
		}
	}

	/** Switches the alarm on or off to match its redstone signal and its radar. */
	public void update(ServerLevel level, BlockPos pos, BlockState state) {
		boolean on = radarAlarm || level.hasNeighborSignal(pos);
		if (on != state.getValue(AlarmBlock.POWERED)) {
			level.setBlock(pos, state.setValue(AlarmBlock.POWERED, on), Block.UPDATE_CLIENTS);
		}
	}
}
