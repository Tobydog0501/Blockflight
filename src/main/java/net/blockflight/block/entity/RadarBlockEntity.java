package net.blockflight.block.entity;

import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.blockflight.block.RadarBlock;
import net.blockflight.block.RfBlocks;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.physics.RfMaterial;
import net.blockflight.radar.RadarBeam;
import net.blockflight.radar.RadarTracks;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.server.PilotSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
//? if >=1.20.5 && <1.21.11 {
/*import net.minecraft.core.HolderLookup;
*///?}
//? if >=1.21.11 {
import net.minecraft.core.UUIDUtil;
//?} else {
/*import net.minecraft.nbt.CompoundTag;
*///?}
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
//? if >=1.21.11 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import org.jspecify.annotations.Nullable;

/**
 * A Drone Radar at work: every tick it looks for the airborne drones it gets an echo from ({@link RadarBeam}), tracks
 * them ({@link RadarTracks}), and powers its block while one of them isn't its owner's. Only drone entities can be
 * seen: a Freecam rig isn't in the world.
 */
public class RadarBlockEntity extends BlockEntity {
	/** The antenna's height in the block. */
	private static final double ANTENNA = 0.8;
	/** A linked radar that hasn't ticked for this long gives no signal (its chunk is loaded but not running). */
	private static final int STALE_TICKS = 20;
	/** Beam loss (dB per block) by block state. Server thread only. */
	private static final Reference2DoubleOpenHashMap<BlockState> LOSS = new Reference2DoubleOpenHashMap<>();

	private final RadarTracks tracks = new RadarTracks();
	/** Who placed it: their drones are friends. Null (placed by a command): nobody's are. */
	private @Nullable UUID owner;
	private long lastTick = Long.MIN_VALUE;
	private long lastContact = Long.MIN_VALUE;

	public RadarBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.RADAR, pos, state);
	}

	public void setOwner(@Nullable UUID owner) {
		this.owner = owner;
		setChanged();
	}

	public @Nullable UUID owner() {
		return owner;
	}

	/** The plotted drones. */
	public List<RadarTracks.Contact> contacts() {
		return tracks.contacts();
	}

	/** Whether it tracks a drone that isn't its owner's. */
	public boolean hostile() {
		return tracks.hostile();
	}

	/** Whether there's something on the scope, or was a moment ago (its watchers need to see it go). */
	public boolean busy(long time) {
		return lastContact != Long.MIN_VALUE && time - lastContact <= STALE_TICKS;
	}

	/**
	 * The radar a map, screen or alarm in this level is linked to, or null if there's none to hear from: gone, in another
	 * dimension, in a chunk that isn't running, or radars are off on this server.
	 */
	public static @Nullable RadarBlockEntity find(ServerLevel level, @Nullable GlobalPos link) {
		if (link == null || link.dimension() != level.dimension() || ServerConfig.get().radarRange <= 0) {
			return null;
		}
		BlockPos pos = link.pos();
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		if (chunk == null || !(chunk.getBlockEntity(pos) instanceof RadarBlockEntity radar) || radar.lastTick == Long.MIN_VALUE) {
			return null;
		}
		return level.getGameTime() - radar.lastTick <= STALE_TICKS ? radar : null;
	}

	public void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
		long time = level.getGameTime();
		lastTick = time;
		ServerConfig cfg = ServerConfig.get();
		if (cfg.radarRange <= 0) {
			tracks.clear();
		} else {
			tracks.update(time, echoes(level, pos, cfg.radarRange), cfg.radarMinHeight, Math.round(cfg.radarDelaySeconds * 20));
		}
		if (!tracks.contacts().isEmpty()) {
			lastContact = time;
		}
		if (state.getValue(RadarBlock.POWERED) != tracks.hostile()) {
			level.setBlock(pos, state.setValue(RadarBlock.POWERED, tracks.hostile()), Block.UPDATE_ALL);
		}
	}

	private List<RadarTracks.Echo> echoes(ServerLevel level, BlockPos pos, double range) {
		List<DroneEntity> drones = PilotSessions.airborneDrones(level);
		if (drones.isEmpty()) {
			return List.of();
		}
		double x = pos.getX() + 0.5;
		double y = pos.getY() + ANTENNA;
		double z = pos.getZ() + 0.5;
		RadarBeam.Field field = field(level, pos);
		List<RadarTracks.Echo> echoes = new ArrayList<>();
		for (DroneEntity d : drones) {
			double dy = d.getY() + DroneEntity.CENTER_OFFSET;
			if (RadarBeam.sees(field, range, d.frame(), x, y, z, d.getX(), dy, d.getZ())) {
				echoes.add(new RadarTracks.Echo(d.getUUID(), d.getX() - x, dy - pos.getY(), d.getZ() - z,
					owner != null && owner.equals(d.getOwner())));
			}
		}
		return echoes;
	}

	/** The world as the beam sees it. The radar itself isn't in its own way, and chunks that aren't loaded count as clear. */
	private static RadarBeam.Field field(ServerLevel level, BlockPos radar) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		LevelChunk[] chunk = {null};
		long[] at = {Long.MIN_VALUE};
		return (x, y, z) -> {
			if (x == radar.getX() && y == radar.getY() && z == radar.getZ()) {
				return 0;
			}
			long key = ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL);
			if (key != at[0]) {
				at[0] = key;
				chunk[0] = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
			}
			if (chunk[0] == null) {
				return 0;
			}
			BlockState state = chunk[0].getBlockState(p.set(x, y, z));
			return state.isAir() ? 0 : loss(state);
		};
	}

	private static double loss(BlockState state) {
		if (LOSS.containsKey(state)) {
			return LOSS.getDouble(state);
		}
		double fill = RfBlocks.fill(state);
		double db = fill > 0 ? RadarBeam.db(RfBlocks.material(state)) * fill : 0;
		FluidState fluid = state.getFluidState();
		if (!fluid.isEmpty()) {
			db += (fluid.is(FluidTags.WATER) ? RadarBeam.WATER_DB : RadarBeam.db(RfMaterial.STONE)) * (1 - fill);
		}
		LOSS.put(state, db);
		return db;
	}

	/** Forgets the blocks it knows (another world may have other tags). */
	public static void clearCache() {
		LOSS.clear();
	}

	//? if >=1.21.11 {
	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
	}
	//?} elif >=1.20.5 {
	/*@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (owner != null) tag.putUUID("owner", owner);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
	}
	*///?} else {
	/*@Override
	protected void saveAdditional(CompoundTag tag) {
		super.saveAdditional(tag);
		if (owner != null) tag.putUUID("owner", owner);
	}

	@Override
	public void load(CompoundTag tag) {
		super.load(tag);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
	}
	*///?}
}
