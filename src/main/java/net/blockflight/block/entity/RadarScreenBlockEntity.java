package net.blockflight.block.entity;

import net.blockflight.registry.ModBlockEntities;
import net.blockflight.server.RadarFeeds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** A Radar Screen: sends the picture of the radar it's linked to to the players near it, who draw it on its front. */
public class RadarScreenBlockEntity extends RadarLinkedBlockEntity {
	public RadarScreenBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.RADAR_SCREEN, pos, state);
	}

	@Override
	public void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
		RadarFeeds.screen(level, pos, link());
	}
}
