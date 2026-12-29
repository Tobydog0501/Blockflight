package net.blockflight.entity;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.blockflight.fiber.FiberPiece;
import net.blockflight.server.Fibers;
import net.minecraft.core.BlockPos;
//? if <1.21.2 {
/*import net.minecraft.nbt.CompoundTag;
*///?}
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
//? if >=1.21.2 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A piece of the glass fiber that a drone trails ({@link FiberPiece}). It's in nobody's way and can't be picked up. Only shears cut it, and a blast close by; arrows and
 * bullets fly through. {@link Fibers} lays them, joins them to lines and takes them away; they're never saved. Everything about where it is gets sent once, and both
 * sides then work out by themselves how it sinks.
 */
public class FiberEntity extends Entity {
	/** How close (blocks) to it the crosshair has to point. A real one is as thin as a hair: nobody could aim at that. */
	private static final double REACH = 0.1;
	/** How far above the ground it lies, so that it isn't drawn in it. */
	private static final double ABOVE = 0.02;
	/** Nobody sees it from further away (blocks). */
	private static final double SEEN = 64;
	/** A player's reach, and a bit. */
	private static final double ARM = 8;

	/** The corner of the world that its points count from. */
	private static final EntityDataAccessor<BlockPos> DATA_BASE = SynchedEntityData.defineId(FiberEntity.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<String> DATA_POINTS = SynchedEntityData.defineId(FiberEntity.class, EntityDataSerializers.STRING);
	/** The game time that its points' times count from. */
	private static final EntityDataAccessor<Long> DATA_LAID = SynchedEntityData.defineId(FiberEntity.class, EntityDataSerializers.LONG);
	/** The drone that it goes on to from its last point (the entity's id), or -1. */
	private static final EntityDataAccessor<Integer> DATA_DRONE = SynchedEntityData.defineId(FiberEntity.class, EntityDataSerializers.INT);

	/** Set by the client entrypoint: whether the local player holds shears. */
	public static BooleanSupplier localPlayerCuts = () -> false;

	private FiberPiece piece = FiberPiece.NONE;
	/** Nothing about it changes any more. */
	private boolean settled;

	public FiberEntity(EntityType<? extends FiberEntity> type, Level level) {
		super(type, level);
		//? if <1.21.2 {
		/*noCulling = true; // the last bit, to the drone, reaches out of its box
		*///?}
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < SEEN * SEEN;
	}

	@Override
	//? if >=1.20.5 {
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	//?} else {
	/*protected void defineSynchedData() {
		SynchedEntityData builder = entityData;
	*///?}
		builder.define(DATA_BASE, BlockPos.ZERO);
		builder.define(DATA_POINTS, "");
		builder.define(DATA_LAID, 0L);
		builder.define(DATA_DRONE, -1);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_POINTS.equals(accessor)) piece = FiberPiece.read(getEntityData().get(DATA_POINTS));
		settled = false;
	}

	// ------------------------------------------------------------------ what it is

	/** Makes it this piece (server side). */
	public void set(BlockPos base, long laid, FiberPiece piece) {
		getEntityData().set(DATA_BASE, base);
		getEntityData().set(DATA_LAID, laid);
		getEntityData().set(DATA_POINTS, piece.write());
		place();
	}

	public BlockPos base() {
		return getEntityData().get(DATA_BASE);
	}

	/** The game time that the times of its points count from. */
	public long laid() {
		return getEntityData().get(DATA_LAID);
	}

	public FiberPiece piece() {
		return piece;
	}

	/** The drone it goes on to from its last point, or null (server side: sets it). */
	public void leadTo(@Nullable DroneEntity drone) {
		getEntityData().set(DATA_DRONE, drone != null ? drone.getId() : -1);
	}

	public @Nullable DroneEntity leadsTo() {
		int id = getEntityData().get(DATA_DRONE);
		return id >= 0 && level().getEntity(id) instanceof DroneEntity drone && !drone.isRemoved() ? drone : null;
	}

	/** x, y and z of its points in the world. */
	public double[] points(float partialTick) {
		double[] at = piece.now(level().getGameTime() - laid() + partialTick);
		BlockPos base = base();
		for (int i = 0; i < at.length; i += 3) {
			at[i] += base.getX();
			at[i + 1] += base.getY() + ABOVE;
			at[i + 2] += base.getZ();
		}
		return at;
	}

	/** Puts the entity in the middle of its points: Minecraft looks for entities by where they are, not by how far they reach. */
	private void place() {
		double[] at = points(0);
		if (at.length == 0) return;
		double[] lo = {at[0], at[1], at[2]};
		double[] hi = lo.clone();
		for (int i = 3; i < at.length; i++) {
			lo[i % 3] = Math.min(lo[i % 3], at[i]);
			hi[i % 3] = Math.max(hi[i % 3], at[i]);
		}
		setPos((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2);
	}

	//? if >=1.21.2 {
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		return piece == null || piece.points().isEmpty() ? super.makeBoundingBox(at) : FiberBox.of(points(0), REACH);
	}
	//?} else {
	/*@Override
	protected AABB makeBoundingBox() {
		return piece == null || piece.points().isEmpty() ? super.makeBoundingBox() : FiberBox.of(points(0), REACH);
	}
	*///?}

	/** Nothing of what entities usually do: it only sinks. */
	@Override
	public void tick() {
		if (!settled) {
			place();
			settled = piece.settled(level().getGameTime() - laid());
		}
	}

	/** The light where it's highest: lower down it can go through the edge of a block. */
	@Override
	public Vec3 getLightProbePosition(float partialTick) {
		double[] at = points(partialTick);
		int top = 0;
		for (int i = 3; i < at.length; i += 3) {
			if (at[i + 1] > at[top + 1]) top = i;
		}
		return at.length == 0 ? position() : new Vec3(at[top], at[top + 1] + 0.1, at[top + 2]);
	}

	// ------------------------------------------------------------------ being cut

	/** The hand in which somebody holds what cuts it, if any. */
	public static @Nullable InteractionHand shears(LivingEntity who) {
		for (InteractionHand hand : InteractionHand.values()) {
			if (who.getItemInHand(hand).getItem() instanceof ShearsItem) return hand;
		}
		return null;
	}

	/**
	 * The crosshair only finds it for a player with shears. For everybody else it's on what's behind. On the server nothing finds it: that's how other mods' bullets
	 * (TaCZ) look for what they can hit.
	 */
	@Override
	public boolean isPickable() {
		return level().isClientSide() && !isRemoved() && localPlayerCuts.getAsBoolean();
	}

	/** Minecraft makes what a projectile could hit up to 0.3 blocks bigger on all sides, so whoever shot at a drone hit its fiber. */
	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	/** Its box goes around a lot of air: it would hold down the pressure plates and tripwires in there. */
	@Override
	public boolean isIgnoringBlockTriggers() {
		return true;
	}

	/** A player hits it. */
	@Override
	public boolean skipAttackInteraction(Entity attacker) {
		if (level() instanceof ServerLevel level && attacker instanceof LivingEntity who) {
			InteractionHand hand = shears(who);
			if (hand != null) cutBy(level, who, hand);
		}
		return true;
	}

	@Override
	//? if >=26.1 {
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
	//?} else {
	/*public InteractionResult interact(Player player, InteractionHand hand) {
	*///?}
		if (!(player.getItemInHand(hand).getItem() instanceof ShearsItem)) {
			return InteractionResult.PASS;
		}
		if (level() instanceof ServerLevel level) cutBy(level, player, hand);
		return InteractionResult.SUCCESS;
	}

	private void cutBy(ServerLevel level, LivingEntity who, InteractionHand hand) {
		Vec3 eye = who.getEyePosition();
		Fibers.cut(level, this, eye, eye.add(who.getLookAngle().scale(ARM)));
		EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
		//? if >=1.20.5 {
		who.getItemInHand(hand).hurtAndBreak(1, who, slot);
		//?} else {
		/*who.getItemInHand(hand).hurtAndBreak(1, who, e -> e.broadcastBreakEvent(slot));
		*///?}
	}

	/** Only a blast can. Minecraft's own have torn it by now (ServerLevelMixin), and so have warheads: what's left are other mods', like TaCZ's rockets. */
	//? if >=1.21.2 {
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
	//?} else {
	/*@Override
	public boolean hurt(DamageSource source, float damage) {
		if (!(level() instanceof ServerLevel level)) return false;
	*///?}
		Vec3 from = source.getSourcePosition();
		if (from != null && source.is(DamageTypeTags.IS_EXPLOSION)) {
			// A rocket still waits where its last step began. It went off somewhere on that.
			Vec3 to = source.getDirectEntity() instanceof Projectile rocket ? from.add(rocket.getDeltaMovement()) : from;
			Fibers.blast(level, this, from, to);
		}
		return false;
	}

	@Override
	protected Entity.MovementEmission getMovementEmission() {
		return Entity.MovementEmission.NONE;
	}

	// ------------------------------------------------------------------ never saved

	//? if >=1.21.2 {
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}
	//?} else {
	/*@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}
	*///?}

	/** What's left of it on both sides of a cut (server side). This one becomes the first; a side without anything left is null. */
	public List<@Nullable FiberEntity> split(ServerLevel level, double at, double gap, @Nullable FiberEntity other) {
		List<FiberPiece> two = piece.cut(at, gap);
		FiberEntity second = null;
		if (!two.get(1).points().isEmpty() && other != null) {
			second = other;
			second.set(base(), laid(), two.get(1));
			level.addFreshEntity(second);
		}
		if (two.get(0).points().isEmpty()) {
			discard();
			return java.util.Arrays.asList(null, second);
		}
		set(base(), laid(), two.get(0));
		return java.util.Arrays.asList(this, second);
	}
}
