package net.blockflight.npc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.server.Grounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * A pillager with goggles and a radio. With plain drones it scouts: one circles over where a player was when it set off. When it has seen somebody for five seconds in
 * all, a horn sounds, the crew's guards set out, and a pilot with armed drones sends one to the place where they were seen at that moment.
 */
final class EnemyPilot extends Pilot {
	/** How far away (blocks) it goes for players, and how far its crew is spread. */
	private static final double REACH = 96;
	private static final double CREW = 32;
	/** How long one circles (seconds), and how long it takes to get the next one ready (ticks). */
	private static final double SCOUTING = 140;
	private static final int BETWEEN = 600;
	/** A scout has to see somebody for this long in all (ticks) until it's sure. */
	private static final int SURE = 100;
	/** What it saw is good for this long (ticks). */
	private static final int FRESH = 20;
	/** From the horn until the first armed drone sets off, and from one to the next (ticks). */
	private static final int READY = 50;
	private static final int NEXT = 400;
	private static final int LOOK_EVERY = 5;
	/** Its camera needs this much light on somebody (0..15): it's a daylight camera. */
	private static final int LIGHT = 7;
	/** After this long (ticks) a crew that came by itself moves on. */
	private static final int STAY = 15 * 60 * 20;

	/** What its scout has seen of somebody on this flight. */
	private static final class Sighting {
		private Vec3 place = Vec3.ZERO;
		private int seen;
		private long last;
		private long sure = -1;
	}

	private final Map<UUID, Sighting> sightings = new HashMap<>();
	private final int channel;
	private int here;

	EnemyPilot(Mob mob) {
		super(mob);
		// Any but the last, which players' pilots use.
		channel = Math.floorMod(mob.getUUID().hashCode(), DroneEntity.VIDEO_CHANNELS - 1);
	}

	@Override
	@Nullable UUID owner() {
		return null;
	}

	@Override
	UUID culprit() {
		return mob.getUUID();
	}

	@Override
	int channel() {
		return channel;
	}

	@Override
	void work() {
		// It has work to do, so it doesn't vanish as mobs do that nobody looks at.
		mob.setNoActionTime(0);
		here++;
		if (flying != null) {
			if (mob.tickCount % LOOK_EVERY == 0 && !flying.drone().isPayloadArmed()) look(flying.drone());
			return;
		}
		if (here > STAY && CrewSpawner.cameByItself(mob)) {
			moveOn();
			return;
		}
		if (wait > 0) {
			return;
		}
		int armed = ServerConfig.get().enemyKamikazes ? find(Pilot::loaded) : -1;
		Sighting target = armed >= 0 ? sure() : null;
		if (target != null) {
			Vec3 place = target.place;
			DroneEntity drone = launch(armed, home -> Routes.toSpot(home, new Vector3d(place.x, place.y + 0.6, place.z), FAST, Grounds.of(level())), null);
			wait = drone != null ? NEXT : 40;
			return;
		}
		int plain = find(Pilot::plain);
		ServerPlayer player = plain >= 0 ? nearest() : null;
		if (player == null) {
			wait = 20;
			return;
		}
		sightings.clear();
		Vector3d middle = new Vector3d(player.getX(), player.getY(), player.getZ());
		boolean clockwise = mob.getRandom().nextBoolean();
		DroneEntity drone = launch(plain, home -> Routes.scouting(home, middle.x, middle.z, RADIUS, HEIGHT, SPEED, SCOUTING, clockwise, Grounds.of(level())), middle);
		wait = drone != null ? BETWEEN : 40;
	}

	@Override
	void landed(Air air) {
		if (!air.drone().isPayloadArmed()) wait = BETWEEN;
	}

	/** The whole crew packs up and goes: from now on they're an ordinary patrol, on its way somewhere else. */
	private void moveOn() {
		List<Pillager> crew = level().getEntitiesOfClass(Pillager.class, mob.getBoundingBox().inflate(CREW), CrewSpawner::cameByItself);
		BlockPos far = mob.blockPosition().offset((mob.getRandom().nextBoolean() ? 1 : -1) * 400, 0, (mob.getRandom().nextBoolean() ? 1 : -1) * 400);
		for (Pillager p : crew) {
			if (DronePilots.isPilot(p)) {
				p.getInventory().addItem(p.getItemBySlot(EquipmentSlot.HEAD).copy());
				p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			}
			p.setPatrolTarget(far);
		}
		crew.get(0).setPatrolLeader(true);
	}

	/** Whether an enemy would do them any harm. */
	private static boolean fairGame(ServerPlayer p) {
		return p.isAlive() && !p.isCreative() && !p.isSpectator();
	}

	private @Nullable ServerPlayer nearest() {
		ServerPlayer best = null;
		double closest = REACH * REACH;
		for (ServerPlayer p : level().players()) {
			double d = p.distanceToSqr(mob);
			if (d < closest && fairGame(p)) {
				best = p;
				closest = d;
			}
		}
		return best;
	}

	private void look(DroneEntity scout) {
		long now = level().getGameTime();
		for (ServerPlayer p : level().players()) {
			if (!fairGame(p) || level().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition())) < LIGHT || !sees(scout, p)) continue;
			Sighting s = sightings.computeIfAbsent(p.getUUID(), id -> new Sighting());
			s.place = p.position();
			s.last = now;
			s.seen += LOOK_EVERY;
			if (s.seen >= SURE && s.sure < 0) {
				s.sure = now;
				alarm(s.place);
			}
		}
	}

	/** Its scout is sure: a horn, and the guards set out on foot for the place. */
	private void alarm(Vec3 place) {
		level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 8F, 1F);
		List<Pillager> crew = level().getEntitiesOfClass(Pillager.class, mob.getBoundingBox().inflate(CREW), g -> g.isAlive() && !DronePilots.isPilot(g));
		crew.forEach(g -> g.setPatrolTarget(BlockPos.containing(place)));
	}

	/** Somebody whom a scout of its crew is sure about and sees right now. */
	private @Nullable Sighting sure() {
		long now = level().getGameTime();
		for (Pilot p : DronePilots.all()) {
			if (!(p instanceof EnemyPilot other) || other.level() != level() || other.mob.distanceToSqr(mob) > CREW * CREW) continue;
			for (Sighting s : other.sightings.values()) {
				if (s.sure >= 0 && now - s.sure >= READY && now - s.last <= FRESH && s.place.distanceToSqr(mob.position()) < REACH * REACH) return s;
			}
		}
		return null;
	}
}
