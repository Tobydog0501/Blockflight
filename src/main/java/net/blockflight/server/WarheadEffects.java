package net.blockflight.server;

import java.util.ArrayList;
import java.util.List;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.ApJet;
import net.blockflight.payload.Thermobaric;
import net.blockflight.payload.Warhead;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a warhead does when it goes off, by type. The maths is in {@link Thermobaric} and {@link ApJet}; this applies it
 * to the world. Every hit counts as an explosion caused by {@code culprit} (normally the pilot). The server's
 * {@link ServerConfig#kamikazeMaxExplosionPower} caps every warhead, and {@link ServerConfig#kamikazeBreaksBlocks}
 * decides whether any of them changes blocks.
 *
 * <ul>
 * <li><b>HE</b>: a vanilla explosion, plus fragments: whoever the blast point can see (no cover between) within
 * 2.5 × power takes power × 2 × (1 − distance / radius) on top.</li>
 * <li><b>Thermal</b>: graded by how enclosed the blast point is (rays to nearby blocks, 0 = open ground, 1 = sealed);
 * the fireball reaches through open blocks, around corners and out of doors but not through walls, and hurts and burns
 * by walking distance. A weak blast, no block damage; it can light fires on the floor.</li>
 * <li><b>AP</b>: a jet along the axis (the drone's nose, or a bomb's fall) through blocks (a 1-wide hole), hurting
 * everything on its line, through the wall. Small blasts at the entry and behind the wall.</li>
 * </ul>
 */
public final class WarheadEffects {
	/** How far fragments fly at most, whatever the power (a creative warhead's 2.5 × 500 would be absurd). */
	private static final double MAX_FRAGMENT_RADIUS = 64;
	/** The blast point is backed off this far from the hit along the axis, so it's in the air in front of the block. */
	private static final double BACK_OFF = 0.15;
	private static final int MAX_FIRES = 24;

	private WarheadEffects() {
	}

	/**
	 * Sets a warhead off at {@code at}. {@code source} is what carried it (the drone or the falling bomb, already
	 * removed or about to be); {@code axis} is the unit direction it was travelling or pointing.
	 */
	public static void detonate(ServerLevel level, Warhead warhead, Entity source, @Nullable Entity culprit, Vec3 at, Vec3 axis) {
		ServerConfig cfg = ServerConfig.get();
		float power = cappedPower(warhead);
		if (power <= 0) {
			return;
		}
		Vec3 center = at.subtract(axis.scale(BACK_OFF));
		DamageSource damage = level.damageSources().explosion(source, culprit);
		switch (warhead.type()) {
			case HE -> highExplosive(level, source, damage, center, power, cfg.kamikazeBreaksBlocks);
			case THERMAL -> thermobaric(level, source, damage, center, power, cfg.kamikazeBreaksBlocks);
			case AP -> armorPiercing(level, source, damage, center, axis, power, cfg.kamikazeBreaksBlocks);
		}
	}

	/** How strong a warhead goes off here: its power, up to the server's cap. */
	public static float cappedPower(Warhead warhead) {
		return Math.min(warhead.power(), ServerConfig.get().kamikazeMaxExplosionPower);
	}

	// ------------------------------------------------------------------ HE

	private static void highExplosive(ServerLevel level, Entity source, DamageSource damage, Vec3 c, float power, boolean breakBlocks) {
		double radius = Math.min(MAX_FRAGMENT_RADIUS, 2.5 * power);
		// Who's in the open is decided before the blast takes any cover away.
		List<Entity> exposed = new ArrayList<>();
		List<Double> amounts = new ArrayList<>();
		for (Entity e : targets(level, source, c, radius)) {
			double d = e.getBoundingBox().getCenter().distanceTo(c);
			if (d >= radius) continue;
			if (clear(level, source, c, e.getBoundingBox().getCenter()) || clear(level, source, c, e.getEyePosition())) {
				exposed.add(e);
				amounts.add(power * 2 * (1 - d / radius));
			}
		}
		explode(level, source, damage, c, power, breakBlocks);
		for (int i = 0; i < exposed.size(); i++) {
			hurt(level, exposed.get(i), damage, amounts.get(i).floatValue());
		}
	}

	// ------------------------------------------------------------------ thermal

	private static void thermobaric(ServerLevel level, Entity source, DamageSource damage, Vec3 c, float power, boolean breakBlocks) {
		double radius = Thermobaric.radius(power);
		BlockPos origin = BlockPos.containing(c);
		LevelSpace space = new LevelSpace(level);
		Thermobaric.Reach reach = Thermobaric.reach(space, origin.getX(), origin.getY(), origin.getZ(), radius);
		double enclosure = Thermobaric.enclosure(space, reach);

		List<Entity> victims = new ArrayList<>();
		List<Double> distances = new ArrayList<>();
		for (Entity e : targets(level, source, c, radius + 1)) {
			AABB box = e.getBoundingBox();
			// The nearest of the blocks at its feet, middle and head that the fireball reaches.
			double d = Math.min(reach.distance(Mth.floor(e.getX()), Mth.floor(box.minY + 0.1), Mth.floor(e.getZ())),
				Math.min(reach.distance(Mth.floor(e.getX()), Mth.floor((box.minY + box.maxY) / 2), Mth.floor(e.getZ())),
					reach.distance(Mth.floor(e.getX()), Mth.floor(box.maxY - 0.1), Mth.floor(e.getZ()))));
			if (d < radius) {
				victims.add(e);
				distances.add(d);
			}
		}
		explode(level, source, damage, c, power * 0.5F, false);
		int fireTicks = Thermobaric.fireTicks(enclosure);
		for (int i = 0; i < victims.size(); i++) {
			Entity e = victims.get(i);
			hurt(level, e, damage, (float) Thermobaric.damage(power, enclosure, distances.get(i), radius));
			e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), fireTicks));
		}
		if (breakBlocks) {
			lightFires(level, reach, radius, enclosure);
		}
	}

	/** The world as the thermobaric fill sees it. */
	private static final class LevelSpace implements Thermobaric.Space {
		private final ServerLevel level;
		private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		LevelSpace(ServerLevel level) {
			this.level = level;
		}

		@Override
		public boolean open(int x, int y, int z) {
			return WarheadEffects.open(level, cursor.set(x, y, z));
		}

		/** From the heightmap, which follows every block change at once (sky light can lag a tick behind). */
		@Override
		public boolean sky(int x, int y, int z) {
			return y >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		}
	}

	/** Fires on the floor where the fireball went, more of them the more enclosed it was. */
	private static void lightFires(ServerLevel level, Thermobaric.Reach reach, double radius, double enclosure) {
		double chance = 0.08 + 0.3 * enclosure;
		List<BlockPos> spots = new ArrayList<>();
		reach.forEach((x, y, z, d) -> {
			if (d < radius * 0.7 && spots.size() < MAX_FIRES && level.getRandom().nextDouble() < chance) {
				BlockPos pos = new BlockPos(x, y, z);
				if (level.getBlockState(pos).isAir() && BaseFireBlock.canBePlacedAt(level, pos, Direction.NORTH)) {
					spots.add(pos);
				}
			}
		});
		for (BlockPos pos : spots) {
			level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
		}
	}

	// ------------------------------------------------------------------ AP

	private static void armorPiercing(ServerLevel level, Entity source, DamageSource damage, Vec3 c, Vec3 axis, float power, boolean breakBlocks) {
		ApJet jet = new ApJet(power);
		List<BlockPos> pierced = new ArrayList<>();
		double entry = -1;
		double lastExit = 0;
		double end = -1;
		double maxTravel = ApJet.MAX_DEPTH + 2 * ApJet.REACH_PAST_EXIT + 8;
		// Walk the blocks the axis passes through, in order (Amanatides & Woo).
		int x = Mth.floor(c.x);
		int y = Mth.floor(c.y);
		int z = Mth.floor(c.z);
		int stepX = axis.x > 0 ? 1 : -1;
		int stepY = axis.y > 0 ? 1 : -1;
		int stepZ = axis.z > 0 ? 1 : -1;
		double deltaX = axis.x == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / axis.x);
		double deltaY = axis.y == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / axis.y);
		double deltaZ = axis.z == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / axis.z);
		double nextX = axis.x == 0 ? Double.POSITIVE_INFINITY : (axis.x > 0 ? x + 1 - c.x : c.x - x) * deltaX;
		double nextY = axis.y == 0 ? Double.POSITIVE_INFINITY : (axis.y > 0 ? y + 1 - c.y : c.y - y) * deltaY;
		double nextZ = axis.z == 0 ? Double.POSITIVE_INFINITY : (axis.z > 0 ? z + 1 - c.z : c.z - z) * deltaZ;
		double tEnter = 0;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		while (tEnter < maxTravel) {
			double tExit = Math.min(nextX, Math.min(nextY, nextZ));
			if (tEnter > lastExit + ApJet.REACH_PAST_EXIT && (entry >= 0 || tEnter > ApJet.REACH_PAST_EXIT * 2)) {
				end = lastExit + ApJet.REACH_PAST_EXIT;
				break;
			}
			cursor.set(x, y, z);
			if (level.isOutsideBuildHeight(cursor)) {
				end = tEnter;
				break;
			}
			if (!open(level, cursor)) {
				BlockState state = level.getBlockState(cursor);
				if (!jet.pierce(state.getBlock().getExplosionResistance())) {
					if (entry < 0) entry = tEnter;
					end = tEnter;
					break;
				}
				if (entry < 0) entry = tEnter;
				pierced.add(cursor.immutable());
				lastExit = tExit;
			}
			tEnter = tExit;
			if (nextX <= nextY && nextX <= nextZ) {
				x += stepX;
				nextX += deltaX;
			} else if (nextY <= nextZ) {
				y += stepY;
				nextY += deltaY;
			} else {
				z += stepZ;
				nextZ += deltaZ;
			}
		}
		if (end < 0) end = Math.min(tEnter, maxTravel);

		Vec3 jetEnd = c.add(axis.scale(end));
		List<Entity> onLine = new ArrayList<>();
		AABB area = new AABB(c, jetEnd).inflate(ApJet.HIT_RADIUS + 1);
		for (Entity e : level.getEntitiesOfClass(Entity.class, area, e -> isTarget(e, source))) {
			if (e.getBoundingBox().inflate(ApJet.HIT_RADIUS).clip(c, jetEnd).isPresent() || e.getBoundingBox().contains(c)) {
				onLine.add(e);
			}
		}
		if (breakBlocks) {
			for (BlockPos pos : pierced) {
				level.destroyBlock(pos, false, source);
			}
		}
		float jetDamage = (float) ApJet.damage(power);
		for (Entity e : onLine) {
			hurt(level, e, damage, jetDamage);
		}
		Vec3 entryPoint = entry >= 0 ? c.add(axis.scale(Math.max(0, entry - 0.2))) : c;
		explode(level, source, damage, entryPoint, power * 0.3F, false);
		if (!pierced.isEmpty()) {
			explode(level, source, damage, c.add(axis.scale(lastExit + 0.3)), power * 0.4F, false);
		}
	}

	// ------------------------------------------------------------------ helpers

	private static void explode(ServerLevel level, Entity source, DamageSource damage, Vec3 at, float power, boolean breakBlocks) {
		if (power <= 0) return;
		level.explode(source, damage, null, at.x, at.y, at.z, power, false,
			breakBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}

	/** Living things and drones near a point (not the warhead's own carrier). */
	private static List<Entity> targets(ServerLevel level, Entity source, Vec3 c, double radius) {
		return level.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(radius), e -> isTarget(e, source));
	}

	private static boolean isTarget(Entity e, Entity source) {
		return e != source && e.isAlive() && (e instanceof LivingEntity || e instanceof DroneEntity);
	}

	/** Whether nothing solid is between two points. */
	private static boolean clear(ServerLevel level, Entity source, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source)).getType() == HitResult.Type.MISS;
	}

	/** Whether a fireball (or jet) passes freely: nothing to collide with. */
	private static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/**
	 * Extra warhead damage, on top of the vanilla blast it comes with: the hurt cooldown the blast just started would
	 * swallow it, so it's cleared first.
	 */
	private static void hurt(ServerLevel level, Entity e, DamageSource damage, float amount) {
		if (amount <= 0 || !e.isAlive()) return;
		//? if >=26.1 {
		if (e instanceof LivingEntity living) living.damageCooldownTime = 0;
		//?} else {
		/*e.invulnerableTime = 0;
		*///?}
		//? if >=1.21.2 {
		e.hurtServer(level, damage, amount);
		//?} else {
		/*e.hurt(damage, amount);
		*///?}
	}
}
