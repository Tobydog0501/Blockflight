package net.blockflight.block.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.Blockflight;
import net.blockflight.block.InterceptorBlock;
import net.blockflight.block.LoadedBlocks;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.radar.RadarTracks;
import net.blockflight.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//? if >=1.20.5 && <1.21.11 {
/*import net.minecraft.core.HolderLookup;
*///?}
//? if >=1.21.11 {
import net.minecraft.core.UUIDUtil;
//?} else {
/*import net.minecraft.nbt.CompoundTag;
*///?}
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.11 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A Drone Interceptor at work. While redstone has it switched on, it shoots at the enemies its radar has tracked for long enough, one
 * missile each. A shot is a countdown, longer the farther away the drone is: when it's up the drone blows up, if the radar still sees it.
 * A pilot who has got out of the radar's view by then gets away, and the missile is wasted.
 *
 * <p>A short signal, as from a button, asks for one shot. One that stays on keeps it shooting.
 *
 * <p>What there is to see and hear of a shot: a roar at the tubes and a column of smoke that shoots out of them, a whoosh around the
 * drone that swells in the last second until the time is up, and a dark cloud where the drone blew up.
 */
public class InterceptorBlockEntity extends RadarLinkedBlockEntity {
	/** How long the whoosh around the drone swells: the end of a shot. */
	public static final int WHOOSH_TICKS = 20;
	/** The shortest shot, at a drone right in front of the tubes. Its whoosh plays twice as fast, which is as fast as Minecraft can. */
	public static final int SHORTEST_TICKS = WHOOSH_TICKS / 2;
	/** For how long an interceptor tells the radar that it has a shot under way. It does that every tick. */
	private static final int CLAIM_TICKS = 2;
	/** A signal that's on for longer than this isn't a button's (a wooden one's lasts this long). */
	private static final int BUTTON_TICKS = 30;
	/** How much longer than an enemy has to be tracked a button's shot waits for one. */
	private static final int PATIENCE_TICKS = 10;
	/** From one shot to the next. */
	private static final int PAUSE_TICKS = 10;
	/** How many blocks in front of the tubes, the way they point, have to be free. */
	private static final int CLEAR_BLOCKS = 3;

	/** How far a shot is heard at the tubes and at the drone, in blocks: must match assets/blockflight/sounds.json. */
	public static final int LAUNCH_RANGE = 160;
	public static final int INCOMING_RANGE = 48;
	/**
	 * The shot at the tubes, and at the drone, where it swells for {@link #WHOOSH_TICKS} (tools/gen_sounds.py). Not in the registry:
	 * Minecraft sends such a sound by its name, and a client without the mod just doesn't play it.
	 */
	public static final SoundEvent LAUNCH = SoundEvent.createFixedRangeEvent(Blockflight.id("interceptor.launch"), LAUNCH_RANGE);
	public static final SoundEvent INCOMING = SoundEvent.createFixedRangeEvent(Blockflight.id("interceptor.incoming"), INCOMING_RANGE);

	/** The smoke column: how long it gets (blocks), and how much of that each tick. */
	private static final int COLUMN_BLOCKS = 25;
	private static final int COLUMN_SPEED = 4;

	/** Who placed it, credited with the kills. */
	private @Nullable UUID owner;
	/** For how many ticks it has been switched on. */
	private int poweredFor;
	/** For how many more ticks a button's shot is wanted. */
	private int wanted;
	private int pause;
	/** How long the smoke column is that's shooting out of the tubes, or -1 if none is. */
	private int column = -1;
	/** The shots under way, by the drone they're for. Not saved. */
	private final Map<UUID, Shot> shots = new HashMap<>();
	/** How many missiles it has shot, and how many drones it has shot down with them. For commands: a map can read them with /data. */
	private int fired;
	private int hits;

	/** A shot under way: since when, and once its last second has begun, when it's up (game time). */
	private static final class Shot {
		static final long OPEN = Long.MAX_VALUE;
		final long start;
		long end = OPEN;

		Shot(long start) {
			this.start = start;
		}
	}

	public InterceptorBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.INTERCEPTOR, pos, state);
	}

	public void setOwner(@Nullable UUID owner) {
		this.owner = owner;
		setChanged();
	}

	public @Nullable UUID owner() {
		return owner;
	}

	/** How many shots are under way. */
	public int shots() {
		return shots.size();
	}

	/** How many of them are in their last second, so that the pilot hears a whoosh. */
	public int lastSeconds() {
		return (int) shots.values().stream().filter(shot -> shot.end != Shot.OPEN).count();
	}

	/** How many missiles it has shot. */
	public int fired() {
		return fired;
	}

	/** How many drones it has shot down. */
	public int hits() {
		return hits;
	}

	@Override
	public void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
		if (column >= 0) {
			growColumn(level, pos, state);
		}
		ServerConfig cfg = ServerConfig.get();
		RadarBlockEntity radar = cfg.interceptorRange > 0 ? RadarBlockEntity.find(level, link()) : null;
		long time = level.getGameTime();
		if (!shots.isEmpty()) {
			countDown(level, pos, radar, cfg, time);
			if (isRemoved()) {
				return; // broken by the blast
			}
		}
		if (pause > 0) pause--;
		int delay = Math.round(cfg.interceptorDelaySeconds * 20);
		if (!state.getValue(InterceptorBlock.POWERED)) {
			poweredFor = 0;
		} else if (++poweredFor == 1) {
			wanted = 0;
			if (radar == null || !ready(level, pos, state)) {
				click(level, pos);
			} else {
				wanted = delay + PATIENCE_TICKS + 1;
			}
		}
		if (wanted > 0 && --wanted == 0 && poweredFor == 0) {
			click(level, pos); // a button's shot that found nobody
		}
		if (radar == null || pause > 0 || wanted == 0 && poweredFor <= BUTTON_TICKS || !radar.hostile() || !ready(level, pos, state)) {
			return;
		}
		for (RadarTracks.Enemy enemy : radar.enemies()) {
			if (enemy.tracked() > delay && enemy.seen() && !shots.containsKey(enemy.id()) && level.getEntity(enemy.id()) instanceof DroneEntity drone
				&& distance(pos, drone) <= cfg.interceptorRange && radar.claim(enemy.id(), pos, time + CLAIM_TICKS)) {
				shoot(level, pos, state, drone, cfg, time);
				return;
			}
		}
	}

	/** It can't shoot: the sound of an empty dispenser. */
	private static void click(ServerLevel level, BlockPos pos) {
		level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0F, 1.2F);
	}

	/** From the tubes to the drone, in blocks. */
	private static double distance(BlockPos pos, DroneEntity drone) {
		return Math.sqrt(drone.distanceToSqr(Vec3.atCenterOf(pos.above())));
	}

	/** Whether it's loaded and nothing is right in front of its tubes, which point up at 45 degrees. */
	private static boolean ready(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getValue(InterceptorBlock.MISSILES) == 0) {
			return false;
		}
		BlockPos box = pos.above();
		Direction facing = state.getValue(InterceptorBlock.FACING);
		if (!free(level, box.relative(facing))) {
			return false;
		}
		for (int i = 1; i <= CLEAR_BLOCKS; i++) {
			if (!free(level, box.relative(facing, i).above(i))) return false;
		}
		return true;
	}

	private static boolean free(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private void shoot(ServerLevel level, BlockPos pos, BlockState state, DroneEntity drone, ServerConfig cfg, long time) {
		Shot shot = new Shot(time);
		shots.put(drone.getUUID(), shot);
		fired++;
		setChanged();
		pause = PAUSE_TICKS;
		wanted = 0;
		InterceptorBlock.setMissiles(level, pos, state, state.getValue(InterceptorBlock.MISSILES) - 1);
		Direction facing = state.getValue(InterceptorBlock.FACING);
		Vec3 box = Vec3.atCenterOf(pos.above());
		level.playSound(null, box.x, box.y, box.z, LAUNCH, SoundSource.BLOCKS, 1.0F, 0.96F + 0.08F * level.getRandom().nextFloat());
		lastSecond(level, pos, drone, shot, cfg, time);
		// Fire comes out of the tubes' front, and smoke out of both ends.
		particles(level, ParticleTypes.FLAME, box.add(facing.getStepX() * 0.7, 0.7, facing.getStepZ() * 0.7), 20, 0.12, 0.08);
		particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, box.add(facing.getStepX() * -0.7, -0.5, facing.getStepZ() * -0.7), 16, 0.35, 0.03);
		column = 0;
		growColumn(level, pos, state);
	}

	/**
	 * Smoke shoots out of the tubes, straight on the way they point, until something is in its way. It hangs there for a few seconds and
	 * shows where the shot came from.
	 */
	private void growColumn(ServerLevel level, BlockPos pos, BlockState state) {
		Direction facing = state.getValue(InterceptorBlock.FACING);
		Vec3 way = new Vec3(facing.getStepX(), 1, facing.getStepZ()).normalize();
		LoadedBlocks blocks = new LoadedBlocks(level);
		for (int i = 0; i < COLUMN_SPEED; i++) {
			Vec3 at = Vec3.atCenterOf(pos.above()).add(way.scale(++column));
			BlockPos in = BlockPos.containing(at);
			BlockState there = blocks.get(in.getX(), in.getY(), in.getZ()); // null for air
			if (column > COLUMN_BLOCKS || column > 1 && there != null && !there.getCollisionShape(level, in).isEmpty()) {
				column = -1;
				return;
			}
			particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 4, 0.2, 0.004);
			particles(level, ParticleTypes.LARGE_SMOKE, at, 2, 0.12, 0.01);
			particles(level, ParticleTypes.FLAME, at, 1, 0.08, 0.02);
		}
	}

	/** Where the drone blew up: a dark cloud that hangs there for a while, and sparks that fall out of it. */
	private static void cloud(ServerLevel level, Vec3 at) {
		particles(level, ParticleTypes.SQUID_INK, at, 14, 0.35, 0.06);
		particles(level, ParticleTypes.LARGE_SMOKE, at, 60, 0.6, 0.03);
		particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 16, 0.6, 0.012);
		particles(level, ParticleTypes.LAVA, at, 16, 0.3, 0);
	}

	/** Seen from far away too: a pilot wants to know where that came from. */
	private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		for (ServerPlayer player : level.players()) {
			//? if >=1.21.11 {
			level.sendParticles(player, type, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
			//?} else {
			/*level.sendParticles(player, type, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
			*///?}
		}
	}

	/**
	 * Begins a shot's last second if it's time for that. When that is depends on how far away the drone is now, so flying away makes the shot
	 * longer. From here on its end is fixed, and a whoosh swells around the drone until then.
	 */
	private static void lastSecond(ServerLevel level, BlockPos pos, DroneEntity drone, Shot shot, ServerConfig cfg, long time) {
		int left = cfg.interceptorTicks(distance(pos, drone)) - (int) (time - shot.start);
		if (left > WHOOSH_TICKS) {
			return;
		}
		left = Math.max(SHORTEST_TICKS, left);
		shot.end = time + left;
		// It goes with the drone, and stops with it when that blows up. Its pitch makes it last exactly that long.
		level.playSound(null, drone, INCOMING, SoundSource.NEUTRAL, 1.0F, (float) WHOOSH_TICKS / left);
	}

	/** The shots under way: when one is up, its drone blows up if the radar still sees it. One that has got out of range has got away. */
	private void countDown(ServerLevel level, BlockPos pos, @Nullable RadarBlockEntity radar, ServerConfig cfg, long time) {
		List<DroneEntity> hit = new ArrayList<>();
		for (Iterator<Map.Entry<UUID, Shot>> it = shots.entrySet().iterator(); it.hasNext();) {
			Map.Entry<UUID, Shot> entry = it.next();
			UUID id = entry.getKey();
			Shot shot = entry.getValue();
			if (radar == null || !(level.getEntity(id) instanceof DroneEntity drone) || distance(pos, drone) > cfg.interceptorRange) {
				it.remove();
			} else if (time >= shot.end) {
				it.remove();
				if (radar.seesEnemy(id)) hit.add(drone);
			} else {
				radar.claim(id, pos, time + CLAIM_TICKS);
				if (shot.end == Shot.OPEN) lastSecond(level, pos, drone, shot, cfg, time);
			}
		}
		if (!hit.isEmpty()) {
			hits += hit.size();
			setChanged();
		}
		// The blast may break this block, or anything else: it comes after the shots are forgotten and counted.
		for (DroneEntity drone : hit) {
			Vec3 at = new Vec3(drone.getX(), drone.getY() + DroneEntity.CENTER_OFFSET, drone.getZ());
			drone.intercept(level, owner != null ? level.getServer().getPlayerList().getPlayer(owner) : null);
			cloud(level, at);
		}
	}

	//? if >=1.21.11 {
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level != null) InterceptorBlock.dropMissiles(level, pos, state);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.putInt("fired", fired);
		output.putInt("hits", hits);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		fired = input.getIntOr("fired", 0);
		hits = input.getIntOr("hits", 0);
	}
	//?} elif >=1.20.5 {
	/*@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (owner != null) tag.putUUID("owner", owner);
		tag.putInt("fired", fired);
		tag.putInt("hits", hits);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		fired = tag.getInt("fired");
		hits = tag.getInt("hits");
	}
	*///?} else {
	/*@Override
	protected void saveAdditional(CompoundTag tag) {
		super.saveAdditional(tag);
		if (owner != null) tag.putUUID("owner", owner);
		tag.putInt("fired", fired);
		tag.putInt("hits", hits);
	}

	@Override
	public void load(CompoundTag tag) {
		super.load(tag);
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		fired = tag.getInt("fired");
		hits = tag.getInt("hits");
	}
	*///?}
}
