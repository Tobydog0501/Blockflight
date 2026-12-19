package net.blockflight.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.ApJet;
import net.blockflight.payload.HighExplosive;
import net.blockflight.payload.Thermobaric;
import net.blockflight.payload.Warhead;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a warhead does when it goes off, by type. The maths is in {@link HighExplosive}, {@link Thermobaric} and
 * {@link ApJet}; this applies it to the world. Every hit counts as an explosion caused by {@code culprit} (normally the
 * pilot). The server's {@link ServerConfig#kamikazeMaxExplosionPower} caps every warhead, and
 * {@link ServerConfig#kamikazeBreaksBlocks} decides whether any of them changes blocks.
 *
 * <ul>
 * <li><b>HE</b>: a blast plus fragments. The blast hurts and throws like a vanilla explosion; the fragments hit whoever
 * the blast point can see (no cover between) within 2.5 × power for power × 2 × (1 − distance / radius) on top. Blocks:
 * a small crater (stone only cracks where it touches) and the glass the fragments hit.</li>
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
			case HE -> highExplosive(level, source, culprit, damage, center, power, cfg.kamikazeBreaksBlocks);
			case THERMAL -> thermobaric(level, source, damage, center, power, cfg.kamikazeBreaksBlocks);
			case AP -> armorPiercing(level, source, culprit, damage, center, axis, power, cfg.kamikazeBreaksBlocks);
		}
	}

	/** How strong a warhead goes off here: its power, up to the server's cap. */
	public static float cappedPower(Warhead warhead) {
		return Math.min(warhead.power(), ServerConfig.get().kamikazeMaxExplosionPower);
	}

	// ------------------------------------------------------------------ HE

	private static void highExplosive(ServerLevel level, Entity source, @Nullable Entity culprit, DamageSource damage, Vec3 c, float power,
		boolean breakBlocks) {
		double radius = HighExplosive.fragmentRadius(power);
		// Who's in the open, and what breaks, is decided before the blast takes any cover away.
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
		HighExplosive.Result blocks = breakBlocks
			? HighExplosive.blast(new WarheadBlocks.Space(level, true), c.x, c.y, c.z, power, level.getRandom().nextLong())
			: null;
		explode(level, source, damage, c, power);
		if (power >= 2) level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
		for (int i = 0; i < exposed.size(); i++) {
			hurt(level, exposed.get(i), damage, amounts.get(i).floatValue());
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
		ApJet.Shot shot = ApJet.fire(new WarheadBlocks.Space(level, false), c.x, c.y, c.z, axis.x, axis.y, axis.z, power);
		Map<Entity, Float> hits = new LinkedHashMap<>();
		// The jet: everything on its line.
		Vec3 jetEnd = c.add(axis.scale(shot.end));
		float jetDamage = (float) ApJet.damage(power);
		for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(c, jetEnd).inflate(ApJet.HIT_RADIUS + 1), e -> isTarget(e, source))) {
			if (e.getBoundingBox().inflate(ApJet.HIT_RADIUS).clip(c, jetEnd).isPresent() || e.getBoundingBox().contains(c)) {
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
			WarheadBlocks.destroy(level, shot.broken(), false, true, culprit);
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

	/** Whether nothing solid is between two points. */
	private static boolean clear(ServerLevel level, Entity source, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source)).getType() == HitResult.Type.MISS;
	}

	/** Whether a pressure wave passes freely: nothing to collide with. */
	static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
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
