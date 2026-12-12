package net.blockflight.ai;

import net.blockflight.Blockflight;
import net.blockflight.compat.TaczCompat;
import net.blockflight.config.ServerConfig;
import net.blockflight.entity.DroneEntity;
import net.blockflight.mixin.AbstractSkeletonInvoker;
import net.blockflight.mixin.BlazeInvoker;
import net.blockflight.mixin.ShulkerInvoker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Witch;
//? if >=1.21 {
import net.minecraft.world.entity.monster.breeze.Breeze;
//?}
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
//? if >=1.21 {
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
//?}
//? if >=1.21.11 {
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
//?} else {
/*import net.minecraft.world.entity.projectile.ThrownPotion;
*///?}
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
//? if >=1.20.5 {
import net.minecraft.world.item.alchemy.PotionContents;
//?} else {
/*import net.minecraft.world.item.alchemy.PotionUtils;
*///?}
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * How each kind of hostile ranged mob shoots at a drone: the same weapon, projectile, sounds and timing as its vanilla
 * attack, but aimed (with {@link Ballistics}) at a drone instead of a living target, which vanilla AI can't do.
 */
public final class DroneAttacks {
	private static final double RAD_TO_DEG = 180 / Math.PI;
	// Vanilla level events.
	private static final int GHAST_WARN = 1015;
	private static final int GHAST_SHOOT = 1016;
	private static final int BLAZE_SHOOT = 1018;

	private DroneAttacks() {
	}

	/** Whether this mob can ever shoot at drones (it gets the goal); whether it can right now is {@link #forMob}. */
	public static boolean canEverShoot(Mob mob) {
		//? if >=1.21 {
		if (mob instanceof Breeze) return true;
		//?}
		return mob instanceof Enemy
			&& (mob instanceof RangedAttackMob || mob instanceof Blaze || mob instanceof Ghast || mob instanceof Shulker);
	}

	/** The attack this mob can make right now (it holds the weapon for it...), or null. */
	public static @Nullable Attack forMob(Mob mob) {
		if (mob instanceof Blaze blaze) return new BlazeFireballs(blaze);
		if (mob instanceof Ghast ghast) return new GhastFireball(ghast);
		//? if >=1.21 {
		if (mob instanceof Breeze breeze) return new WindCharge(breeze);
		//?}
		if (mob instanceof Shulker shulker) return new ShulkerBullets(shulker);
		if (mob instanceof Witch witch) return witch.isDrinkingPotion() ? null : new SplashPotion(witch);
		if (!(mob instanceof RangedAttackMob)) return null;
		// A TaCZ gun (e.g. given to pillagers by an add-on) goes before whatever vanilla weapon the mob could use.
		if (TaczCompat.isGun(mob.getMainHandItem())) return new TaczGun(mob);
		if (mob instanceof CrossbowAttackMob && hand(mob, CrossbowItem.class) != null) return new Crossbow(mob);
		if (hand(mob, BowItem.class) != null) return new Bow(mob);
		if (hand(mob, TridentItem.class) != null) return new Trident(mob);
		return null;
	}

	/** The hand holding an item of this kind (main hand first), or null. */
	static @Nullable InteractionHand hand(Mob mob, Class<? extends Item> kind) {
		if (kind.isInstance(mob.getMainHandItem().getItem())) return InteractionHand.MAIN_HAND;
		if (kind.isInstance(mob.getOffhandItem().getItem())) return InteractionHand.OFF_HAND;
		return null;
	}

	/**
	 * Vanilla's spread for bows, crossbows and tridents (10 on easy, 6 on normal, 2 on hard), scaled by the server's
	 * mob accuracy rule.
	 */
	static float uncertainty(ServerLevel level) {
		return (14 - level.getDifficulty().getId() * 4) * spreadScale();
	}

	/** What the server's mob accuracy rule multiplies a shot's random spread by (1 = vanilla). */
	static float spreadScale() {
		return Accuracy.spreadScale(ServerConfig.get().mobAccuracyPercent);
	}

	/** Aims from {@code from} at the drone's middle, leading it (as much as the server's mob accuracy rule allows). */
	static Ballistics.@Nullable Shot aim(Ballistics.Model model, Vec3 from, DroneEntity drone) {
		Vec3 c = drone.getBoundingBox().getCenter();
		Vec3 v = drone.getDeltaMovement().scale(Accuracy.leadScale(ServerConfig.get().mobAccuracyPercent));
		Ballistics.Shot shot = Ballistics.aim(model, from.x, from.y, from.z, c.x, c.y, c.z, v.x, v.y, v.z);
		if (shot == null && ShootDroneGoal.DEBUG) {
			Blockflight.LOGGER.info("[shoot-drone] no aim from {} at {} moving {} ({})", from, c, v, model);
		}
		return shot;
	}

	/** Shoots the projectile along the shot and adds it to the world. */
	static void launch(ServerLevel level, Projectile projectile, ItemStack stack, Ballistics.Shot shot, float speed, float inaccuracy) {
		//? if >=1.21.2 {
		Projectile.spawnProjectileUsingShoot(projectile, level, stack, shot.x(), shot.y(), shot.z(), speed, inaccuracy);
		//?} else {
		/*projectile.shoot(shot.x(), shot.y(), shot.z(), speed, inaccuracy);
		level.addFreshEntity(projectile);
		*///?}
	}

	/** One mob's way of shooting at a drone, made fresh each time the goal starts. */
	public abstract static class Attack {
		final Mob mob;

		Attack(Mob mob) {
			this.mob = mob;
		}

		/** Furthest it shoots (blocks), before the mob's own follow range is applied. */
		abstract double range();

		/** Whether the mob can still make this attack (still holds the weapon...). */
		boolean usable() {
			return true;
		}

		void start() {
		}

		/** Every tick while engaged. {@code seen}: the mob can see the drone. */
		abstract void tick(ServerLevel level, DroneEntity drone, boolean seen);

		void stop() {
		}
	}

	// ------------------------------------------------------------------ bow (skeletons, illusioners)

	static final class Bow extends Attack {
		private int cooldown;

		Bow(Mob mob) {
			super(mob);
		}

		@Override
		double range() {
			return 32;
		}

		@Override
		boolean usable() {
			return hand(mob, BowItem.class) != null;
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (mob.isUsingItem()) {
				int pull = mob.getTicksUsingItem();
				if (seen && pull >= 20) {
					mob.stopUsingItem();
					shoot(level, drone, BowItem.getPowerForTime(pull));
					cooldown = level.getDifficulty().getId() >= 3 ? 20 : 40;
				}
			} else if (--cooldown <= 0 && seen) {
				InteractionHand hand = hand(mob, BowItem.class);
				if (hand != null) {
					mob.startUsingItem(hand);
				}
			}
		}

		private void shoot(ServerLevel level, DroneEntity drone, float power) {
			InteractionHand hand = hand(mob, BowItem.class);
			if (hand == null) {
				return;
			}
			ItemStack bow = mob.getItemInHand(hand);
			ItemStack ammo = mob.getProjectile(bow);
			// Skeletons make their own arrows (a stray's slow you, a bogged's poison you).
			//? if >=1.21 {
			AbstractArrow arrow = mob instanceof AbstractSkeleton skeleton
				? ((AbstractSkeletonInvoker) skeleton).blockflight$getArrow(ammo, power, bow)
				: ProjectileUtil.getMobArrow(mob, ammo, power, bow);
			//?} else {
			/*AbstractArrow arrow = mob instanceof AbstractSkeleton skeleton
				? ((AbstractSkeletonInvoker) skeleton).blockflight$getArrow(ammo, power)
				: ProjectileUtil.getMobArrow(mob, ammo, power);
			*///?}
			Ballistics.Shot shot = aim(Ballistics.Model.arrow(1.6), arrow.position(), drone);
			if (shot == null) {
				return;
			}
			launch(level, arrow, ammo, shot, 1.6F, uncertainty(level));
			mob.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (mob.getRandom().nextFloat() * 0.4F + 0.8F));
		}

		@Override
		void stop() {
			mob.stopUsingItem();
		}
	}

	// ------------------------------------------------------------------ crossbow (pillagers, piglins)

	static final class Crossbow extends Attack {
		private enum State { UNCHARGED, CHARGING, CHARGED, READY }

		private State state = State.UNCHARGED;
		private int delay;

		Crossbow(Mob mob) {
			super(mob);
		}

		@Override
		double range() {
			return 32;
		}

		@Override
		boolean usable() {
			return hand(mob, CrossbowItem.class) != null;
		}

		@Override
		void start() {
			InteractionHand hand = hand(mob, CrossbowItem.class);
			if (hand != null && CrossbowItem.isCharged(mob.getItemInHand(hand))) {
				state = State.CHARGED;
				delay = 5;
			}
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			CrossbowAttackMob shooter = (CrossbowAttackMob) mob;
			InteractionHand hand = hand(mob, CrossbowItem.class);
			if (hand == null) {
				return;
			}
			State before = state;
			switch (state) {
				case UNCHARGED -> {
					if (CrossbowItem.isCharged(mob.getItemInHand(hand))) {
						// Loaded already (by its own attack on its target, or picked up loaded): no need to charge again.
						state = State.CHARGED;
						delay = 5;
					} else if (seen) {
						mob.startUsingItem(hand);
						shooter.setChargingCrossbow(true);
						state = State.CHARGING;
					}
				}
				case CHARGING -> {
					if (!mob.isUsingItem()) {
						state = State.UNCHARGED;
					//? if >=1.21 {
					} else if (mob.getTicksUsingItem() >= CrossbowItem.getChargeDuration(mob.getUseItem(), mob)) {
					//?} else {
					/*} else if (mob.getTicksUsingItem() >= CrossbowItem.getChargeDuration(mob.getUseItem())) {
					*///?}
						mob.releaseUsingItem(); // loads it
						shooter.setChargingCrossbow(false);
						delay = 20 + mob.getRandom().nextInt(20);
						state = State.CHARGED;
					}
				}
				case CHARGED -> {
					if (--delay <= 0) {
						state = State.READY;
					}
				}
				case READY -> {
					if (--delay > 0 || !seen) {
						break;
					}
					if (shoot(level, drone, hand)) {
						state = State.UNCHARGED;
					} else {
						delay = 5; // can't be reached from here right now: hold the loaded crossbow and look again soon
					}
				}
			}
			if (state != before) {
				ShootDroneGoal.trace(mob, "crossbow {} -> {} (using {}, {} ticks, charged {})", before, state, mob.isUsingItem(), mob.getTicksUsingItem(),
					CrossbowItem.isCharged(mob.getItemInHand(hand)));
			}
		}

		/**
		 * Turns the mob to face along the aimed shot and fires the crossbow without a target, so it shoots where the
		 * mob looks (multishot, piercing and rockets all work as usual).
		 */
		private boolean shoot(ServerLevel level, DroneEntity drone, InteractionHand hand) {
			ItemStack stack = mob.getItemInHand(hand);
			if (!(stack.getItem() instanceof CrossbowItem crossbow)) {
				return false;
			}
			Ballistics.Shot shot = aim(Ballistics.Model.arrow(1.6), new Vec3(mob.getX(), mob.getEyeY() - 0.1, mob.getZ()), drone);
			if (shot == null) {
				return false;
			}
			float yaw = (float) (Math.atan2(shot.z(), shot.x()) * RAD_TO_DEG) - 90F;
			float pitch = (float) (-Math.atan2(shot.y(), Math.sqrt(shot.x() * shot.x() + shot.z() * shot.z())) * RAD_TO_DEG);
			mob.setYRot(yaw);
			mob.setYHeadRot(yaw);
			mob.setXRot(pitch);
			//? if >=1.21 {
			crossbow.performShooting(level, mob, hand, stack, 1.6F, uncertainty(level), null);
			//?} else {
			/*CrossbowItem.performShooting(level, mob, hand, stack, 1.6F, uncertainty(level));
			*///?}
			((CrossbowAttackMob) mob).onCrossbowAttackPerformed();
			return true;
		}

		@Override
		void stop() {
			if (mob.isUsingItem()) {
				mob.stopUsingItem();
				((CrossbowAttackMob) mob).setChargingCrossbow(false);
			}
		}
	}

	// ------------------------------------------------------------------ TaCZ gun (NeoForge, through TaczCompat)

	static final class TaczGun extends Attack {
		/** Ticks between seeing the drone and the first shot. */
		private static final int REACTION_TICKS = 10;
		/** At most one shot this often, however fast the gun fires, so the drone isn't gone the moment it's seen. */
		private static final int SHOT_TICKS = 4;
		private int cooldown = REACTION_TICKS;
		private boolean drawn;

		TaczGun(Mob mob) {
			super(mob);
		}

		@Override
		double range() {
			return 48;
		}

		@Override
		boolean usable() {
			return TaczCompat.isGun(mob.getMainHandItem());
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (--cooldown > 0 || !seen) {
				return;
			}
			TaczCompat.Bullet bullet = TaczCompat.bullet(mob);
			Ballistics.Shot shot = bullet == null ? null
				: aim(Ballistics.Model.bullet(bullet.speed(), bullet.gravity(), bullet.friction()), mob.getEyePosition(), drone);
			if (shot == null) {
				cooldown = 10;
				return;
			}
			// On top of the gun's own spread a little more, by difficulty (a third of a bow's: guns fire often).
			float spread = uncertainty(level) * 0.15F;
			float yaw = (float) (Math.atan2(shot.z(), shot.x()) * RAD_TO_DEG) - 90F + (float) mob.getRandom().triangle(0, spread);
			float pitch = (float) (-Math.atan2(shot.y(), Math.sqrt(shot.x() * shot.x() + shot.z() * shot.z())) * RAD_TO_DEG)
				+ (float) mob.getRandom().triangle(0, spread);
			mob.setYRot(yaw);
			mob.setYHeadRot(yaw);
			mob.setXRot(pitch);
			String result = TaczCompat.shoot(mob, pitch, yaw);
			cooldown = switch (result) {
				case "SUCCESS" -> SHOT_TICKS;
				// UNKNOWN_FAIL: TaCZ's shot timing isn't set up for a gun that was never drawn. Draw it (once) and retry.
				case "NOT_DRAW", "UNKNOWN_FAIL" -> {
					if (drawn && result.equals("UNKNOWN_FAIL")) {
						yield 20;
					}
					drawn = true;
					TaczCompat.draw(mob);
					yield 2;
				}
				case "NO_AMMO" -> {
					TaczCompat.reload(mob);
					yield 10;
				}
				case "NEED_BOLT" -> {
					TaczCompat.bolt(mob);
					yield 5;
				}
				// Busy (COOL_DOWN, IS_RELOADING, IS_DRAWING, IS_BOLTING...): try again next tick.
				case "COOL_DOWN", "IS_RELOADING", "IS_DRAWING", "IS_BOLTING", "IS_SPRINTING", "IS_MELEE" -> 1;
				default -> 40;
			};
			if (cooldown != 1 || result.equals("SUCCESS")) {
				ShootDroneGoal.trace(mob, "TaCZ gun: {}", result);
			}
		}
	}

	// ------------------------------------------------------------------ trident (drowned)

	static final class Trident extends Attack {
		private int cooldown = 20;

		Trident(Mob mob) {
			super(mob);
		}

		@Override
		double range() {
			return 20;
		}

		@Override
		boolean usable() {
			return hand(mob, TridentItem.class) != null;
		}

		@Override
		void start() {
			InteractionHand hand = hand(mob, TridentItem.class);
			if (hand != null) {
				mob.startUsingItem(hand); // raises it
			}
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (--cooldown > 0 || !seen) {
				return;
			}
			InteractionHand hand = hand(mob, TridentItem.class);
			if (hand == null) {
				return;
			}
			ItemStack held = mob.getItemInHand(hand);
			ThrownTrident trident = new ThrownTrident(level, mob, held.is(Items.TRIDENT) ? held : new ItemStack(Items.TRIDENT));
			Ballistics.Shot shot = aim(Ballistics.Model.arrow(1.6), trident.position(), drone);
			if (shot == null) {
				cooldown = 10;
				return;
			}
			launch(level, trident, held, shot, 1.6F, uncertainty(level));
			mob.playSound(SoundEvents.DROWNED_SHOOT, 1.0F, 1.0F / (mob.getRandom().nextFloat() * 0.4F + 0.8F));
			cooldown = 40;
		}

		@Override
		void stop() {
			mob.stopUsingItem();
		}
	}

	// ------------------------------------------------------------------ splash potion (witches)

	static final class SplashPotion extends Attack {
		private final Witch witch;
		private int cooldown = 20;

		SplashPotion(Witch witch) {
			super(witch);
			this.witch = witch;
		}

		@Override
		double range() {
			return 16;
		}

		@Override
		boolean usable() {
			return !witch.isDrinkingPotion();
		}

		@Override
		void stop() {
			witch.getNavigation().stop();
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (--cooldown > 0 || !seen) {
				return;
			}
			//? if >=1.20.5 {
			ItemStack potion = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HARMING);
			//?} else {
			/*ItemStack potion = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.HARMING);
			*///?}
			//? if >=1.21.11 {
			ThrownSplashPotion thrown = new ThrownSplashPotion(level, witch, potion);
			//?} else {
			/*ThrownPotion thrown = new ThrownPotion(level, witch);
			thrown.setItem(potion);
			*///?}
			Ballistics.Shot shot = aim(Ballistics.Model.thrown(0.75, 0.05), thrown.position(), drone);
			if (shot == null) {
				// A potion doesn't carry far: walk closer, as a witch does to reach its target.
				witch.getNavigation().moveTo(drone.getX(), drone.getY(), drone.getZ(), 1.0);
				cooldown = 10;
				return;
			}
			witch.getNavigation().stop();
			launch(level, thrown, potion, shot, 0.75F, uncertainty(level));
			if (!witch.isSilent()) {
				level.playSound(null, witch.getX(), witch.getY(), witch.getZ(), SoundEvents.WITCH_THROW, witch.getSoundSource(), 1.0F,
					0.8F + witch.getRandom().nextFloat() * 0.4F);
			}
			cooldown = 60;
		}
	}

	// ------------------------------------------------------------------ fireball bursts (blazes)

	static final class BlazeFireballs extends Attack {
		private final Blaze blaze;
		private int step;
		private int cooldown;

		BlazeFireballs(Blaze blaze) {
			super(blaze);
			this.blaze = blaze;
		}

		@Override
		double range() {
			return 48;
		}

		/** Vanilla's rhythm: 3 s of flames, three fireballs 6 ticks apart, 5 s rest. */
		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (--cooldown > 0 || !seen) {
				return;
			}
			step++;
			if (step == 1) {
				cooldown = 60;
				((BlazeInvoker) blaze).blockflight$setCharged(true);
			} else if (step <= 4) {
				cooldown = 6;
			} else {
				cooldown = 100;
				step = 0;
				((BlazeInvoker) blaze).blockflight$setCharged(false);
			}
			if (step > 1) {
				shoot(level, drone);
			}
		}

		private void shoot(ServerLevel level, DroneEntity drone) {
			Vec3 from = new Vec3(blaze.getX(), blaze.getY(0.5) + 0.5, blaze.getZ());
			Ballistics.Shot shot = aim(Ballistics.Model.hurting(0.1, 0.95), from, drone);
			if (shot == null) {
				return;
			}
			if (!blaze.isSilent()) {
				level.levelEvent(null, BLAZE_SHOOT, blaze.blockPosition(), 0);
			}
			// Vanilla's spread (a few blocks at the target, more the further it is), scaled by the mob accuracy rule.
			Vec3 dir = new Vec3(shot.x(), shot.y(), shot.z()).normalize();
			double dist = from.distanceTo(drone.getBoundingBox().getCenter());
			double spread = Math.sqrt(dist) * 0.5 * spreadScale();
			Vec3 aimed = new Vec3(
				blaze.getRandom().triangle(dir.x * dist, 2.297 * spread), dir.y * dist, blaze.getRandom().triangle(dir.z * dist, 2.297 * spread));
			//? if >=1.21 {
			SmallFireball fireball = new SmallFireball(level, blaze, aimed.normalize());
			//?} else {
			/*SmallFireball fireball = new SmallFireball(level, blaze, aimed.x, aimed.y, aimed.z);
			*///?}
			fireball.setPos(from.x, from.y, from.z);
			level.addFreshEntity(fireball);
		}

		@Override
		void stop() {
			((BlazeInvoker) blaze).blockflight$setCharged(false);
		}
	}

	// ------------------------------------------------------------------ large fireball (ghasts)

	static final class GhastFireball extends Attack {
		private final Ghast ghast;
		private int charge;

		GhastFireball(Ghast ghast) {
			super(ghast);
			this.ghast = ghast;
		}

		@Override
		double range() {
			return 64;
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			// The ghast's own look goal is blocked while it shoots at a drone: face it here, as that goal would.
			Vec3 c = drone.getBoundingBox().getCenter();
			float yaw = (float) (-Math.atan2(c.x - ghast.getX(), c.z - ghast.getZ()) * RAD_TO_DEG);
			ghast.setYRot(yaw);
			ghast.yBodyRot = yaw;
			if (seen) {
				charge++;
				if (charge == 10 && !ghast.isSilent()) {
					level.levelEvent(null, GHAST_WARN, ghast.blockPosition(), 0);
				}
				if (charge == 20) {
					shoot(level, drone);
					charge = -40;
				}
			} else if (charge > 0) {
				charge--;
			}
			ghast.setCharging(charge > 10);
		}

		private void shoot(ServerLevel level, DroneEntity drone) {
			Vec3 view = ghast.getViewVector(1.0F);
			Vec3 from = new Vec3(ghast.getX() + view.x * 4.0, ghast.getY(0.5) + 0.5, ghast.getZ() + view.z * 4.0);
			Ballistics.Shot shot = aim(Ballistics.Model.hurting(0.1, 0.95), from, drone);
			if (shot == null) {
				return;
			}
			if (!ghast.isSilent()) {
				level.levelEvent(null, GHAST_SHOOT, ghast.blockPosition(), 0);
			}
			//? if >=1.21 {
			LargeFireball fireball = new LargeFireball(level, ghast, new Vec3(shot.x(), shot.y(), shot.z()).normalize(), ghast.getExplosionPower());
			//?} else {
			/*LargeFireball fireball = new LargeFireball(level, ghast, shot.x(), shot.y(), shot.z(), ghast.getExplosionPower());
			*///?}
			fireball.setPos(from.x, from.y, from.z);
			level.addFreshEntity(fireball);
		}

		@Override
		void stop() {
			ghast.setCharging(false);
		}
	}

	// No breezes before 1.21.
	//? if >=1.21 {
	// ------------------------------------------------------------------ wind charge (breezes)

	static final class WindCharge extends Attack {
		private static final int CHARGE_TICKS = 15;
		private static final int COOLDOWN_TICKS = 14;
		private final Breeze breeze;
		private int charge;
		private int cooldown;

		WindCharge(Breeze breeze) {
			super(breeze);
			this.breeze = breeze;
		}

		@Override
		double range() {
			return 24;
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (cooldown > 0) {
				cooldown--;
				return;
			}
			if (charge == 0) {
				// Not in the middle of a jump.
				if (seen && breeze.getPose() == Pose.STANDING) {
					breeze.setPose(Pose.SHOOTING);
					breeze.playSound(SoundEvents.BREEZE_INHALE, 1.0F, 1.0F);
					charge = 1;
				}
				return;
			}
			if (++charge < CHARGE_TICKS) {
				return;
			}
			if (seen) {
				BreezeWindCharge windCharge = new BreezeWindCharge(breeze, level);
				Ballistics.Shot shot = aim(Ballistics.Model.straight(0.7), windCharge.position(), drone);
				if (shot != null) {
					launch(level, windCharge, ItemStack.EMPTY, shot, 0.7F, (5 - level.getDifficulty().getId() * 4) * spreadScale());
					breeze.playSound(SoundEvents.BREEZE_SHOOT, 1.5F, 1.0F);
				}
			}
			stop();
			cooldown = COOLDOWN_TICKS;
		}

		@Override
		void stop() {
			charge = 0;
			if (breeze.getPose() == Pose.SHOOTING) {
				breeze.setPose(Pose.STANDING);
			}
		}
	}
	//?}

	// ------------------------------------------------------------------ homing bullets (shulkers)

	static final class ShulkerBullets extends Attack {
		private final Shulker shulker;
		private int cooldown = 20;

		ShulkerBullets(Shulker shulker) {
			super(shulker);
			this.shulker = shulker;
		}

		@Override
		double range() {
			return 20;
		}

		@Override
		void start() {
			((ShulkerInvoker) shulker).blockflight$setRawPeekAmount(100);
		}

		@Override
		void tick(ServerLevel level, DroneEntity drone, boolean seen) {
			if (--cooldown > 0 || !seen) {
				return;
			}
			cooldown = 20 + shulker.getRandom().nextInt(10) * 20 / 2;
			// The bullet homes in on the drone by itself.
			level.addFreshEntity(new ShulkerBullet(level, shulker, drone, shulker.getAttachFace().getAxis()));
			shulker.playSound(SoundEvents.SHULKER_SHOOT, 2.0F, (shulker.getRandom().nextFloat() - shulker.getRandom().nextFloat()) * 0.2F + 1.0F);
		}

		@Override
		void stop() {
			((ShulkerInvoker) shulker).blockflight$setRawPeekAmount(0);
		}
	}
}
