package net.blockflight.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.ApJet;
import net.blockflight.payload.BlockSet;
import net.blockflight.payload.HighExplosive;
import net.blockflight.payload.Thermobaric;
import net.blockflight.payload.Warhead;
import net.blockflight.physics.VoxelWalk;
import net.blockflight.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * What a warhead does when it goes off, by type. The maths is in {@link HighExplosive}, {@link Thermobaric} and
 * {@link ApJet}; this applies it to the world. Every hit counts as an explosion caused by {@code culprit} (normally the
 * pilot). The server's {@link ServerConfig#kamikazeMaxExplosionPower} caps every warhead, and
 * {@link ServerConfig#kamikazeBreaksBlocks} decides whether any of them changes blocks.
 *
 * <ul>
 * <li><b>HE</b>: a blast plus fragments, its own (no vanilla explosion): the reach grows with the cube root of the
 * charge (3 TNT kills an unarmoured player in the open within 4.5 blocks, see {@link HighExplosive#lethalRadius}). The
 * blast hurts and throws by how much of the victim the blast point sees; the fragments only hit whoever it can see
 * (no cover between). Glass and leaves are hardly any cover from either. Blocks: a small crater (stone only cracks where it touches) and the glass the fragments hit.</li>
 * <li><b>Thermal</b>: a pressure wave ({@link ThermobaricBlasts}) that flows through open blocks, around corners and
 * out of doors but not through walls, reflects off them and builds up where it's enclosed. It hurts by the pressure each
 * victim feels, once per echo, and pushes them the way the air goes. Glass, doors and other blocks weaker than stone
 * blow out; it can light fires on the floor.</li>
 * <li><b>AP</b>: a shaped charge along the axis (the drone's nose, or a bomb's fall): a bowl crater where it hits, a jet
 * that holes the wall, a scab off the back of it and a cone of spall behind. The jet hurts everything on its line,
 * through the wall; the spall whatever is in the cone. Small blasts at the entry and behind the wall.</li>
 * </ul>
 */
public final class WarheadEffects {
	/** The blast point is backed off this far from the hit along the axis, so it's in the air in front of the block. */
	private static final double BACK_OFF = 0.15;
	/**
	 * The strongest vanilla explosion a warhead sets off (for its hurt, push and sound). Vanilla works out which blocks
	 * an explosion would break even when it breaks none, and at creative powers that takes seconds.
	 */
	private static final float MAX_VANILLA_POWER = 16;

	/** How far (blocks) a blast of power 1 tears the fibers that lie around. That grows with the cube root of the power, as the blast's reach does. */
	private static final double TORN_FIBER = 2.2;

	/** How far (blocks) in front of it a shaped charge tears nets. */
	private static final double TORN = 1.5;

	private WarheadEffects() {
	}

	/**
	 * Sets a warhead off at {@code at}. {@code source} is what carried it (the drone or the falling bomb, already
	 * removed or about to be); {@code axis} is the unit direction it was travelling or pointing.
	 */
	public static void detonate(ServerLevel level, Warhead warhead, Entity source, @Nullable Entity culprit, Vec3 at, Vec3 axis) {
		detonate(level, warhead, source, culprit, at, axis, true);
	}

	/** As above. {@code mayBreak}: false leaves the blocks alone whatever the server's rule says. */
	public static void detonate(ServerLevel level, Warhead warhead, Entity source, @Nullable Entity culprit, Vec3 at, Vec3 axis, boolean mayBreak) {
		boolean breaks = mayBreak && ServerConfig.get().kamikazeBreaksBlocks;
		float power = cappedPower(warhead);
		if (power <= 0) {
			return;
		}
		Vec3 center = at.subtract(axis.scale(BACK_OFF));
		DamageSource damage = level.damageSources().explosion(source, culprit);
		Fibers.blast(level, center, TORN_FIBER * Math.cbrt(power));
		switch (warhead.type()) {
			case HE -> highExplosive(level, source, culprit, damage, center, power, breaks);
			case THERMAL -> thermobaric(level, source, damage, center, power, breaks);
			case AP -> armorPiercing(level, source, culprit, damage, center, axis, power, breaks);
		}
	}

	/** Whether mobs may change blocks in this world (Minecraft's rule). */
	public static boolean mobsMayBreak(ServerLevel level) {
		//? if >=1.21.11 {
		return level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
		//?} else {
		/*return level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
		*///?}
	}

	/** How strong a warhead goes off here: its power, up to the server's cap. */
	public static float cappedPower(Warhead warhead) {
		return Math.min(warhead.power(), ServerConfig.get().kamikazeMaxExplosionPower);
	}

	// ------------------------------------------------------------------ HE

	private static void highExplosive(ServerLevel level, Entity source, @Nullable Entity culprit, DamageSource damage, Vec3 c, float power,
		boolean breakBlocks) {
		double radius = HighExplosive.hurtRadius(power);
		// Who's hit, and what breaks, is decided before the blast takes any cover away.
		List<Entity> hit = new ArrayList<>();
		List<Double> amounts = new ArrayList<>();
		List<Vec3> pushes = new ArrayList<>();
		for (Entity e : targets(level, source, c, radius)) {
			Vec3 middle = e.getBoundingBox().getCenter();
			double d = middle.distanceTo(c);
			if (d >= radius) continue;
			double exposure = exposure(level, c, e);
			double fragments = Math.max(passes(level, c, middle), passes(level, c, e.getEyePosition()));
			double amount = HighExplosive.blastDamage(power, d, exposure) + fragments * HighExplosive.fragmentDamage(power, d);
			if (amount < 0.5) continue;
			Vec3 away = middle.subtract(c);
			away = away.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : away.normalize();
			hit.add(e);
			amounts.add(amount);
			pushes.add(away.scale(HighExplosive.knockback(power, d, exposure)));
		}
		HighExplosive.Result blocks = breakBlocks
			? HighExplosive.blast(WarheadBlocks.Space.forHe(level), c.x, c.y, c.z, power, level.getRandom().nextLong())
			: null;
		level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0F,
			(1.0F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F) * 0.7F);
		level.sendParticles(power >= 2 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
		for (int i = 0; i < hit.size(); i++) {
			hurt(level, hit.get(i), damage, amounts.get(i).floatValue());
			knockBack(hit.get(i), pushes.get(i), HighExplosive.MAX_KNOCKBACK);
		}
		if (blocks != null) {
			WarheadBlocks.destroy(level, blocks.crater(), true, false, culprit);
			WarheadBlocks.destroy(level, blocks.shattered(), true, true, culprit);
		}
	}

	// ------------------------------------------------------------------ thermal

	private static void thermobaric(ServerLevel level, Entity source, DamageSource damage, Vec3 c, float power, boolean breakBlocks) {
		ThermobaricBlasts.start(level, source, damage, c, power, breakBlocks);
	}

	// ------------------------------------------------------------------ AP

	private static void armorPiercing(ServerLevel level, Entity source, @Nullable Entity culprit, DamageSource damage, Vec3 c, Vec3 axis,
		float power, boolean breakBlocks) {
		// Worked out against the blocks as they are, whether or not it may break them: the jet still goes through.
		ApJet.Shot shot = ApJet.fire(WarheadBlocks.Space.forAp(level), c.x, c.y, c.z, axis.x, axis.y, axis.z, power);
		Map<Entity, Float> hits = new LinkedHashMap<>();
		// The jet: everything on its line. It's looked for from a little behind the charge, as a line that starts inside a box doesn't hit it, and who's hit by the drone
		// itself is that close. But only what's in front of the charge counts.
		Vec3 behind = c.subtract(axis.scale(2 * ApJet.HIT_RADIUS));
		Vec3 jetEnd = c.add(axis.scale(shot.end));
		float jetDamage = (float) ApJet.damage(power);
		for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(c, jetEnd).inflate(ApJet.HIT_RADIUS + 1), e -> isTarget(e, source))) {
			boolean ahead = e.getBoundingBox().getCenter().subtract(c).dot(axis) > 0;
			if (ahead && e.getBoundingBox().inflate(ApJet.HIT_RADIUS).clip(behind, jetEnd).isPresent() || e.getBoundingBox().contains(c)) {
				hits.put(e, jetDamage);
			}
		}
		// The spall: whatever is in the cone, by the strongest ray that gets to it.
		if (!shot.spall.isEmpty()) {
			double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
			double[] hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
			for (ApJet.Spall s : shot.spall) {
				double[] ends = {s.x(), s.y(), s.z(), s.x() + s.dx() * s.reach(), s.y() + s.dy() * s.reach(), s.z() + s.dz() * s.reach()};
				for (int i = 0; i < 6; i++) {
					lo[i % 3] = Math.min(lo[i % 3], ends[i]);
					hi[i % 3] = Math.max(hi[i % 3], ends[i]);
				}
			}
			AABB area = new AABB(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]).inflate(ApJet.SPALL_HIT_RADIUS + 1);
			for (Entity e : level.getEntitiesOfClass(Entity.class, area, e -> isTarget(e, source))) {
				AABB box = e.getBoundingBox().inflate(ApJet.SPALL_HIT_RADIUS);
				double best = 0;
				for (ApJet.Spall s : shot.spall) {
					Vec3 from = new Vec3(s.x(), s.y(), s.z());
					Vec3 to = from.add(s.dx() * s.reach(), s.dy() * s.reach(), s.dz() * s.reach());
					Optional<Vec3> hit = box.clip(from, to);
					double d = hit.isPresent() ? hit.get().distanceTo(from) : box.contains(from) ? 0 : -1;
					if (d >= 0) best = Math.max(best, s.strengthAt(d, shot.spallLength));
				}
				if (best > 0) hits.merge(e, (float) (ApJet.SPALL_DAMAGE * power * best), Math::max);
			}
		}
		if (breakBlocks) {
			BlockSet broken = shot.broken();
			// The net it hit, if it was one: the jet goes through it, but it's torn.
			for (double t = 0; t <= TORN; t += 0.25) {
				BlockPos pos = BlockPos.containing(c.add(axis.scale(t)));
				if (level.getBlockState(pos).is(ModBlocks.DRONE_NET)) broken.add(pos.getX(), pos.getY(), pos.getZ());
			}
			WarheadBlocks.destroy(level, broken, false, true, culprit);
		}
		hits.forEach((e, amount) -> hurt(level, e, damage, amount));
		Vec3 entryPoint = shot.entry >= 0 ? c.add(axis.scale(Math.max(0, shot.entry - 0.2))) : c;
		explode(level, source, damage, entryPoint, power * 0.3F);
		if (shot.lastExit >= 0) {
			Vec3 exit = c.add(axis.scale(shot.lastExit + 0.3));
			explode(level, source, damage, exit, power * 0.4F);
		}
		// The spall spraying out of the back of the wall, along some of its rays.
		int step = Math.max(1, shot.spall.size() / 32);
		for (int i = 0; i < shot.spall.size(); i += step) {
			ApJet.Spall s = shot.spall.get(i);
			level.sendParticles(ParticleTypes.CRIT, s.x(), s.y(), s.z(), 0, s.dx(), s.dy(), s.dz(), 1.2);
		}
	}

	// ------------------------------------------------------------------ helpers

	/** A vanilla explosion that breaks nothing, for its hurt, push and sound: at most {@link #MAX_VANILLA_POWER}. */
	private static void explode(ServerLevel level, Entity source, DamageSource damage, Vec3 at, float power) {
		if (power <= 0) return;
		power = Math.min(power, MAX_VANILLA_POWER);
		level.explode(source, damage, null, at.x, at.y, at.z, power, false, Level.ExplosionInteraction.NONE);
	}

	/** Living things and drones near a point (not the warhead's own carrier). */
	static List<Entity> targets(ServerLevel level, Entity source, Vec3 c, double radius) {
		return level.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(radius), e -> isTarget(e, source));
	}

	static boolean isTarget(Entity e, Entity source) {
		return e != source && e.isAlive() && (e instanceof LivingEntity || e instanceof DroneEntity);
	}

	/**
	 * How much of {@code e} the blast gets to (0..1): the average of {@link #passes} over the points vanilla explosions
	 * check (a grid about half a block apart over its bounding box).
	 */
	private static double exposure(ServerLevel level, Vec3 c, Entity e) {
		AABB box = e.getBoundingBox();
		double stepX = 1 / ((box.maxX - box.minX) * 2 + 1);
		double stepY = 1 / ((box.maxY - box.minY) * 2 + 1);
		double stepZ = 1 / ((box.maxZ - box.minZ) * 2 + 1);
		double offsetX = (1 - Math.floor(1 / stepX) * stepX) / 2;
		double offsetZ = (1 - Math.floor(1 / stepZ) * stepZ) / 2;
		double sum = 0;
		int points = 0;
		for (double i = 0; i <= 1; i += stepX) {
			for (double j = 0; j <= 1; j += stepY) {
				for (double k = 0; k <= 1; k += stepZ) {
					sum += passes(level, c, new Vec3(box.minX + (box.maxX - box.minX) * i + offsetX, box.minY + (box.maxY - box.minY) * j,
						box.minZ + (box.maxZ - box.minZ) * k + offsetZ));
					points++;
				}
			}
		}
		return points == 0 ? 0 : sum / points;
	}

	/**
	 * How much of a blast's or a fragment's punch gets from one point to another (0..1): nothing past something solid,
	 * a little less for each glass-weak block on the way (they shatter), see {@link HighExplosive#pastPanes}.
	 */
	private static double passes(ServerLevel level, Vec3 from, Vec3 to) {
		Vec3 line = to.subtract(from);
		double length = line.length();
		if (length < 1e-6) return 1;
		VoxelWalk w = new VoxelWalk(from.x, from.y, from.z, line.x / length, line.y / length, line.z / length);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int panes = 0;
		while (w.enter < length) {
			BlockState state = level.getBlockState(pos.set(w.x, w.y, w.z));
			if (!state.isAir()) {
				VoxelShape shape = obstacle(level, pos, state);
				if (!shape.isEmpty() && shape.clip(from, to, pos) != null
					&& (state.getBlock().getExplosionResistance() > HighExplosive.FRAGILE || ++panes > HighExplosive.MAX_PANES)) {
					return 0;
				}
			}
			w.next();
		}
		return HighExplosive.pastPanes(panes);
	}

	/** Pushes {@code e} by {@code v} (blocks per tick, at most {@code max}), less for explosion-proof things; drones fly themselves. */
	static void knockBack(Entity e, Vec3 v, double max) {
		if (e instanceof DroneEntity || !e.isAlive()) return;
		if (e instanceof Player player && (player.isSpectator() || player.isCreative() && player.getAbilities().flying)) return;
		if (v.length() > max) v = v.normalize().scale(max);
		if (e instanceof LivingEntity living) {
			//? if >=1.21 {
			v = v.scale(Math.max(0, 1 - living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.EXPLOSION_KNOCKBACK_RESISTANCE)));
			//?} else {
			/*v = v.scale(net.minecraft.world.item.enchantment.ProtectionEnchantment.getExplosionKnockbackAfterDampener(living, 1.0));
			*///?}
		}
		if (v.lengthSqr() < 1e-6) return;
		e.setDeltaMovement(e.getDeltaMovement().add(v));
		//? if >=26.1 {
		e.syncVelocity = true;
		//?} else {
		/*e.hurtMarked = true;
		*///?}
	}

	/** What of a block is in a blast's way. A net is mostly holes: it shields nobody. */
	static VoxelShape obstacle(ServerLevel level, BlockPos pos, BlockState state) {
		return state.is(ModBlocks.DRONE_NET) ? Shapes.empty() : state.getCollisionShape(level, pos);
	}

	/** Whether a pressure wave passes freely: nothing to collide with. */
	static boolean open(ServerLevel level, BlockPos pos) {
		return obstacle(level, pos, level.getBlockState(pos)).isEmpty();
	}

	/**
	 * Extra warhead damage, on top of the vanilla blast it comes with: the hurt cooldown the blast just started would
	 * swallow it, so it's cleared first.
	 */
	static void hurt(ServerLevel level, Entity e, DamageSource damage, float amount) {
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
