package net.blockflight.npc;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.config.ServerConfig;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Grounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
//? if >=1.21.11 {
import net.minecraft.world.entity.EntitySpawnReason;
//?} else {
/*import net.minecraft.world.entity.MobSpawnType;
*///?}
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
//? if >=1.21.11 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Enemy drone crews that come by themselves, as Minecraft's pillager patrols do: by day, from the third day on, some way off a player who's under the open sky. How often is
 * up to a rule ({@link ServerConfig#enemyCrewPercent}), and never where patrols are switched off or on Peaceful.
 */
public final class CrewSpawner {
	/** The dice are thrown this often (ticks): twice a day. */
	private static final int EVERY = 12000;
	private static final int FIRST_DAY = 2;
	/** How far (blocks) from the player they set up. */
	private static final int NEAR = 48;
	private static final int FAR = 80;
	private static final int TRIES = 24;
	/** Half of the time they drop their goggles and radio. */
	private static final float DROPS = 0.5F;
	private static final int SCOUTS = 2;
	/** What members of such a crew are marked with (as with /tag). Pilots that a map summons don't have it, and stay. */
	private static final String MARK = "blockflight.crew";

	private static int next = EVERY;

	private CrewSpawner() {
	}

	static void clear() {
		next = EVERY;
	}

	static void tick(MinecraftServer server) {
		if (--next > 0) {
			return;
		}
		// Not to the minute: up to a tenth later.
		ServerLevel level = server.overworld();
		RandomSource random = level.getRandom();
		next = EVERY + random.nextInt(EVERY / 10);
		if (random.nextInt(100) < ServerConfig.get().enemyCrewPercent) tryNow(level, level.getGameTime());
	}

	/** Whether this one belongs to a crew from here, which moves on after a while. */
	static boolean cameByItself(Mob mob) {
		//? if >=26.1 {
		return mob.entityTags().contains(MARK);
		//?} else {
		/*return mob.getTags().contains(MARK);
		*///?}
	}

	/** Whether crews may come to this level now. {@code age}: how old the world is, in ticks. */
	public static boolean allowed(ServerLevel level, long age) {
		//? if >=1.21.11 {
		boolean patrols = level.getGameRules().get(GameRules.SPAWN_PATROLS);
		boolean day = level.isBrightOutside();
		//?} else {
		/*boolean patrols = level.getGameRules().getBoolean(GameRules.RULE_DO_PATROL_SPAWNING);
		boolean day = level.isDay();
		*///?}
		return patrols && day && level.getDifficulty() != Difficulty.PEACEFUL && age / 24000 >= FIRST_DAY;
	}

	/** Sends a crew to one of the players, if it's allowed and there's a good place. Whether there's one now. */
	public static boolean tryNow(ServerLevel level, long age) {
		if (!allowed(level, age)) {
			return false;
		}
		List<ServerPlayer> players = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.isAlive() && !p.isCreative() && !p.isSpectator() && level.canSeeSky(p.blockPosition())) players.add(p);
		}
		RandomSource random = level.getRandom();
		if (players.isEmpty()) {
			return false;
		}
		BlockPos around = players.get(random.nextInt(players.size())).blockPosition();
		for (int i = 0; i < TRIES; i++) {
			double a = random.nextDouble() * 2 * Math.PI;
			double d = NEAR + random.nextInt(FAR - NEAR);
			BlockPos pos = ground(level, (int) (around.getX() + d * Math.cos(a)), (int) (around.getZ() + d * Math.sin(a)));
			if (pos != null && patrolled(level, pos)) return spawn(level, pos, random) > 0;
		}
		return false;
	}

	/** Whether pillagers come to places like this at all: not to mushroom fields. (Since 1.21.11 Minecraft's own answer also has in it that patrols come from the fifth day on.) */
	private static boolean patrolled(ServerLevel level, BlockPos pos) {
		return !level.getBiome(pos).is(Biomes.MUSHROOM_FIELDS);
	}

	/** Dry ground under the open sky with room to stand on, in a chunk that's loaded. */
	private static @Nullable BlockPos ground(ServerLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) {
			return null;
		}
		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
		boolean firm = level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP) && level.getFluidState(pos.below()).isEmpty();
		return firm && level.noCollision(new AABB(x, pos.getY(), z, x + 1, pos.getY() + 2, z + 1)) ? pos : null;
	}

	/** A crew around this place: a scout pilot, a pilot with armed drones, and two guards. How many of them found room. */
	public static int spawn(ServerLevel level, BlockPos pos, RandomSource random) {
		int n = 0;
		for (int i = 0; i < 4; i++) {
			BlockPos at = null;
			for (int k = 0; k < 12 && at == null; k++) {
				BlockPos p = ground(level, pos.getX() + (i == 0 ? 0 : random.nextInt(9) - 4), pos.getZ() + (i == 0 ? 0 : random.nextInt(9) - 4));
				if (p != null && Math.abs(p.getY() - pos.getY()) <= 3 && level.getEntitiesOfClass(Pillager.class, new AABB(p)).isEmpty()) at = p;
			}
			if (at == null) at = pos;
			Pillager member = member(level, at);
			if (member == null) continue;
			switch (i) {
				case 0 -> pilot(member, scouts());
				case 1 -> pilot(member, armed(level.getDifficulty()));
				default -> {
					member.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
					member.setPatrolTarget(pos);
				}
			}
			//? if >=1.21.11 {
			level.addFreshEntity(member);
			//?} else {
			/*level.addFreshEntityWithPassengers(member);
			*///?}
			n++;
		}
		return n;
	}

	private static @Nullable Pillager member(ServerLevel level, BlockPos at) {
		//? if >=1.21.11 {
		Pillager p = net.minecraft.world.entity.EntityTypes.PILLAGER.create(level, EntitySpawnReason.EVENT);
		//?} else {
		/*Pillager p = net.minecraft.world.entity.EntityTypes.PILLAGER.create(level);
		*///?}
		if (p == null) return null;
		Vec3 feet = Vec3.atBottomCenterOf(at);
		p.setPos(feet.x, Grounds.under(level, feet.add(0, 0.5, 0)), feet.z);
		p.setYRot(level.getRandom().nextFloat() * 360);
		p.addTag(MARK);
		//? if >=1.21.11 {
		p.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
		//?} elif >=1.20.5 {
		/*p.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
		*///?} else {
		/*p.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null, null);
		*///?}
		return p;
	}

	private static void pilot(Pillager p, List<ItemStack> drones) {
		p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES));
		p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RADIO));
		p.setDropChance(EquipmentSlot.HEAD, DROPS);
		p.setDropChance(EquipmentSlot.MAINHAND, DROPS);
		drones.forEach(p.getInventory()::addItem);
	}

	private static ItemStack drone() {
		ItemStack drone = new ItemStack(ModItems.DRONE);
		ItemData.set(drone, ModComponents.BATTERY_CHARGE, 1F);
		return drone;
	}

	private static List<ItemStack> scouts() {
		List<ItemStack> all = new ArrayList<>();
		for (int i = 0; i < SCOUTS; i++) all.add(drone());
		return all;
	}

	/** One on Easy, two on Normal, three on Hard, each with the lightest warhead there is. */
	private static List<ItemStack> armed(Difficulty difficulty) {
		List<ItemStack> all = new ArrayList<>();
		for (int i = 0; i < Math.max(1, difficulty.getId()); i++) {
			ItemStack drone = drone();
			ItemData.set(drone, ModComponents.WARHEAD, Warhead.of(WarheadType.HE, Warhead.MIN_TNT));
			all.add(drone);
		}
		return all;
	}
}
