package net.blockflight.server;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.blockflight.Blockflight;
import net.blockflight.entity.DroneEntity;
import net.blockflight.payload.Thermobaric;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Thermobaric blasts in progress. The wave ({@link Thermobaric}) is worked out on a worker thread from a copy of the
 * blocks, so even the biggest charge doesn't hold up the server; it lands a tick or two later. Then the weak blocks it
 * broke go, fires start, and each victim takes one hit per pulse (the first wave, then each echo), one per tick, each
 * pushing them the way the air moved.
 */
public final class ThermobaricBlasts {
	private static final int MAX_FIRES = 24;
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Blockflight thermobaric");
		t.setDaemon(true);
		return t;
	});
	/** Only touched on the server thread. */
	private static final List<Blast> BLASTS = new ArrayList<>();

	private ThermobaricBlasts() {
	}

	/** Sets a thermobaric charge of {@code power} off at {@code c}: the bang now, the wave once it's worked out. */
	static void start(ServerLevel level, Entity source, DamageSource damage, Vec3 c, float power, boolean breakBlocks) {
		level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0F,
			(1.0F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F) * 0.7F);
		level.sendParticles(power >= 2 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 40 + (int) Math.min(160, power * 8), 1.5, 1.0, 1.5, 0.15);

		BlockPos origin = BlockPos.containing(c);
		Thermobaric.Grid grid = Thermobaric.capture(new LevelSpace(level, breakBlocks), origin.getX(), origin.getY(), origin.getZ(), power);
		List<Victim> victims = new ArrayList<>();
		for (Entity e : WarheadEffects.targets(level, source, c, grid.radius + 1)) {
			AABB box = e.getBoundingBox();
			int x = Mth.floor(e.getX());
			int z = Mth.floor(e.getZ());
			int feet = grid.watch(x, Mth.floor(box.minY + 0.1), z);
			int middle = grid.watch(x, Mth.floor((box.minY + box.maxY) / 2), z);
			int head = grid.watch(x, Mth.floor(box.maxY - 0.1), z);
			if (feet >= 0 || middle >= 0 || head >= 0) {
				victims.add(new Victim(e, new int[] {feet, middle, head}));
			}
		}
		BLASTS.add(new Blast(level, source, damage, power, grid.radius, breakBlocks, victims, CompletableFuture.supplyAsync(grid::solve, WORKER)));
	}

	/** Every server tick: lands the waves that are worked out, one pulse per tick. */
	public static void tick(MinecraftServer server) {
		if (BLASTS.isEmpty()) return;
		Iterator<Blast> it = BLASTS.iterator();
		while (it.hasNext()) {
			Blast b = it.next();
			if (b.result == null) {
				if (!b.solving.isDone()) continue;
				try {
					b.result = b.solving.join();
				} catch (RuntimeException ex) {
					Blockflight.LOGGER.error("Thermobaric blast failed", ex);
					it.remove();
					continue;
				}
				b.land();
			}
			if (b.pulse()) it.remove();
		}
	}

	/** Forgets the blasts in progress (the server is gone). */
	public static void clear() {
		BLASTS.clear();
	}

	private record Victim(Entity entity, int[] watches) {
	}

	private static final class Blast {
		final ServerLevel level;
		final Entity source;
		final DamageSource damage;
		final float power;
		final double radius;
		final boolean breakBlocks;
		final List<Victim> victims;
		final CompletableFuture<Thermobaric.Result> solving;
		Thermobaric.Result result;
		/** Per victim: its pulses, its total damage and how long it burns. */
		final List<List<Thermobaric.Pulse>> pulses = new ArrayList<>();
		final List<float[]> hits = new ArrayList<>();
		int tick;

		Blast(ServerLevel level, Entity source, DamageSource damage, float power, double radius, boolean breakBlocks, List<Victim> victims,
			CompletableFuture<Thermobaric.Result> solving) {
			this.level = level;
			this.source = source;
			this.damage = damage;
			this.power = power;
			this.radius = radius;
			this.breakBlocks = breakBlocks;
			this.victims = victims;
			this.solving = solving;
		}

		/** The wave arrives: blocks break, fires start, and each victim's hits are worked out. */
		void land() {
			if (breakBlocks) {
				BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
				result.forEachBroken((x, y, z, impulse) -> {
					cursor.set(x, y, z);
					// Only if it's still something the wave can break (things may have changed since).
					if (!WarheadEffects.open(level, cursor) && LevelSpace.breakable(level, cursor)) {
						level.destroyBlock(cursor.immutable(), true, source);
					}
				});
				lightFires();
			}
			for (Victim v : victims) {
				// The block of it that felt the most.
				int best = -1;
				for (int w : v.watches) {
					if (w >= 0 && (best < 0 || result.watchedImpulse(w) > result.watchedImpulse(best))) best = w;
				}
				double impulse = result.watchedImpulse(best);
				Entity e = v.entity;
				int distance = result.distance(Mth.floor(e.getX()), Mth.floor(e.getY()), Mth.floor(e.getZ()));
				pulses.add(result.pulses(best));
				hits.add(new float[] {(float) Thermobaric.damage(power, impulse, distance, radius), Thermobaric.fireTicks(impulse)});
			}
		}

		/** Lands this tick's pulse on each victim. True once there are no more. */
		boolean pulse() {
			boolean more = false;
			double push = Thermobaric.knockback(power);
			for (int i = 0; i < victims.size(); i++) {
				List<Thermobaric.Pulse> list = pulses.get(i);
				if (tick >= list.size()) continue;
				more |= tick + 1 < list.size();
				float total = hits.get(i)[0];
				Entity e = victims.get(i).entity;
				if (total <= 0 || !e.isAlive() || e.isRemoved()) continue;
				Thermobaric.Pulse p = list.get(tick);
				WarheadEffects.hurt(level, e, damage, (float) (total * p.share()));
				if (tick == 0) {
					e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), (int) hits.get(i)[1]));
				}
				knockBack(e, new Vec3(p.airX(), p.airY(), p.airZ()).scale(push));
			}
			tick++;
			return !more;
		}

		/** Pushes {@code e} by {@code v} (blocks per tick), less for explosion-proof things; drones fly themselves. */
		private static void knockBack(Entity e, Vec3 v) {
			if (e instanceof DroneEntity || !e.isAlive()) return;
			if (e instanceof Player player && (player.isSpectator() || player.isCreative() && player.getAbilities().flying)) return;
			if (v.length() > Thermobaric.MAX_KNOCKBACK) v = v.normalize().scale(Thermobaric.MAX_KNOCKBACK);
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

		/** Fires on the floor where the wave went, more of them where it hit harder. */
		private void lightFires() {
			List<BlockPos> spots = new ArrayList<>();
			result.forEachCell((x, y, z, impulse) -> {
				if (spots.size() >= MAX_FIRES || result.distance(x, y, z) >= radius * 0.7) return;
				if (level.getRandom().nextDouble() >= Thermobaric.fireChance(impulse)) return;
				BlockPos pos = new BlockPos(x, y, z);
				if (level.getBlockState(pos).isAir() && BaseFireBlock.canBePlacedAt(level, pos, Direction.NORTH)) {
					spots.add(pos);
				}
			});
			for (BlockPos pos : spots) {
				level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
			}
		}
	}

	/** The world as the wave sees it: open where nothing collides; weaker than stone breaks, if blocks may change. */
	private static final class LevelSpace implements Thermobaric.Space {
		private final ServerLevel level;
		private final boolean breakBlocks;
		private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		LevelSpace(ServerLevel level, boolean breakBlocks) {
			this.level = level;
			this.breakBlocks = breakBlocks;
		}

		@Override
		public boolean open(int x, int y, int z) {
			return WarheadEffects.open(level, cursor.set(x, y, z));
		}

		@Override
		public float resistance(int x, int y, int z) {
			if (!breakBlocks || !breakable(level, cursor.set(x, y, z))) return Float.POSITIVE_INFINITY;
			return level.getBlockState(cursor).getBlock().getExplosionResistance();
		}

		/** Weaker than stone and not unbreakable (bedrock, barriers). */
		static boolean breakable(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return !state.isAir() && state.getDestroySpeed(level, pos) >= 0
				&& state.getBlock().getExplosionResistance() < Thermobaric.UNBREAKABLE_RESISTANCE;
		}
	}
}
