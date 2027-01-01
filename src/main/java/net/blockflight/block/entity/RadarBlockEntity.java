package net.blockflight.block.entity;

//? if >=1.21.11 {
import com.mojang.serialization.Codec;
//?}
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.block.LoadedBlocks;
import net.blockflight.block.RadarBlock;
import net.blockflight.block.RfBlocks;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.network.ModPayloads.Spot;
import net.blockflight.physics.RfMaterial;
import net.blockflight.radar.RadarBeam;
import net.blockflight.radar.RadarTracks;
import net.blockflight.registry.ModBlockEntities;
import net.blockflight.server.PilotSessions;
import net.blockflight.server.Scouts;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.scores.PlayerTeam;
import org.jspecify.annotations.Nullable;

/**
 * A Drone Radar at work: every tick it looks for the airborne drones it gets an echo from ({@link RadarBeam}), tracks
 * them ({@link RadarTracks}), and powers its block while one of them is an enemy: neither its owner's nor their team's, or any drone
 * at all if the owner has switched it to that. Only drone entities can be seen: a Freecam rig isn't in the world.
 */
public class RadarBlockEntity extends BlockEntity {
	/** The height of the antenna's middle in the block (as RadarRenderer draws it). */
	private static final double ANTENNA = 12.5 / 16;
	/** A linked radar that hasn't ticked for this long gives no signal (its chunk is loaded but not running). */
	private static final int STALE_TICKS = 20;
	/** What each block state does to the beam. Server thread only. */
	private static final Reference2ObjectOpenHashMap<BlockState, RadarBeam.Cell> CELLS = new Reference2ObjectOpenHashMap<>();
	private static final RadarBeam.Cell NOTHING = RadarBeam.Cell.full(0);

	private final RadarTracks tracks = new RadarTracks();
	/** The enemies that an interceptor is shooting at. */
	private final Map<UUID, Claim> claims = new HashMap<>();
	/** Who placed it: their drones and those of their scoreboard team are friends. Null (placed by a command): nobody's are. */
	private @Nullable UUID owner;
	/** What the owner was called when they were last online: teams go by name, and the radar has to know theirs while they're away too. */
	private @Nullable String ownerName;
	/** Its owner's drones are enemies too, to practise against their own defences. */
	private boolean everyoneIsEnemy;
	private long lastTick = Long.MIN_VALUE;
	private long lastContact = Long.MIN_VALUE;

	/** Which interceptor is at an enemy, and until when (game time) that holds unless it says so again. */
	private record Claim(BlockPos by, long until) {
	}

	public RadarBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.RADAR, pos, state);
	}

	public void setOwner(@Nullable UUID owner) {
		this.owner = owner;
		ownerName = null;
		if (level instanceof ServerLevel here) {
			learnOwnersName(here);
		}
		setChanged();
	}

	public @Nullable UUID owner() {
		return owner;
	}

	/** Whether even the drones of its owner and their team are enemies. */
	public boolean everyoneIsEnemy() {
		return everyoneIsEnemy;
	}

	public void setEveryoneIsEnemy(boolean everyone) {
		everyoneIsEnemy = everyone;
		setChanged();
	}

	/** The plotted drones. */
	public List<RadarTracks.Contact> contacts() {
		return tracks.contacts();
	}

	/** Whether it tracks an enemy. */
	public boolean hostile() {
		return tracks.hostile();
	}

	/** The enemies it tracks. */
	public List<RadarTracks.Enemy> enemies() {
		return tracks.enemies();
	}

	/** Whether it sees this enemy right now. */
	public boolean seesEnemy(UUID drone) {
		for (RadarTracks.Enemy e : tracks.enemies()) {
			if (e.id().equals(drone)) return e.seen();
		}
		return false;
	}

	/**
	 * A Drone Interceptor linked to this radar is about to shoot at an enemy, or has a shot at it under way. That holds until the given game
	 * time, so it has to say so again and again. False if another one is already at it: however many interceptors there are, they shoot at an
	 * enemy one at a time.
	 */
	public boolean claim(UUID enemy, BlockPos by, long until) {
		long time = lastTick;
		claims.values().removeIf(claim -> claim.until <= time);
		Claim now = claims.get(enemy);
		if (now != null && !now.by.equals(by)) {
			return false;
		}
		claims.put(enemy, new Claim(by, until));
		return true;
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
		learnOwnersName(level);
		ServerConfig cfg = ServerConfig.get();
		if (cfg.radarRange <= 0) {
			tracks.clear();
		} else {
			tracks.update(time, echoes(level, pos, cfg), cfg.radarMinHeight, Math.round(cfg.radarDelaySeconds * 20));
		}
		if (!tracks.contacts().isEmpty()) {
			lastContact = time;
		}
		if (state.getValue(RadarBlock.POWERED) != tracks.hostile()) {
			level.setBlock(pos, state.setValue(RadarBlock.POWERED, tracks.hostile()), Block.UPDATE_ALL);
		}
	}

	private List<RadarTracks.Echo> echoes(ServerLevel level, BlockPos pos, ServerConfig cfg) {
		List<DroneEntity> drones = PilotSessions.airborneDrones(level);
		if (drones.isEmpty()) {
			return List.of();
		}
		RadarBeam.Field field = field(level, pos);
		PlayerTeam team = ownerName != null ? level.getScoreboard().getPlayersTeam(ownerName) : null;
		List<RadarTracks.Echo> echoes = new ArrayList<>();
		for (DroneEntity d : drones) {
			double height = d.getY() + DroneEntity.CENTER_OFFSET - pos.getY();
			// Too low doesn't count anyway: don't look.
			if (height >= cfg.radarMinHeight && sees(field, pos, d, cfg.radarRange)) {
				echoes.add(new RadarTracks.Echo(d.getUUID(), d.getX() - pos.getX() - 0.5, height, d.getZ() - pos.getZ() - 0.5, isFriend(level, d, team)));
			}
		}
		return echoes;
	}

	/** What the scouts of its owner and their team have marked, from its middle. */
	public List<Spot> spots(ServerLevel level) {
		PlayerTeam team = ownerName != null ? level.getScoreboard().getPlayersTeam(ownerName) : null;
		return Scouts.spots(level, owner, team, getBlockPos().getX() + 0.5, getBlockPos().getZ() + 0.5);
	}

	private void learnOwnersName(ServerLevel level) {
		ServerPlayer player = owner != null ? level.getServer().getPlayerList().getPlayer(owner) : null;
		if (player != null && !player.getScoreboardName().equals(ownerName)) {
			ownerName = player.getScoreboardName();
			setChanged();
		}
	}

	/** The owner's drone, or one that belongs to a player in the owner's {@code team}. It goes by whose drone it is, not by who flies it. */
	private boolean isFriend(ServerLevel level, DroneEntity drone, @Nullable PlayerTeam team) {
		UUID theirs = drone.getOwner();
		if (everyoneIsEnemy || owner == null || theirs == null) {
			return false;
		}
		if (owner.equals(theirs)) {
			return true;
		}
		ServerPlayer player = team != null ? level.getServer().getPlayerList().getPlayer(theirs) : null;
		return player != null && team.isAlliedTo(level.getScoreboard().getPlayersTeam(player.getScoreboardName()));
	}

	/** Whether a radar here, with this range, gets an echo from the drone. */
	public static boolean sees(ServerLevel level, BlockPos radar, DroneEntity drone, double range) {
		return sees(field(level, radar), radar, drone, range);
	}

	private static boolean sees(RadarBeam.Field field, BlockPos radar, DroneEntity drone, double range) {
		return RadarBeam.sees(field, range, drone.frame(), radar.getX() + 0.5, radar.getY() + ANTENNA, radar.getZ() + 0.5,
			drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ());
	}

	/** The world as the beam sees it. The radar itself (null: it isn't a block) isn't in its own way, and chunks that aren't loaded count as clear. */
	public static RadarBeam.Field field(ServerLevel level, @Nullable BlockPos radar) {
		LoadedBlocks blocks = new LoadedBlocks(level);
		return (x, y, z) -> {
			BlockState state = blocks.get(x, y, z);
			if (state == null || radar != null && x == radar.getX() && y == radar.getY() && z == radar.getZ()) {
				return null;
			}
			RadarBeam.Cell cell = CELLS.get(state);
			if (cell == null) {
				cell = cell(state);
				CELLS.put(state, cell);
			}
			return cell == NOTHING ? null : cell;
		};
	}

	private static RadarBeam.Cell cell(BlockState state) {
		double[] boxes = RfBlocks.boxes(state);
		double db = 0;
		double crossing = 0;
		if (boxes.length > 0) {
			if (RfBlocks.isMetalBars(state)) {
				crossing = RadarBeam.BARS_DB;
			} else if (RfBlocks.isMetalGrate(state)) {
				crossing = RadarBeam.GRATE_DB;
			} else {
				db = state.is(BlockTags.ICE) ? RadarBeam.ICE_DB : RadarBeam.db(RfBlocks.material(state));
			}
		}
		FluidState fluid = state.getFluidState();
		double fluidDb = fluid.isEmpty() ? 0 : fluid.is(FluidTags.WATER) ? RadarBeam.WATER_DB : RadarBeam.db(RfMaterial.STONE);
		return db == 0 && crossing == 0 && fluidDb == 0 ? NOTHING : new RadarBeam.Cell(db, crossing, boxes, fluidDb, fluid.getOwnHeight());
	}

	/** Forgets the blocks it knows (another world may have other tags). */
	public static void clearCache() {
		CELLS.clear();
	}

	//? if >=1.21.11 {
	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.storeNullable("owner_name", Codec.STRING, ownerName);
		output.putBoolean("everyone_is_enemy", everyoneIsEnemy);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		ownerName = input.read("owner_name", Codec.STRING).orElse(null);
		everyoneIsEnemy = input.getBooleanOr("everyone_is_enemy", false);
	}
	//?} elif >=1.20.5 {
	/*@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (owner != null) tag.putUUID("owner", owner);
		if (ownerName != null) tag.putString("owner_name", ownerName);
		tag.putBoolean("everyone_is_enemy", everyoneIsEnemy);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		ownerName = tag.contains("owner_name") ? tag.getString("owner_name") : null;
		everyoneIsEnemy = tag.getBoolean("everyone_is_enemy");
	}
	*///?} else {
	/*@Override
	protected void saveAdditional(CompoundTag tag) {
		super.saveAdditional(tag);
		if (owner != null) tag.putUUID("owner", owner);
		if (ownerName != null) tag.putString("owner_name", ownerName);
		tag.putBoolean("everyone_is_enemy", everyoneIsEnemy);
	}

	@Override
	public void load(CompoundTag tag) {
		super.load(tag);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		ownerName = tag.contains("owner_name") ? tag.getString("owner_name") : null;
		everyoneIsEnemy = tag.getBoolean("everyone_is_enemy");
	}
	*///?}
}
