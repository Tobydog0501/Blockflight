package net.blockflight.entity;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.blockflight.Blockflight;
import net.blockflight.compat.TaczCompat;
import net.blockflight.config.ServerConfig;
import net.blockflight.item.BatteryItem;
import net.blockflight.item.DroneItem;
import net.blockflight.item.DummyPayloadItem;
import net.blockflight.item.FiberSpoolItem;
import net.blockflight.item.WarheadItem;
import net.blockflight.network.ModPayloads.DroneLightC2S;
import net.blockflight.npc.NpcFlight;
import net.blockflight.payload.DummyPayload;
import net.blockflight.payload.Loadout;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.item.RadioItem;
import net.blockflight.physics.FlightInput;
import net.blockflight.physics.Frame;
import net.blockflight.physics.ImpactFuse;
import net.blockflight.physics.TiltBox;
import net.blockflight.physics.Vtx;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.blockflight.server.Fibers;
import net.blockflight.server.PilotSessions;
import net.blockflight.server.WarheadEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
//? if >=1.20.5 {
import net.minecraft.core.component.DataComponents;
//?}
import net.minecraft.core.particles.ParticleTypes;
//? if <1.21.2 {
/*import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
//? if >=1.21 {
import net.minecraft.world.damagesource.DamageTypes;
//?}
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
//? if >=1.21.2 {
import net.minecraft.world.entity.InterpolationHandler;
//?}
//? if >=26.1 {
import net.minecraft.world.entity.LinearInterpolationHandler;
//?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
//? if >=1.21.11 {
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
//?} else {
/*import net.minecraft.world.entity.projectile.ThrownPotion;
*///?}
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.material.FluidState;
//? if >=1.21.2 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * A quadcopter in the world, built from parts: a frame ({@link Frame}: 3", 5", 7" or 10", which fixes its hardware),
 * a LiPo of that size (or none: then it can't arm), props, and on the bigger frames either a warhead (a kamikaze) or
 * a payload dropper with up to five warheads.
 *
 * <p>While someone pilots it, the pilot's client runs the physics and is authoritative over the motion; the server
 * relays it to everyone else. While nobody pilots it, the server simulates it as an unpowered body (it falls,
 * tumbles and settles, and falls again if what it settled on goes away).
 *
 * <p>A payload is made live by the pilot's "Arm payload" switch; the client tells the server (ArmPayloadC2S). A
 * kamikaze goes off when the pilot's client reports a nose-first hit or Detonate. If an armed drone is shot down (or
 * blown up, or hit), a kamikaze's warhead goes off where it is and a dropper's warheads fall live; a safe one is just
 * wrecked. Leaving the goggles doesn't make the payload safe: a kamikaze left armed in the air falls and goes off where
 * it hits, one left on the ground stays there, live. A new flight starts safe.
 */
public class DroneEntity extends Entity {
	/**
	 * The room a 5" needs to be put down ({@link #room}). What can hit it are its parts, {@link DroneHitboxes}, and what it hits
	 * itself is up to the physics ({@link TiltBox}).
	 */
	public static final float WIDTH = 0.5F;
	public static final float HEIGHT = 0.25F;
	/** The entity position is the bottom of the frame; the physics position is its center, this far above. */
	public static final double CENTER_OFFSET = 0.06;
	/** How far (blocks) beside a part a shot can pass and still hit it. Minecraft lets arrows pass up to 0.3 beside anything. */
	private static final double SHOT_REACH = 0.35;

	//? if >=1.21.2 {
	private static final EntityDataAccessor<Quaternionfc> DATA_ROTATION = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.QUATERNION);
	//?} else {
	/*private static final EntityDataAccessor<Quaternionf> DATA_ROTATION = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.QUATERNION);
	*///?}
	private static final EntityDataAccessor<Float> DATA_MOTOR = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_ARMED = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_PILOTED = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.BOOLEAN);
	// What people watching the pilot's video need (see VideoC2S); also the jamming, which the pilot sees too.
	private static final EntityDataAccessor<Integer> DATA_VTX = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_CAMERA_ANGLE = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_FOV = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<String> DATA_PILOT_NAME = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> DATA_VOLTAGE = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_JAM = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	// Parts: what the pilot's client flies with and the renderer draws.
	private static final EntityDataAccessor<Integer> DATA_FRAME = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_BATTERY = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.BOOLEAN);
	/** {@link #PAYLOAD_NONE}, {@link #PAYLOAD_WARHEAD} or {@link #PAYLOAD_DROPPER}. */
	private static final EntityDataAccessor<Integer> DATA_PAYLOAD = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	/** The kamikaze warhead's type (ordinal), plus {@link #CREATIVE_FLAG} for a creative one. */
	private static final EntityDataAccessor<Integer> DATA_WARHEAD = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	/** The dropper's warheads, 2 bits each (type ordinal + 1, 0 = empty), first to drop in the lowest bits. Above them a bit each: a creative one. */
	private static final EntityDataAccessor<Integer> DATA_BOMBS = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	/** Everything carried on top of the frame (grams). */
	private static final EntityDataAccessor<Float> DATA_PAYLOAD_GRAMS = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	/** The four props' health, 0..255 each, front left in the lowest byte: the renderer draws the damage. */
	private static final EntityDataAccessor<Integer> DATA_PROPS = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	/** The fitted VTX part (ordinal), or -1 for the one the frame came with. */
	private static final EntityDataAccessor<Integer> DATA_VTX_PART = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	/** On fiber: how many blocks of it are left on the spool. If it's cut, -1 minus that. */
	private static final EntityDataAccessor<Float> DATA_FIBER = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);
	/** {@link #DATA_PROPS} with every prop intact. */
	private static final int PROPS_INTACT = 0xFFFFFFFF;
	public static final int PAYLOAD_NONE = 0;
	public static final int PAYLOAD_WARHEAD = 1;
	public static final int PAYLOAD_DROPPER = 2;
	public static final int PAYLOAD_SCOUT = 3;
	public static final int PAYLOAD_DUMMY = 4;
	private static final int CREATIVE_FLAG = 16;
	/** Video channels R1..R8 (Raceband). */
	public static final int VIDEO_CHANNELS = 8;
	public static final int[] CHANNEL_MHZ = {5658, 5695, 5732, 5769, 5806, 5843, 5880, 5917};

	/** Sticks centered, disarmed: the unpiloted fall. The physics only reads it. */
	private static final FlightInput IDLE = new FlightInput();
	/** Faster than this (blocks per tick, 0.1 m/s) a resting drone doesn't rest: something has pushed it. */
	private static final double PUSHED = 0.005;

	/** How deep (blocks) under a resting drone to look for what holds it up. */
	private static final double SUPPORT_PROBE = 0.01;
	/** How far (blocks) above a drone's physics position {@link #gapBelow} starts to look. */
	private static final double LIFT_PROBE = 0.01;

	/** Set by the client entrypoint: true for the drone the local player is flying. */
	public static Predicate<DroneEntity> localPilotCheck = d -> false;

	private @Nullable UUID owner;
	private @Nullable UUID pilot;

	// Parts, kept with the drone (and its item). Server side; the client sees them through the synced data.
	private Frame frame = Frame.FIVE;
	private boolean hasBattery;
	/** The pack's charge, if it has one. */
	private float batteryCharge = 1F;
	private final float[] propHealth = {1F, 1F, 1F, 1F};
	private @Nullable Warhead warhead;
	/** In the warhead's place: a Scout Component, or a dummy with so much sand (0: none). */
	private boolean scout;
	private int dummy;
	/** The dropper's warheads, first to drop first; null = no dropper. */
	private @Nullable List<Warhead> dropper;
	/** A VTX fitted as a part; null = the one the frame came with. */
	private @Nullable Vtx vtx;
	/** If that's a fiber spool: how much is left on it, 0..1 of a new one, and whether somebody has cut the fiber between it and the pilot. */
	private float fiber = 1F;
	private boolean fiberCut;

	/**
	 * Server side: the payload is armed. Set by the pilot, and kept when they leave. Not saved (a reloaded world has it
	 * safe); every new flight starts safe.
	 */
	private boolean payloadArmed;
	/** Who armed the payload, credited with the blast after they left the goggles. */
	private @Nullable UUID armedBy;
	/** That was an enemy: whether its blast breaks blocks is up to Minecraft's rule for mobs. */
	private boolean enemyArmed;
	/** The flight it's on if a mob flies it. Not saved. */
	private @Nullable NpcFlight npcFlight;

	// Server-side unpowered simulation.
	private final DroneState sim = new DroneState();
	private final DronePhysics physics = new DronePhysics();
	private @Nullable DroneProfile fallProfile;
	/** The frame hardware {@link #fallProfile} was made from (a new object when the server changes the frames). */
	private @Nullable DroneProfile fallHardware;
	private boolean simInitialized;
	private boolean resting;

	// Server-side flashlight (the pilot's vision "Flashlight"). Not saved: every flight starts unlit.
	private int lightMode = DroneLightC2S.OFF;
	private final DroneFlashlight flashlight = new DroneFlashlight();

	/** Where it can be hit, or null if that has to be worked out again. The Entity constructor asks for it already. */
	private @Nullable DroneHitboxes hitboxes;
	private final DroneTrail trail = new DroneTrail();
	/**
	 * How many ticks ago a drone was where a bullet meets it that was aimed right, without any ping: on the shooter's screen it's that far behind, as their game moves it
	 * smoothly from one point to the next ({@code lerpTo}). Measured with a real game and TaCZ: 2 to 4. And the longest ping (ms) that's made up for, or somebody with a bad
	 * line could shoot at where drones have long been gone from.
	 */
	private static final double SEEN_LATER = 3;
	private static final int MOST_PING = 300;
	/** How much higher (blocks) it's shown, and can be hit, than where the physics have it, now and a tick ago ({@link #updateLift}). */
	private double lift;
	private double liftO;
	/** The last shot that hit it (its entity's id), when (our tickCount), the part it hit, its damage and what that took. */
	private int shotBy = -1;
	private int shotTick;
	private int shotPart;
	/** The drone as that shot found it. */
	private @Nullable DroneBox shotBox;
	private float shotDamage;
	private float shotLoss;

	// Client-side render interpolation of the synced orientation.
	public final Quaternionf rotO = new Quaternionf();
	public final Quaternionf rot = new Quaternionf();
	public float propAngle;
	public float propAngleO;

	public DroneEntity(EntityType<? extends DroneEntity> type, Level level) {
		super(type, level);
	}

	@Override
	//? if >=1.20.5 {
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	//?} else {
	/*protected void defineSynchedData() {
		SynchedEntityData builder = entityData;
	*///?}
		builder.define(DATA_ROTATION, new Quaternionf());
		builder.define(DATA_MOTOR, 0F);
		builder.define(DATA_ARMED, false);
		builder.define(DATA_PILOTED, false);
		builder.define(DATA_VTX, -1);
		builder.define(DATA_CAMERA_ANGLE, 30F);
		builder.define(DATA_FOV, 110F);
		builder.define(DATA_PILOT_NAME, "");
		builder.define(DATA_VOLTAGE, 0F);
		builder.define(DATA_JAM, 0F);
		builder.define(DATA_FRAME, Frame.FIVE.ordinal());
		builder.define(DATA_BATTERY, false);
		builder.define(DATA_PAYLOAD, PAYLOAD_NONE);
		builder.define(DATA_WARHEAD, 0);
		builder.define(DATA_BOMBS, 0);
		builder.define(DATA_PAYLOAD_GRAMS, 0F);
		builder.define(DATA_PROPS, PROPS_INTACT);
		builder.define(DATA_VTX_PART, -1);
		builder.define(DATA_FIBER, 0F);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		boolean parts = DATA_FRAME.equals(accessor) || DATA_PROPS.equals(accessor) || DATA_PAYLOAD.equals(accessor)
			|| DATA_WARHEAD.equals(accessor) || DATA_PAYLOAD_GRAMS.equals(accessor) || DATA_BOMBS.equals(accessor) || DATA_VTX_PART.equals(accessor);
		if (parts) {
			hitboxes = null;
		}
		if (DATA_FRAME.equals(accessor)) {
			refreshDimensions(); // makes a new bounding box too
		} else if (parts || DATA_ROTATION.equals(accessor)) {
			setBoundingBox(makeBoundingBox());
		}
	}

	/** Where it can be hit: the frame and the props that are left (both sides). */
	public DroneHitboxes hitboxes() {
		DroneHitboxes h = hitboxes;
		if (h == null) {
			int broken = 0;
			for (int i = 0; i < 4; i++) {
				if (syncedPropHealth(i) <= 0) broken |= 1 << i;
			}
			DroneHitboxes.Hanging hanging = switch (payloadKind()) {
				case PAYLOAD_WARHEAD -> DroneHitboxes.Hanging.of(warheadType());
				case PAYLOAD_DROPPER -> DroneHitboxes.Hanging.DROPPER;
				case PAYLOAD_SCOUT -> DroneHitboxes.Hanging.SCOUT;
				case PAYLOAD_DUMMY -> DroneHitboxes.Hanging.HE;
				default -> DroneHitboxes.Hanging.NOTHING;
			};
			h = DroneHitboxes.carrying(frame(), hanging, warheadGrams(), bombCount(), broken, onFiber());
			hitboxes = h;
		}
		return h;
	}

	/** Around all its parts, turned as it is ({@link DroneBox}). */
	//? if >=1.21.2 {
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (getEntityData() == null) {
			return super.makeBoundingBox(at);
		}
	//?} else {
	/*@Override
	protected AABB makeBoundingBox() {
		if (getEntityData() == null) {
			return super.makeBoundingBox();
		}
		Vec3 at = position();
	*///?}
		Quaternionfc q = getEntityData().get(DATA_ROTATION);
		return DroneBox.of(hitboxes(), at.add(0, CENTER_OFFSET + lift, 0), new Quaterniond(q.x(), q.y(), q.z(), q.w()));
	}

	/**
	 * Where a player sees it who looks at it from outside (server side): a little behind where it is ({@link SeenBox}). That's for shots that are as good as there at once; with
	 * an arrow everybody has to aim ahead anyway.
	 */
	public AABB seenBy(ServerPlayer player) {
		//? if >=1.20.2 {
		int ping = player.connection.latency();
		//?} else {
		/*int ping = player.latency;
		*///?}
		return trail.isEmpty() ? getBoundingBox() : SeenBox.of(hitboxes(), trail, SEEN_LATER + Math.max(0, Math.min(MOST_PING, ping)) / 50.0);
	}

	/** The room it needs to be put down, an upright box around it that's bigger than the drone. */
	public AABB room() {
		return getDimensions(Pose.STANDING).makeBoundingBox(position());
	}

	/** The crosshair finds it a little beside its parts too, so that it's easy to pick up and fix, however small it is. */
	@Override
	public float getPickRadius() {
		Frame f = frame();
		return (f.entityWidth - DroneHitboxes.width(f)) / 2;
	}

	/** The room it needs grows with the frame. */
	@Override
	public EntityDimensions getDimensions(Pose pose) {
		// Called by the Entity constructor on some versions, before the synced data exists.
		Frame f = getEntityData() == null ? Frame.FIVE : frame();
		return EntityDimensions.scalable(f.entityWidth, f.entityHeight);
	}

	//? if >=26.1 {
	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 2);
	}
	//?} elif >=1.21.2 {
	/*private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);

	@Override
	public InterpolationHandler getInterpolation() {
		return interpolation;
	}
	*///?} elif >=1.20.5 {
	/*// Before 1.21.2 entities jump to each position the server sends unless they interpolate themselves.
	private int lerpSteps;
	private double lerpX;
	private double lerpY;
	private double lerpZ;
	private float lerpYRot;
	private float lerpXRot;

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		if (localPilotCheck.test(this)) {
			lerpSteps = 0; // the pilot's client puts its own drone where its simulation is, every frame
			return;
		}
		lerpX = x;
		lerpY = y;
		lerpZ = z;
		lerpYRot = yRot;
		lerpXRot = xRot;
		lerpSteps = 2;
	}

	@Override
	public double lerpTargetX() {
		return lerpSteps > 0 ? lerpX : getX();
	}

	@Override
	public double lerpTargetY() {
		return lerpSteps > 0 ? lerpY : getY();
	}

	@Override
	public double lerpTargetZ() {
		return lerpSteps > 0 ? lerpZ : getZ();
	}

	private void tickLerp() {
		if (lerpSteps > 0) {
			lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
			lerpSteps--;
		}
	}
	*///?} else {
	/*// Before 1.21.2 entities jump to each position the server sends unless they interpolate themselves.
	private int lerpSteps;
	private double lerpX;
	private double lerpY;
	private double lerpZ;
	private float lerpYRot;
	private float lerpXRot;

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
		if (localPilotCheck.test(this)) {
			lerpSteps = 0; // the pilot's client puts its own drone where its simulation is, every frame
			return;
		}
		lerpX = x;
		lerpY = y;
		lerpZ = z;
		lerpYRot = yRot;
		lerpXRot = xRot;
		lerpSteps = 2;
	}

	private void tickLerp() {
		if (lerpSteps > 0) {
			double step = 1.0 / lerpSteps;
			setPos(getX() + (lerpX - getX()) * step, getY() + (lerpY - getY()) * step, getZ() + (lerpZ - getZ()) * step);
			setYRot(getYRot() + net.minecraft.util.Mth.wrapDegrees(lerpYRot - getYRot()) * (float) step);
			setXRot(getXRot() + (lerpXRot - getXRot()) * (float) step);
			lerpSteps--;
		}
	}
	*///?}

	// ------------------------------------------------------------------ authority

	//? if >=1.21.2 {
	@Override
	protected boolean isLocalClientAuthoritative() {
		return localPilotCheck.test(this);
	}

	@Override
	public boolean isClientAuthoritative() {
		return pilot != null;
	}
	//?} else {
	/*// Never on a client, not even the pilot's. Before 1.21.2 a client skips the move packets of an entity it controls
	// completely, so the base their position deltas count from goes stale during a flight, and after the landing the
	// drone would be drawn at an old spot from mid-flight. The pilot's client ignores the positions in lerpTo instead.
	@Override
	public boolean isControlledByLocalInstance() {
		return !level().isClientSide() && pilot == null;
	}
	*///?}

	// ------------------------------------------------------------------ tick

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			clientTick();
		} else {
			serverTick((ServerLevel) level());
		}
		updateLift();
	}

	/**
	 * With a payload too big for its normal legs a drone has longer ones ({@link DroneHitboxes#longerLegs}). The physics rest
	 * it at the height of the normal ones, which would leave the longer ones in the ground. So there it's shown higher, by as
	 * much as they would be in it: all of it on the ground, less and less as it takes off, nothing in the air or on its back.
	 */
	private void updateLift() {
		liftO = lift;
		double now = 0;
		double longer = hitboxes().longerLegs();
		if (longer > 0) {
			Quaternionfc q = getEntityData().get(DATA_ROTATION);
			double upright = 1 - 2 * (q.x() * q.x() + q.z() * q.z()); // 1 level, 0 on its side, -1 on its back
			if (upright > 0) {
				now = Math.max(0, longer * upright - gapBelow(longer * upright));
			}
		}
		if (tickCount <= 1) {
			liftO = now; // just put down, or come into sight: no rising out of the ground
		}
		if (now != lift) {
			lift = now;
			setBoundingBox(makeBoundingBox());
		}
	}

	/** How far (blocks) the ground is under its physics box, or {@code reach} if it's further than that. */
	private double gapBelow(double reach) {
		// Looked for from a little higher up: positions are rounded on their way to the client, which can put the box into the ground.
		Vector3d from = new Vector3d(getX(), getY() + CENTER_OFFSET + LIFT_PROBE, getZ());
		Vector3d down = new Vector3d(0, -(reach + LIFT_PROBE), 0);
		return -new LevelCollider(level()).collide(from, physicsBox(frame().hardware()), down, new Vector3d()).y - LIFT_PROBE;
	}

	/** Half the size of the box the physics have for it, at its attitude. */
	private Vector3d physicsBox(DroneProfile p) {
		Quaternionfc q = getEntityData().get(DATA_ROTATION);
		return TiltBox.half(new Quaterniond(q.x(), q.y(), q.z(), q.w()), p, new Vector3d());
	}

	/** How much higher (blocks) it's shown in this frame than where the physics have it ({@link #updateLift}). */
	public double lift(float partialTicks) {
		return Mth.lerp(partialTicks, liftO, lift);
	}

	private void clientTick() {
		//? if <1.21.2 {
		/*tickLerp();
		*///?} elif <26.1 {
		/*interpolation.interpolate(); // 1.21.2-1.21.11 leave it to the entity (boats do the same); 26.x does it itself
		*///?}
		rotO.set(rot);
		rot.set(getEntityData().get(DATA_ROTATION));
		propAngleO = propAngle;
		propAngle += getMotor() * 2.4F;
	}

	private void serverTick(ServerLevel level) {
		// Before it moves: that's how it was just sent to the players.
		trail.add(level.getGameTime(), getX(), getY() + CENTER_OFFSET + lift, getZ(), getEntityData().get(DATA_ROTATION));
		if (inLava(level)) {
			burn(level);
			return;
		}
		updateLight(level);
		if (pilot != null) {
			simInitialized = false;
			return;
		}
		if (npcFlight != null) {
			simInitialized = false;
			npcFlight.tick(level, this);
			return;
		}
		DroneProfile hardware = frame().hardware();
		if (fallProfile == null || hardware != fallHardware) {
			if (fallHardware != null && hardware != fallHardware) {
				simInitialized = false; // the server changed the frames: start again, out of the ground with a new box
			}
			fallHardware = hardware;
			fallProfile = hardware.withPayload(payloadGrams());
		}
		if (simInitialized && resting) {
			boolean pushed = getDeltaMovement().lengthSqr() > PUSHED * PUSHED;
			if (!pushed && (supported(level, fallProfile) || caught(level, fallProfile))) {
				return;
			}
			// What it sat on is gone, or something has pushed it (a wind charge, a slime block on a piston, a fishing rod): start again from the entity, which may also have been moved.
			simInitialized = false;
		}
		LevelCollider collider = new LevelCollider(level);
		if (!simInitialized) {
			sim.pos.set(getX(), getY() + CENTER_OFFSET, getZ());
			Quaternionfc q = getEntityData().get(DATA_ROTATION);
			sim.rot.set(q.x(), q.y(), q.z(), q.w()).normalize();
			// The pilot's profile may have had a smaller box than ours: don't start inside the ground.
			collider.depenetrate(sim.pos, TiltBox.half(sim.rot, fallProfile, new Vector3d()));
			Vec3 v = getDeltaMovement();
			sim.vel.set(v.x * 20, v.y * 20, v.z * 20);
			sim.armed = false;
			sim.tangled = collider.holds(sim.pos, TiltBox.half(sim.rot, fallProfile, new Vector3d()));
			sim.motor = getMotor();
			simInitialized = true;
			resting = false;
		}
		// The props it falls with are its own: a hard tumble chips them as it would in flight.
		for (int i = 0; i < 4; i++) {
			sim.propHealth[i] = propHealth[i];
		}
		Vector3d upBefore = sim.up(new Vector3d());
		for (int i = 0; i < 25; i++) {
			physics.step(sim, IDLE, fallProfile, collider);
			if (sim.impactVelocity.length() >= ImpactFuse.MIN_SPEED && onUnpilotedImpact(level, sim.pos)) {
				return; // it went off
			}
		}
		keepPropDamage(level);
		if (sim.pos.y < level.getMinY() - 64) {
			discard();
			return;
		}
		applyState(sim.pos.x, sim.pos.y, sim.pos.z, sim.vel.x, sim.vel.y, sim.vel.z, sim.rot, (float) sim.motor, false);
		// Not while it's still tipping over onto its flat side (or it would be left standing on its edge).
		boolean tipping = sim.up(new Vector3d()).distanceSquared(upBefore) > 1e-8;
		if (sim.tangled || sim.onGround && sim.vel.lengthSquared() < 1e-4 && sim.omega.lengthSquared() < 1e-3 && sim.motor < 0.01 && !tipping) {
			resting = true;
		}
	}

	private boolean inLava(ServerLevel level) {
		double y = getY() + CENTER_OFFSET;
		BlockPos pos = BlockPos.containing(getX(), y, getZ());
		FluidState fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.LAVA) && y < pos.getY() + fluid.getHeight(level, pos);
	}

	/** Flown or fallen into lava: it's wrecked with everything on it, and an armed payload goes off. */
	private void burn(ServerLevel level) {
		UUID pilotId = pilot;
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.LAVA_EXTINGUISH, SoundSource.NEUTRAL, 0.6F, 1.4F);
		String reason = destroy(level, level.damageSources().lava(), "message.blockflight.burnt", false);
		if (pilotId != null) {
			PilotSessions.droneDestroyed(level, this, pilotId, reason);
		}
	}

	/**
	 * Takes on the prop damage of the unpiloted fall (a drone that was flying fast when its pilot left the goggles and
	 * then hit something), with the crack the pilot would have heard.
	 */
	private void keepPropDamage(ServerLevel level) {
		float worstBefore = 1F;
		float worstAfter = 1F;
		boolean changed = false;
		for (int i = 0; i < 4; i++) {
			float now = (float) sim.propHealth[i];
			worstBefore = Math.min(worstBefore, propHealth[i]);
			if (now < propHealth[i]) {
				propHealth[i] = Math.max(0, now);
				changed = true;
			}
			worstAfter = Math.min(worstAfter, propHealth[i]);
		}
		if (!changed) {
			return;
		}
		syncProps();
		if (worstAfter < worstBefore - 0.05F) {
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.NEUTRAL, 0.7F, 1.9F);
		}
	}

	/**
	 * Whether something still holds a resting drone up: any block shape in a thin slab under its physics box. Same
	 * shapes as {@link LevelCollider}, so it agrees with the physics about what can be stood on.
	 */
	private boolean supported(ServerLevel level, DroneProfile p) {
		Vector3d half = physicsBox(p);
		double bottom = getY() + CENTER_OFFSET - half.y;
		AABB below = new AABB(getX() - half.x, bottom - SUPPORT_PROBE, getZ() - half.z, getX() + half.x, bottom, getZ() + half.z);
		return level.getBlockCollisions(null, below).iterator().hasNext();
	}

	/** Whether it hangs in a net or a cobweb. */
	private boolean caught(ServerLevel level, DroneProfile p) {
		return new LevelCollider(level).holds(new Vector3d(getX(), getY() + CENTER_OFFSET, getZ()), physicsBox(p));
	}

	/**
	 * Called while nobody flies the drone, after each physics step in which it hit a block hard enough for the impact fuse
	 * (a drop of about 20 cm). A kamikaze left behind with its payload armed goes off. Returns true if the drone is gone
	 * because of it.
	 */
	protected boolean onUnpilotedImpact(ServerLevel level, Vector3dc center) {
		if (!payloadArmed || warhead == null) {
			return false;
		}
		detonate(level, culprit(level, null), center.x(), center.y(), center.z());
		return true;
	}

	/** Server side, nobody flying it: whether it has settled (and isn't simulated until something changes). */
	public boolean isResting() {
		return simInitialized && resting;
	}

	/** Applies a physics state (center position, m/s velocity) to the entity and its synced data. */
	public void applyState(double x, double y, double z, double vx, double vy, double vz, Quaterniond q, float motor, boolean armed) {
		setPos(x, y - CENTER_OFFSET, z);
		setDeltaMovement(vx / 20.0, vy / 20.0, vz / 20.0);
		Quaternionf qf = new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w);
		getEntityData().set(DATA_ROTATION, qf);
		getEntityData().set(DATA_MOTOR, motor);
		getEntityData().set(DATA_ARMED, armed);
		setYRot(DroneState.yawDegrees(q));
	}

	// ------------------------------------------------------------------ pilot / owner

	public @Nullable UUID getOwner() {
		return owner;
	}

	public void setOwner(@Nullable UUID owner) {
		this.owner = owner;
	}

	public @Nullable UUID getPilot() {
		return pilot;
	}

	public void setPilot(@Nullable UUID pilot) {
		this.pilot = pilot;
		// Every flight starts unlit; the pilot's client asks for the light again if it wants it.
		setLight(DroneLightC2S.OFF);
		getEntityData().set(DATA_PILOTED, pilot != null);
		getEntityData().set(DATA_VTX, -1);
		getEntityData().set(DATA_JAM, 0F);
		getEntityData().set(DATA_VOLTAGE, 0F);
		if (pilot == null) {
			getEntityData().set(DATA_ARMED, false);
			getEntityData().set(DATA_PILOT_NAME, "");
			simInitialized = false;
		} else {
			// A new flight starts safe (same as on the client). Leaving keeps an armed payload armed.
			payloadArmed = false;
			armedBy = null;
			enemyArmed = false;
		}
	}

	/** Whether somebody flies it, a player or a mob (server side). */
	public boolean isFlown() {
		return pilot != null || npcFlight != null;
	}

	/** Whether a mob flies it (server side). */
	public boolean flownByMob() {
		return npcFlight != null;
	}

	/** A mob flies it on this way from now on, and sends its video on this channel. {@code scout}: it keeps an eye on the ground. */
	public void flyBy(NpcFlight flight, String pilotName, int channel, boolean scout) {
		npcFlight = flight;
		simInitialized = false;
		getEntityData().set(DATA_PILOTED, true);
		setPilotName(pilotName);
		setVideo(channel, scout ? -10F : 30F, 110F);
	}

	/** The mob's flight is over: it has landed, or falls. */
	public void endNpcFlight() {
		npcFlight = null;
		simInitialized = false;
		getEntityData().set(DATA_PILOTED, false);
		getEntityData().set(DATA_ARMED, false);
		getEntityData().set(DATA_VTX, -1);
		getEntityData().set(DATA_JAM, 0F);
		setPilotName("");
	}

	/** Its payload is live, for this player or mob, who gets the kills (server side). */
	public void armFor(UUID who, boolean enemy) {
		payloadArmed = canBeArmed();
		armedBy = who;
		enemyArmed = enemy;
	}

	/** Its warhead goes off here, for whoever armed it, along the way it was flying (server side). */
	public void goOff(ServerLevel level, double x, double y, double z) {
		Vec3 way = getDeltaMovement();
		detonate(level, culprit(level, null), x, y, z, way.lengthSqr() < 1e-6 ? noseAxis() : way.normalize());
	}

	/** The name people watching the video see. */
	public void setPilotName(String name) {
		getEntityData().set(DATA_PILOT_NAME, name);
	}

	public String pilotName() {
		return getEntityData().get(DATA_PILOT_NAME);
	}

	// ------------------------------------------------------------------ video and jamming

	/** The pilot's video transmitter: channel 0..7 (R1..R8, -1 = off), camera uptilt and horizontal FOV. */
	public void setVideo(int channel, float cameraAngle, float fov) {
		getEntityData().set(DATA_VTX, channel >= 0 && channel < VIDEO_CHANNELS && !onFiber() ? channel : -1);
		getEntityData().set(DATA_CAMERA_ANGLE, Float.isFinite(cameraAngle) ? Math.max(-10, Math.min(80, cameraAngle)) : 30F);
		getEntityData().set(DATA_FOV, Float.isFinite(fov) ? Math.max(60, Math.min(170, fov)) : 110F);
	}

	/** Video channel 0..7 this drone transmits on, or -1. */
	public int videoChannel() {
		return getEntityData().get(DATA_VTX);
	}

	public float cameraAngle() {
		return getEntityData().get(DATA_CAMERA_ANGLE);
	}

	public float cameraFov() {
		return getEntityData().get(DATA_FOV);
	}

	/** The pack voltage the pilot reported (0 = unknown). */
	public float voltage() {
		return getEntityData().get(DATA_VOLTAGE);
	}

	/** How badly jammers around the drone drown its links, 0..1 (1 = lost). Set by the server each tick. */
	public float jam() {
		return getEntityData().get(DATA_JAM);
	}

	public void setJam(float jam) {
		float old = jam();
		if (Math.abs(jam - old) > 0.01F || (jam == 0) != (old == 0) || (jam >= 1) != (old >= 1)) {
			getEntityData().set(DATA_JAM, jam);
		}
	}

	/** "R3" for channel 2. */
	public static String channelName(int channel) {
		return channel >= 0 && channel < VIDEO_CHANNELS ? "R" + (channel + 1) : "-";
	}

	// ------------------------------------------------------------------ parts and wear

	/** The frame size (both sides). */
	public Frame frame() {
		return Frame.byOrdinal(getEntityData().get(DATA_FRAME));
	}

	public void setFrame(Frame frame) {
		this.frame = frame;
		getEntityData().set(DATA_FRAME, frame.ordinal());
		refreshDimensions();
		payloadChanged();
	}

	/** Whether a LiPo is in it (both sides). Without one it can't arm. */
	public boolean hasBattery() {
		return getEntityData().get(DATA_BATTERY);
	}

	private void setHasBattery(boolean has) {
		hasBattery = has;
		getEntityData().set(DATA_BATTERY, has);
	}

	/** Puts a pack in (server side), e.g. a ready-to-fly quick-deploy drone. */
	public void installBattery(float charge) {
		batteryCharge = clamp01(charge, 1F);
		setHasBattery(true);
	}

	/** Battery charge, 0..1. */
	public float batteryCharge() {
		return batteryCharge;
	}

	/** Health of the four props (0..1), front left, front right, rear left, rear right. A copy. */
	public float[] propHealth() {
		return propHealth.clone();
	}

	/** Prop {@code i}'s health (0..1) as synced, for drawing it (both sides). */
	public float syncedPropHealth(int i) {
		return ((getEntityData().get(DATA_PROPS) >>> (8 * i)) & 0xFF) / 255F;
	}

	/** Puts {@link #propHealth} in the synced data. */
	private void syncProps() {
		int packed = 0;
		for (int i = 0; i < 4; i++) {
			// A prop that's damaged at all never rounds up to intact.
			int b = propHealth[i] >= 1F ? 255 : Math.min(254, Math.round(propHealth[i] * 255));
			packed |= b << (8 * i);
		}
		getEntityData().set(DATA_PROPS, packed);
	}

	/** The VTX fitted as a part, or null for the one the frame came with (both sides). */
	public @Nullable Vtx fittedVtx() {
		return Vtx.byOrdinal(getEntityData().get(DATA_VTX_PART));
	}

	/**
	 * The video transmitter it flies with: the fitted part, or the frame's own if that's as good (a server can raise a
	 * frame's VTX past a part fitted earlier). Both sides.
	 */
	public Vtx effectiveVtx() {
		Vtx part = fittedVtx();
		Vtx own = frame().vtx();
		return part != null && part.betterThan(own) ? part : own;
	}

	private void setVtx(@Nullable Vtx v) {
		if (vtx == Vtx.FIBER) {
			// Another spool, or none: that fiber stays where it lies.
			Fibers.letGo(this);
			fiberCut = false;
		}
		vtx = v;
		getEntityData().set(DATA_VTX_PART, v != null ? v.ordinal() : -1);
		syncPayload(); // a spool has a weight
	}

	/** Its link is a fiber instead of a radio (both sides). */
	public boolean onFiber() {
		return fittedVtx() == Vtx.FIBER;
	}

	/** Blocks it can still fly on its fiber (both sides). */
	public float fiberLeft() {
		float v = getEntityData().get(DATA_FIBER);
		return v < 0 ? -1 - v : v;
	}

	/** Somebody has cut its fiber: what's on the spool is of no use until it's connected again ({@link Fibers}; both sides). */
	public boolean fiberCut() {
		return onFiber() && getEntityData().get(DATA_FIBER) < 0;
	}

	/** (Server side.) */
	public void setFiberCut(boolean cut) {
		if (cut != fiberCut) {
			fiberCut = cut;
			float left = fiberLeft();
			getEntityData().set(DATA_FIBER, cut ? -1 - left : left);
		}
	}

	/** Fits a spool with this much on it, 0..1 (server side). */
	private void setSpool(float left) {
		setVtx(Vtx.FIBER);
		setFiber(left);
	}

	private void setFiber(float left) {
		fiber = clamp01(left, 1F);
		float blocks = fiber * ServerConfig.get().fiberLength;
		// Not every centimetre, but always that it's over.
		if (Math.abs(blocks - fiberLeft()) >= 0.5F || blocks == 0 || fiberCut() != fiberCut) {
			getEntityData().set(DATA_FIBER, fiberCut ? -1 - blocks : blocks);
		}
	}

	/** It has flown this far with its pilot (blocks): that much fiber has come off the spool, and never goes back on (server side). */
	public void unwind(double blocks) {
		if (onFiber() && !fiberCut && blocks > 0) {
			setFiber((float) (fiber - blocks / ServerConfig.get().fiberLength));
		}
	}

	/** A new spool in the place of the old one (server side). */
	public void refillFiber() {
		if (onFiber()) {
			Fibers.letGo(this);
			fiberCut = false;
			setFiber(1F);
		}
	}

	/** Sets the wear (server side): charge 0..1, prop health 0..1 each, and the voltage people watching see. */
	public void setWear(float charge, float[] props, float voltage) {
		batteryCharge = clamp01(charge, batteryCharge);
		for (int i = 0; i < 4 && i < props.length; i++) {
			propHealth[i] = clamp01(props[i], propHealth[i]);
		}
		syncProps();
		if (Float.isFinite(voltage)) {
			getEntityData().set(DATA_VOLTAGE, Math.max(0, voltage));
		}
	}

	private static float clamp01(float v, float fallback) {
		return Float.isFinite(v) ? Math.max(0, Math.min(1, v)) : fallback;
	}

	private boolean propsDamaged() {
		for (float h : propHealth) {
			if (h < 1) return true;
		}
		return false;
	}

	public boolean isPiloted() {
		return getEntityData().get(DATA_PILOTED);
	}

	public float getMotor() {
		return getEntityData().get(DATA_MOTOR);
	}

	public boolean isArmed() {
		return getEntityData().get(DATA_ARMED);
	}

	public Quaternionfc syncedRotation() {
		return getEntityData().get(DATA_ROTATION);
	}

	/** Orients a freshly placed drone level, facing the given yaw. */
	public void setInitialYaw(float yaw) {
		DroneState s = new DroneState();
		s.resetAt(0, 0, 0, yaw);
		getEntityData().set(DATA_ROTATION, new Quaternionf((float) s.rot.x, (float) s.rot.y, (float) s.rot.z, (float) s.rot.w));
		setYRot(yaw);
		Quaternionf q = new Quaternionf(getEntityData().get(DATA_ROTATION));
		rot.set(q);
		rotO.set(q);
	}

	// ------------------------------------------------------------------ payload

	/** {@link #PAYLOAD_NONE}, or what it carries (both sides). */
	public int payloadKind() {
		return getEntityData().get(DATA_PAYLOAD);
	}

	/** Carries a warhead (both sides): a kamikaze. */
	public boolean isKamikaze() {
		return payloadKind() == PAYLOAD_WARHEAD;
	}

	/** Carries a payload dropper (both sides), loaded or not. */
	public boolean hasDropper() {
		return payloadKind() == PAYLOAD_DROPPER;
	}

	/** Carries a Scout Component (both sides): what its pilot sees gets marked ({@link net.blockflight.server.Scouts}). */
	public boolean isScout() {
		return payloadKind() == PAYLOAD_SCOUT;
	}

	/** Carries a Dummy Payload (both sides). */
	public boolean hasDummy() {
		return payloadKind() == PAYLOAD_DUMMY;
	}

	/** Carries something under its frame (both sides). */
	public boolean hasPayload() {
		return payloadKind() != PAYLOAD_NONE;
	}

	/** Carries something that can be armed (both sides): a warhead or a dropper. */
	public boolean canBeArmed() {
		return isKamikaze() || hasDropper();
	}

	/** The kamikaze warhead's type (both sides). */
	public WarheadType warheadType() {
		return WarheadType.byOrdinal(getEntityData().get(DATA_WARHEAD) & (CREATIVE_FLAG - 1));
	}

	/** Whether the kamikaze warhead is a creative one (both sides). */
	public boolean creativeWarhead() {
		return (getEntityData().get(DATA_WARHEAD) & CREATIVE_FLAG) != 0;
	}

	/** How many warheads are in the dropper (both sides). */
	public int bombCount() {
		int bits = getEntityData().get(DATA_BOMBS);
		int n = 0;
		while (n < Loadout.MAX_BOMBS && ((bits >> (2 * n)) & 3) != 0) n++;
		return n;
	}

	/** The type of the dropper's i-th warhead (both sides), 0 = the next to drop. */
	public WarheadType bombType(int i) {
		return WarheadType.byOrdinal(((getEntityData().get(DATA_BOMBS) >> (2 * i)) & 3) - 1);
	}

	/** Whether the dropper's i-th warhead is a creative one (both sides). */
	public boolean creativeBomb(int i) {
		return ((getEntityData().get(DATA_BOMBS) >> (2 * Loadout.MAX_BOMBS + i)) & 1) != 0;
	}

	/** Extra mass (grams) this drone carries on top of its frame (both sides). */
	public double payloadGrams() {
		return getEntityData().get(DATA_PAYLOAD_GRAMS);
	}

	/** That without its fiber spool: a kamikaze's warhead, or the dummy (both sides). */
	public double warheadGrams() {
		return payloadGrams() - (onFiber() ? Loadout.SPOOL_GRAMS : 0);
	}

	/** The mounted warhead (server side). */
	public @Nullable Warhead warhead() {
		return warhead;
	}

	/** The dropper's load (server side): a copy, or null without a dropper. */
	public @Nullable List<Warhead> dropperLoad() {
		return dropper != null ? List.copyOf(dropper) : null;
	}

	/** Server side: mounts a warhead (or takes it off, with null). Doesn't check the rules; see {@link Loadout}. */
	public void setWarhead(@Nullable Warhead w) {
		carry(w, w == null ? dropper : null, w == null && scout, w == null ? dummy : 0);
	}

	/** Server side: fits a dropper with this load (or takes it off, with null). */
	public void setDropper(@Nullable List<Warhead> load) {
		carry(load == null ? warhead : null, load, load == null && scout, load == null ? dummy : 0);
	}

	/** Server side: mounts a Scout Component, or takes it off. */
	public void setScout(boolean on) {
		carry(on ? null : warhead, on ? null : dropper, on, on ? 0 : dummy);
	}

	/** Server side: mounts a dummy with this much sand (or takes it off, with 0). */
	public void setDummy(int sand) {
		boolean on = sand > 0;
		carry(on ? null : warhead, on ? null : dropper, !on && scout, on ? DummyPayload.clamp(sand) : 0);
	}

	/** How much sand is in the dummy it carries, or 0 (server side). */
	public int dummySand() {
		return dummy;
	}

	private void carry(@Nullable Warhead w, @Nullable List<Warhead> load, boolean scouts, int sand) {
		warhead = w;
		dropper = load != null ? new ArrayList<>(load) : null;
		scout = scouts;
		dummy = sand;
		syncPayload();
	}

	/** From a save or an item: what's there beside a warhead or a dropper, which come first as there's one place for all. */
	private void carryToo(boolean scouts, int sand) {
		boolean free = warhead == null && dropper == null;
		scout = free && scouts;
		dummy = free && !scouts && sand > 0 ? DummyPayload.clamp(sand) : 0;
	}

	/** What's in the warhead's place, as an item; an empty stack if there's nothing, or a dropper. */
	private ItemStack mounted() {
		return warhead != null ? WarheadItem.stack(warhead) : scout ? new ItemStack(ModItems.SCOUT_COMPONENT) : dummy > 0 ? DummyPayloadItem.stack(dummy) : ItemStack.EMPTY;
	}

	/** Copies the server's parts into the synced data. */
	private void syncPayload() {
		int kind = warhead != null ? PAYLOAD_WARHEAD : dropper != null ? PAYLOAD_DROPPER : scout ? PAYLOAD_SCOUT : dummy > 0 ? PAYLOAD_DUMMY : PAYLOAD_NONE;
		getEntityData().set(DATA_PAYLOAD, kind);
		getEntityData().set(DATA_WARHEAD, warhead == null ? 0 : warhead.type().ordinal() | (warhead.isCreative() ? CREATIVE_FLAG : 0));
		int bits = 0;
		if (dropper != null) {
			for (int i = 0; i < dropper.size() && i < Loadout.MAX_BOMBS; i++) {
				bits |= (dropper.get(i).type().ordinal() + 1) << (2 * i);
				if (dropper.get(i).isCreative()) bits |= 1 << (2 * Loadout.MAX_BOMBS + i);
			}
		}
		getEntityData().set(DATA_BOMBS, bits);
		double other = scout ? Loadout.SCOUT_GRAMS : dummy > 0 ? DummyPayload.grams(dummy) : 0;
		getEntityData().set(DATA_PAYLOAD_GRAMS, (float) (Loadout.payloadGrams(warhead, dropper, vtx == Vtx.FIBER) + other));
		if (kind != PAYLOAD_WARHEAD && kind != PAYLOAD_DROPPER) {
			payloadArmed = false;
			armedBy = null;
		}
		payloadChanged();
	}

	/** Call when {@link #payloadGrams()} or the frame changes, so the unpiloted fall uses the new mass. */
	protected void payloadChanged() {
		fallProfile = null;
	}

	public boolean isPayloadArmed() {
		return payloadArmed;
	}

	public void setPayloadArmed(boolean armed) {
		payloadArmed = armed && getPilot() != null && canBeArmed();
		armedBy = payloadArmed ? getPilot() : null;
	}

	/** Where the kamikaze's nose points: the FPV camera's axis (the drone tilted by its camera uptilt). */
	public Vec3 noseAxis() {
		Quaternionfc q = getEntityData().get(DATA_ROTATION);
		Quaterniond cam = new Quaterniond(q.x(), q.y(), q.z(), q.w()).rotateX(Math.toRadians(cameraAngle()));
		Vector3d f = cam.transform(new Vector3d(0, 0, -1));
		return new Vec3(f.x, f.y, f.z);
	}

	/**
	 * Who a blast counts for: a player who set it off, else the pilot, else whoever armed it (if they're online), else
	 * whatever set it off (e.g. the mob that shot it down).
	 */
	private @Nullable Entity culprit(ServerLevel level, @Nullable Entity hitBy) {
		if (hitBy instanceof Player) {
			return hitBy;
		}
		UUID id = getPilot() != null ? getPilot() : armedBy;
		Entity who = id != null ? level.getServer().getPlayerList().getPlayer(id) : null;
		if (who == null && enemyArmed) who = level.getEntity(id);
		return who != null ? who : hitBy;
	}

	/**
	 * Sets off the kamikaze warhead at the given point (it does what its type does, as strong as it is, up to the
	 * server's cap), along the nose. Kills are credited to {@code culprit} (normally the pilot).
	 */
	public void detonate(ServerLevel level, @Nullable Entity culprit, double x, double y, double z) {
		detonate(level, culprit, x, y, z, noseAxis());
	}

	private void detonate(ServerLevel level, @Nullable Entity culprit, double x, double y, double z, Vec3 axis) {
		Warhead w = warhead;
		// Gone first, or the blast would "destroy" this drone and drop it as an item.
		discard();
		if (w != null) {
			WarheadEffects.detonate(level, w, this, culprit, new Vec3(x, y, z), axis, !enemyArmed || WarheadEffects.mobsMayBreak(level));
		}
	}

	/**
	 * Releases the dropper's next warhead (server side): it falls live from under the drone, with the drone's
	 * velocity. Returns false if there was none.
	 */
	public boolean dropBomb(ServerLevel level, @Nullable Entity culprit) {
		if (dropper == null || dropper.isEmpty()) {
			return false;
		}
		Warhead w = dropper.remove(0);
		DroppedWarheadEntity bomb = DroppedWarheadEntity.create(level, w, this, culprit);
		if (bomb != null) {
			level.addFreshEntity(bomb);
		}
		syncPayload();
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.DISPENSER_LAUNCH, SoundSource.NEUTRAL, 0.6F, 1.6F);
		return true;
	}

	// ------------------------------------------------------------------ flashlight

	/** The pilot's flashlight (vision "Flashlight"): one of the {@link DroneLightC2S} modes. Only while someone flies it. */
	public void setLight(int mode) {
		lightMode = pilot != null ? mode : DroneLightC2S.OFF;
		if (lightMode == DroneLightC2S.OFF) {
			flashlight.clear(level());
		}
	}

	/** Where the flashlight's spot is (server side), or null. */
	public @Nullable BlockPos lightPos() {
		return flashlight.light(0);
	}

	/** Where all of the flashlight's light blocks are (server side). */
	public List<BlockPos> lights() {
		return flashlight.lights();
	}

	/** Takes the flashlight's light blocks within {@code reach} of a point away for now; they're back within a few ticks. */
	public void dropLights(Vec3 center, double reach) {
		flashlight.clearNear(level(), center, reach);
	}

	/** Shines the flashlight where the FPV camera looks (the down camera: straight down), as long as the pilot wants it. */
	private void updateLight(ServerLevel level) {
		int brightness = ServerConfig.get().droneLightLevel;
		if (lightMode == DroneLightC2S.OFF || pilot == null || brightness <= 0) {
			flashlight.clear(level);
			return;
		}
		Vec3 axis = lightMode == DroneLightC2S.DOWN ? new Vec3(0, -1, 0) : noseAxis();
		flashlight.tick(level, new Vec3(getX(), getY() + CENTER_OFFSET, getZ()), axis, brightness);
	}

	/**
	 * Removes the flashlight with the drone. A kamikaze is removed right before its blast, and must be: a light block is
	 * as blast-proof as bedrock and would smother an explosion that starts inside it.
	 */
	@Override
	public void remove(Entity.RemovalReason reason) {
		flashlight.clear(level());
		if (reason.shouldDestroy() && onFiber() && !level().isClientSide()) {
			Fibers.letGo(this); // that stays where it lies
		}
		super.remove(reason);
		if (reason.shouldDestroy() && level() instanceof ServerLevel here) {
			// Picked up, wrecked or blown up: no radio is linked to it any more.
			for (ServerPlayer player : here.getServer().getPlayerList().getPlayers()) {
				RadioItem.unlinkAll(player, getUUID());
			}
		}
	}

	public boolean canBeFlownBy(Player player) {
		return owner == null || owner.equals(player.getUUID()) || player.isCreative();
	}

	// ------------------------------------------------------------------ interaction

	@Override
	//? if >=26.1 {
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
	//?} else {
	/*public InteractionResult interact(Player player, InteractionHand hand) {
	*///?}
		ItemStack held = player.getItemInHand(hand);
		boolean part = held.getItem() instanceof BatteryItem || held.is(ModItems.SPARE_PROPS) || held.is(ModItems.PAYLOAD_DROPPER)
			|| held.is(ModItems.SCOUT_COMPONENT) || held.is(ModItems.DUMMY_PAYLOAD) || WarheadItem.of(held) != null || ModItems.vtxOf(held) != null;
		if (part) {
			if (!level().isClientSide()) {
				fitPart(player, held);
			}
			return InteractionResult.SUCCESS;
		}
		if (held.is(ModItems.RADIO)) {
			if (!level().isClientSide()) {
				if (!canBeFlownBy(player)) {
					Blockflight.overlay(player, Component.translatable("message.blockflight.not_your_drone"));
					return InteractionResult.FAIL;
				}
				RadioItem.link(held, this);
				Blockflight.overlay(player, Component.translatable("message.blockflight.radio_linked"));
				level().playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.NEUTRAL, 0.6F, 1.6F);
			}
			return InteractionResult.SUCCESS;
		}
		// (Minecraft tries the other hand after a sword or a block, and that's often empty.)
		if (hand == InteractionHand.MAIN_HAND && held.isEmpty() && !isPiloted()) {
			if (!player.isShiftKeyDown() && !hasBattery() && !hasPayload() && fittedVtx() == null) {
				return InteractionResult.PASS; // nothing to take off
			}
			if (!level().isClientSide()) {
				if (!canService(player)) {
					Blockflight.overlay(player, Component.translatable("message.blockflight.not_your_drone"));
					return InteractionResult.FAIL;
				}
				if (player.isShiftKeyDown()) {
					pickUp(player);
				} else {
					takeOffPart(player);
				}
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	/** Who may change its parts: whoever may fly it, or anyone where flying others' drones is allowed. */
	private boolean canService(Player player) {
		return canBeFlownBy(player) || ServerConfig.get().allowFlyingOthersDrones;
	}

	/**
	 * Right-clicked with a part (server side): a LiPo goes in (or is swapped), Spare Props replace the props, a warhead
	 * is mounted (or loaded into the dropper), a dropper is fitted. Not while someone flies it.
	 */
	private void fitPart(Player player, ItemStack held) {
		if (isPiloted()) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.drone_busy"));
			return;
		}
		if (!canService(player)) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.not_your_drone"));
			return;
		}
		Frame f = frame();
		if (held.is(ModItems.SPARE_PROPS)) {
			if (!propsDamaged()) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.props_fine"));
				return;
			}
			java.util.Arrays.fill(propHealth, 1F);
			syncProps();
			consume(held, player);
			Blockflight.overlay(player, Component.translatable("message.blockflight.props_replaced"));
			level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.7F, 1.6F);
			return;
		}
		Vtx newVtx = ModItems.vtxOf(held);
		if (newVtx == Vtx.FIBER) {
			fitSpool(player, held, f);
			return;
		}
		if (newVtx != null) {
			Vtx current = effectiveVtx();
			if (current == Vtx.FIBER) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.on_fiber"));
				return;
			}
			if (!newVtx.betterThan(current)) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.vtx_not_better", f.label, current.label));
				return;
			}
			Vtx old = vtx;
			setVtx(newVtx);
			consume(held, player);
			Item oldItem = old != null ? ModItems.vtx(old) : null;
			if (oldItem != null) {
				give(player, new ItemStack(oldItem));
			}
			Blockflight.overlay(player, Component.translatable("message.blockflight.vtx_fitted", newVtx.label));
			level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, 1.8F);
			return;
		}
		if (held.getItem() instanceof BatteryItem battery) {
			if (battery.frame() != f) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.wrong_battery", f.label, f.packName()));
				return;
			}
			float incoming = BatteryItem.charge(held);
			if (!hasBattery()) {
				installBattery(incoming);
				consume(held, player);
				Blockflight.overlay(player, Component.translatable("message.blockflight.battery_installed", Math.round(incoming * 100)));
			} else {
				// Swap: the drone gets the held pack, the player gets the drone's pack back.
				float outgoing = batteryCharge;
				batteryCharge = incoming;
				if (outgoing >= 1F) {
					ItemData.remove(held, ModComponents.BATTERY_CHARGE);
				} else {
					ItemData.set(held, ModComponents.BATTERY_CHARGE, outgoing);
				}
				Blockflight.overlay(player, Component.translatable("message.blockflight.battery_swapped",
					Math.round(incoming * 100), Math.round(outgoing * 100)));
			}
			level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, 1.5F);
			return;
		}
		if (held.is(ModItems.PAYLOAD_DROPPER)) {
			if (dropper != null) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.payload.dropper_fitted_already"));
				return;
			}
			Loadout.Problem problem = Loadout.canFitDropper(f, hasPayload());
			if (problem != null) {
				refuse(player, problem, f);
				return;
			}
			setDropper(List.of());
			consume(held, player);
			Blockflight.overlay(player, Component.translatable("message.blockflight.payload.dropper_fitted"));
			RadioItem.payloadChanged(player, this);
			level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, 1.2F);
			return;
		}
		if (held.is(ModItems.SCOUT_COMPONENT) || held.is(ModItems.DUMMY_PAYLOAD)) {
			mount(player, held, f);
			return;
		}
		Warhead w = WarheadItem.of(held);
		if (w == null) {
			return;
		}
		if (dropper != null) {
			Loadout.Problem problem = Loadout.canLoad(f, dropper, w, onFiber());
			if (problem != null) {
				refuse(player, problem, f);
				return;
			}
			List<Warhead> load = new ArrayList<>(dropper);
			load.add(w);
			setDropper(load);
			consume(held, player);
			Blockflight.overlay(player, Component.translatable("message.blockflight.payload.loaded", WarheadItem.describe(w), load.size(), Loadout.MAX_BOMBS));
		} else {
			Loadout.Problem problem = Loadout.canMount(f, false, w, onFiber());
			if (problem != null) {
				refuse(player, problem, f);
				return;
			}
			ItemStack old = mounted();
			setWarhead(w);
			consume(held, player);
			if (!old.isEmpty()) {
				give(player, old);
			}
			Blockflight.overlay(player, Component.translatable("message.blockflight.payload.mounted", WarheadItem.describe(w)));
			RadioItem.payloadChanged(player, this);
		}
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.NEUTRAL, 0.7F, 0.8F);
	}

	/** Mounts a Scout Component or a dummy; what was there comes off. */
	private void mount(Player player, ItemStack held, Frame f) {
		int sand = DummyPayloadItem.sand(held);
		if (sand == 0 && scout) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.payload.scout_already"));
			return;
		}
		Loadout.Problem problem = sand == 0 ? Loadout.canMountScout(dropper != null) : Loadout.canMount(f, dropper != null, DummyPayload.grams(sand), onFiber());
		if (problem != null) {
			refuse(player, problem, f);
			return;
		}
		ItemStack old = mounted();
		if (sand == 0) setScout(true);
		else setDummy(sand);
		consume(held, player);
		if (!old.isEmpty()) {
			give(player, old);
		}
		Blockflight.overlay(player, sand == 0 ? Component.translatable("message.blockflight.payload.scout_mounted")
			: Component.translatable("message.blockflight.payload.mounted", DummyPayloadItem.describe(sand)));
		RadioItem.payloadChanged(player, this);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, sand == 0 ? 1.7F : 0.9F);
	}

	/** Fits a fiber spool in the place of the video transmitter, or of a spool with less on it. */
	private void fitSpool(Player player, ItemStack held, Frame f) {
		float left = FiberSpoolItem.left(held);
		if (onFiber() && fiber >= left) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.fiber_not_longer", Math.round(fiberLeft())));
			return;
		}
		double mounted = warhead != null ? warhead.limitGrams() : dummy > 0 ? DummyPayload.grams(dummy) : 0;
		Loadout.Problem problem = onFiber() ? null : Loadout.canFitSpool(f, mounted, dropper);
		if (problem != null) {
			refuse(player, problem, f);
			return;
		}
		Vtx old = vtx;
		float oldLeft = fiber;
		setSpool(left);
		consume(held, player);
		if (old == Vtx.FIBER && oldLeft > 0) {
			give(player, FiberSpoolItem.stack(oldLeft));
		} else if (old != null && old != Vtx.FIBER) {
			give(player, new ItemStack(ModItems.vtx(old)));
		}
		Blockflight.overlay(player, Component.translatable("message.blockflight.fiber_fitted", Math.round(fiberLeft())));
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, 1.8F);
	}

	private void refuse(Player player, Loadout.Problem problem, Frame f) {
		Blockflight.overlay(player, Component.translatable(problem.key, f.label, Math.round(f.maxPayloadGrams()), Loadout.MAX_BOMBS));
	}

	/**
	 * Right-clicked with an empty hand (server side): takes one part off, the dropper's last warhead first, then the
	 * dropper or the warhead, then a fitted VTX, then the pack.
	 */
	private void takeOffPart(Player player) {
		ItemStack part;
		if (dropper != null && !dropper.isEmpty()) {
			List<Warhead> load = new ArrayList<>(dropper);
			part = WarheadItem.stack(load.remove(load.size() - 1));
			setDropper(load);
		} else if (dropper != null) {
			part = new ItemStack(ModItems.PAYLOAD_DROPPER);
			setDropper(null);
			RadioItem.payloadChanged(player, this);
		} else if (hasPayload()) {
			part = mounted();
			carry(null, null, false, 0);
			RadioItem.payloadChanged(player, this);
		} else if (vtx == Vtx.FIBER) {
			setVtx(null);
			if (fiber <= 0) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.fiber_empty")); // nobody needs that one any more
				level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 0.7F);
				return;
			}
			part = FiberSpoolItem.stack(fiber);
		} else if (vtx != null && ModItems.vtx(vtx) != null) {
			part = new ItemStack(ModItems.vtx(vtx));
			setVtx(null);
		} else if (hasBattery()) {
			part = new ItemStack(ModItems.battery(frame()));
			if (batteryCharge < 1F) {
				ItemData.set(part, ModComponents.BATTERY_CHARGE, batteryCharge);
			}
			setHasBattery(false);
			batteryCharge = 1F;
		} else {
			return;
		}
		Blockflight.overlay(player, Component.translatable("message.blockflight.part_removed", part.getHoverName()));
		give(player, part);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 0.9F);
	}

	private static void consume(ItemStack held, Player player) {
		//? if >=1.20.5 {
		held.consume(1, player);
		//?} else {
		/*if (!player.getAbilities().instabuild) held.shrink(1);
		*///?}
	}

	private void give(Player player, ItemStack stack) {
		if (!player.getInventory().add(stack) && level() instanceof ServerLevel serverLevel) {
			//? if >=1.21.2 {
			spawnAtLocation(serverLevel, stack);
			//?} else {
			/*spawnAtLocation(stack);
			*///?}
		}
	}

	/** This drone as an item stack, with all its parts. */
	public ItemStack droneStack() {
		ItemStack stack = new ItemStack(ModItems.drone(frame()));
		if (hasBattery()) {
			ItemData.set(stack, ModComponents.BATTERY_CHARGE, batteryCharge);
		}
		if (propsDamaged()) {
			ItemData.set(stack, ModComponents.PROP_HEALTH, List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]));
		}
		if (warhead != null) {
			ItemData.set(stack, ModComponents.WARHEAD, warhead);
		}
		if (dropper != null) {
			ItemData.set(stack, ModComponents.DROPPER, List.copyOf(dropper));
		}
		if (scout) {
			ItemData.set(stack, ModComponents.SCOUT, Unit.INSTANCE);
		}
		if (dummy > 0) {
			ItemData.set(stack, ModComponents.DUMMY, dummy);
		}
		if (vtx != null) {
			ItemData.set(stack, ModComponents.VTX, vtx.id);
			if (vtx == Vtx.FIBER && fiber < 1F) {
				ItemData.set(stack, ModComponents.FIBER_LEFT, fiber);
			}
		}
		if (hasCustomName()) {
			//? if >=1.20.5 {
			stack.set(DataComponents.CUSTOM_NAME, getCustomName());
			//?} else {
			/*stack.setHoverName(getCustomName());
			*///?}
		}
		return stack;
	}

	/** Takes on the parts of the item it was placed from: frame, pack, props, payload, VTX. And its name, if an anvil has given it one. */
	public void copyFromStack(ItemStack stack) {
		if (stack.getItem() instanceof DroneItem d) {
			setFrame(d.frame());
		}
		Float charge = DroneItem.batteryCharge(stack);
		batteryCharge = clamp01(charge != null ? charge : 1F, 1F);
		setHasBattery(charge != null);
		List<Float> props = ItemData.getOrDefault(stack, ModComponents.PROP_HEALTH, List.of());
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
		syncProps();
		setVtx(Vtx.byId(ItemData.get(stack, ModComponents.VTX), null));
		setFiber(FiberSpoolItem.left(stack));
		warhead = DroneItem.warhead(stack);
		List<Warhead> load = ItemData.get(stack, ModComponents.DROPPER);
		dropper = warhead == null && load != null ? new ArrayList<>(load) : null;
		carryToo(ItemData.has(stack, ModComponents.SCOUT), ItemData.getOrDefault(stack, ModComponents.DUMMY, 0));
		//? if >=1.20.5 {
		setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		//?} else {
		/*setCustomName(stack.hasCustomHoverName() ? stack.getHoverName() : null);
		*///?}
		syncPayload();
	}

	private void pickUp(Player player) {
		if (!player.getAbilities().instabuild || !player.getInventory().contains(droneStack())) {
			give(player, droneStack());
		}
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
		discard();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/**
	 * Its physics know no currents. Minecraft would add a stream's push to its speed every tick, without end while it lies there, and all of that would come out
	 * when somebody puts on the goggles.
	 */
	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	//? if >=1.21.2 {
	public boolean canBeCollidedWith(@Nullable Entity other) {
	//?} else {
	/*public boolean canBeCollidedWith() {
	*///?}
		return false;
	}

	//? if >=1.21.2 {
	@Override
	public boolean hurtClient(DamageSource source) {
		return !isInvulnerableToBase(source);
	}
	//?} else {
	/*@Override
	public boolean hurt(DamageSource source, float damage) {
		if (level() instanceof ServerLevel level) {
			return hurtServer(level, source, damage);
		}
		return !isInvulnerableTo(source);
	}

	private boolean isInvulnerableToBase(DamageSource source) {
		return isInvulnerableTo(source);
	}
	*///?}

	/**
	 * Destroyed (see {@link #destroy}) by a player's hit, an explosion, or anything shot or thrown at its frame: arrows,
	 * tridents, snowballs, and other mods' bullets (e.g. TaCZ), whatever damage type they use, as long as they are
	 * projectiles, by mobs and players alike. If a shot hits a prop, only that prop suffers ({@link #shootProp}). A piloted
	 * drone is shot down mid-air the same way; the pilot is told and returns to their body. The pilot can't hit their own
	 * drone.
	 */
	//? if >=1.21.2 {
	@Override
	//?}
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isInvulnerableToBase(source) || isRemoved()) {
			return false;
		}
		Entity attacker = source.getEntity();
		boolean byPlayer = attacker instanceof Player;
		boolean shot = source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile;
		if (!byPlayer && !shot && !source.is(DamageTypeTags.IS_EXPLOSION)) {
			return false;
		}
		if (pilot != null && attacker != null && attacker.getUUID().equals(pilot)) {
			return false;
		}
		if (shot && !source.is(DamageTypeTags.IS_EXPLOSION)) {
			int prop = propShot(source);
			if (prop >= 0 && shootProp(level, prop, source.getDirectEntity() instanceof AbstractArrow, damage)) {
				return true;
			}
		}
		UUID pilotId = pilot;
		boolean punched = byPlayer && !shot && !source.is(DamageTypeTags.IS_EXPLOSION);
		String reason = destroy(level, source, shot ? "message.blockflight.shot_down" : "message.blockflight.drone_destroyed", punched);
		if (pilotId != null) {
			PilotSessions.droneDestroyed(level, this, pilotId, reason);
		}
		return true;
	}

	/**
	 * Shot down by a Drone Interceptor (server side): wrecked, with a blast like that of the smallest HE warhead. Also if its pilot placed the
	 * interceptor, to practise against it: {@link #hurtServer} would spare the drone then.
	 *
	 * @param by whoever placed it, credited with the kills, if they're online
	 */
	public void intercept(ServerLevel level, @Nullable Player by) {
		if (isRemoved()) {
			return;
		}
		UUID pilotId = pilot;
		Vec3 center = new Vec3(getX(), getY() + CENTER_OFFSET, getZ());
		String reason = destroy(level, level.damageSources().explosion(this, by), "message.blockflight.intercepted", false);
		// Before the blast, which takes a moment to work out: the pilot's game wants to know why its drone is gone.
		if (pilotId != null) {
			PilotSessions.droneDestroyed(level, this, pilotId, reason);
		}
		WarheadEffects.detonate(level, Warhead.of(WarheadType.HE, Warhead.MIN_TNT), this, by, center, new Vec3(0, 1, 0));
	}

	/**
	 * The prop (0..3) a shot hits, or something below 0 if it's for the whole drone: it hits the frame, it's a burst (a splash
	 * potion, a wind charge), or the props of this frame can't be damaged (the server's rules), which would make most of the
	 * drone bulletproof.
	 */
	private int propShot(DamageSource source) {
		Entity by = source.getDirectEntity();
		DroneProfile hardware = frame().hardware();
		if (by == null || isBurst(source) || !hardware.propDamage || hardware.invincible) {
			return DroneHitboxes.NONE;
		}
		if (by.getId() == shotBy && tickCount == shotTick) {
			// A TaCZ bullet hurts twice, the second time with what goes through armour. It must not go on to the next part.
			return shotPart;
		}
		// The line it came along, from a block behind it (it has a thickness) to where this step takes it and a block on. It
		// waits at the start of its step or, since 1.21.2, already where it hit. A gun without a bullet: along the shooter's look.
		boolean projectile = by instanceof Projectile;
		Vec3 at = projectile ? by.position() : by.getEyePosition();
		Vec3 way = projectile ? by.getDeltaMovement() : by.getLookAngle().scale(by.distanceTo(this));
		double length = way.length();
		if (!(length > 1e-6)) {
			return DroneHitboxes.NONE;
		}
		Vec3 block = way.scale(1 / length);
		Vec3 from = projectile ? at.subtract(block) : at;
		Vec3 to = at.add(way).add(block);
		// A player's bullet was aimed at where they saw it.
		AABB target = projectile && ((Projectile) by).getOwner() instanceof ServerPlayer shooter && TaczCompat.isBullet(by) ? seenBy(shooter) : getBoundingBox();
		DroneBox box = target instanceof SeenBox seen ? seen.against(from, to) : target instanceof DroneBox now ? now : null;
		if (box == null) {
			return DroneHitboxes.NONE;
		}
		shotBox = box;
		shotPart = box.partOn(from, to, SHOT_REACH);
		shotBy = by.getId();
		shotTick = tickCount;
		shotDamage = 0;
		shotLoss = 0;
		return shotPart;
	}

	private static boolean isBurst(DamageSource source) {
		//? if >=1.21.11 {
		if (source.getDirectEntity() instanceof AbstractThrownPotion) return true;
		//?} else {
		/*if (source.getDirectEntity() instanceof ThrownPotion) return true;
		*///?}
		//? if >=1.21 {
		return source.is(DamageTypes.WIND_CHARGE);
		//?} else {
		/*return false;
		*///?}
	}

	/**
	 * The shot from {@link #propShot} damages a prop ({@link DroneHitboxes#propLoss}), and that's all: the drone stays. If
	 * someone flies it, their game does the flying, so it has to be told. Returns false if it's too old for that (a mod from
	 * before 0.4.0).
	 */
	private boolean shootProp(ServerLevel level, int prop, boolean arrow, float damage) {
		ServerPlayer player = pilot != null ? level.getServer().getPlayerList().getPlayer(pilot) : null;
		if (player != null && !PilotSessions.canTellWear(player)) {
			return false;
		}
		// By all the damage this shot has done, in case it hurts more than once.
		boolean first = shotLoss == 0;
		shotDamage += damage;
		float loss = DroneHitboxes.propLoss(arrow, shotDamage) - shotLoss;
		if (loss <= 0) {
			return true;
		}
		shotLoss += loss;
		Vec3 at = shotBox != null ? shotBox.middle(prop) : position();
		propHealth[prop] = Math.max(0, propHealth[prop] - loss);
		syncProps();
		if (player != null) {
			PilotSessions.tellWear(player, this);
		}
		if (first) {
			level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.04, 0.02, 0.04, 0.2);
			// The pilot's game makes the noise itself.
			level.playSound(player, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.NEUTRAL, 0.7F, 1.9F);
		}
		return true;
	}

	/**
	 * Breaks the drone and removes it. Shot down or blown up, it's wrecked with everything on it (pack, props, VTX, a
	 * safe warhead or dropper load); only a player's punch knocks it down whole, as an item (none for a creative
	 * player).
	 *
	 * @param message what the pilot is told, if someone was flying it
	 * @param punched whether a player's punch did it
	 * @return that message, or the variant of it that says what became of an armed payload
	 */
	protected String destroy(ServerLevel level, DamageSource source, String message, boolean punched) {
		if (payloadArmed && warhead != null) {
			// Armed: the hit sets the warhead off, credited to whoever hit it if that's a player, else the pilot (so a
			// mob shooting the drone down doesn't steal the pilot's kills).
			detonate(level, culprit(level, source.getEntity()), getX(), getY() + CENTER_OFFSET, getZ());
			return message + "_detonated";
		}
		boolean released = false;
		if (payloadArmed && dropper != null && !dropper.isEmpty()) {
			// Armed: the dropper's warheads fall live.
			Entity culprit = culprit(level, source.getEntity());
			while (dropBomb(level, culprit)) {
				released = true;
			}
		}
		if (!punched) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + CENTER_OFFSET, getZ(), 8, 0.15, 0.1, 0.15, 0.02);
		} else if (!(source.getEntity() instanceof Player p && p.getAbilities().instabuild)) {
			//? if >=1.21.2 {
			spawnAtLocation(level, droneStack());
			//?} else {
			/*spawnAtLocation(droneStack());
			*///?}
		}
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.NEUTRAL, 0.8F, 1.4F);
		discard();
		return released ? message + "_released" : message;
	}

	@Override
	public @Nullable ItemStack getPickResult() {
		return droneStack();
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		// The pilot's own is always drawn: a line-of-sight video zooms in on it, however far away it is.
		return distance < 160 * 160 || localPilotCheck.test(this);
	}

	//? if >=1.20.5 {
	@Override
	protected double getDefaultGravity() {
		return 0;
	}
	//?}

	@Override
	protected Entity.MovementEmission getMovementEmission() {
		return Entity.MovementEmission.NONE;
	}

	// ------------------------------------------------------------------ persistence

	//? if >=1.21.2 {
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		Quaternionfc q = getEntityData().get(DATA_ROTATION);
		output.store("rotation", ExtraCodecs.QUATERNIONF, new Quaternionf(q));
		output.putString("frame", frame.id);
		if (hasBattery) {
			output.putFloat("battery", batteryCharge);
		}
		output.store("props", Codec.FLOAT.listOf(), List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]));
		output.storeNullable("warhead", ModComponents.WARHEAD_CODEC, warhead);
		output.storeNullable("dropper", ModComponents.WARHEAD_CODEC.listOf(), dropper);
		if (scout) output.putBoolean("scout", true);
		if (dummy > 0) output.putInt("dummy", dummy);
		if (isPiloted()) output.putBoolean("flown", true); // for maps, which can't see it otherwise; a loaded drone has no pilot
		if (vtx != null) {
			output.putString("vtx", vtx.id);
			if (vtx == Vtx.FIBER) output.putFloat("fiber", fiber);
			if (fiberCut) output.putBoolean("fiber_cut", true);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		input.read("rotation", ExtraCodecs.QUATERNIONF).ifPresent(q -> getEntityData().set(DATA_ROTATION, q));
		// Summoned by a command without data: a 5" with a full pack.
		String frameId = input.getStringOr("frame", "");
		setFrame(Frame.byId(frameId));
		batteryCharge = clamp01(input.getFloatOr("battery", 1F), 1F);
		setHasBattery(frameId.isEmpty() || input.read("battery", Codec.FLOAT).isPresent());
		List<Float> props = input.read("props", Codec.FLOAT.listOf()).orElse(List.of());
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
		syncProps();
		setVtx(Vtx.byId(input.getStringOr("vtx", ""), null));
		fiberCut = input.getBooleanOr("fiber_cut", false);
		setFiber(input.getFloatOr("fiber", 1F));
		warhead = input.read("warhead", ModComponents.WARHEAD_CODEC).orElse(null);
		List<Warhead> load = input.read("dropper", ModComponents.WARHEAD_CODEC.listOf()).orElse(null);
		dropper = warhead == null && load != null ? new ArrayList<>(load) : null;
		carryToo(input.getBooleanOr("scout", false), input.getIntOr("dummy", 0));
		syncPayload();
	}
	//?} else {
	/*// Same keys and formats as the newer versions' ValueOutput.
	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (owner != null) {
			tag.putUUID("owner", owner);
		}
		ExtraCodecs.QUATERNIONF.encodeStart(NbtOps.INSTANCE, new Quaternionf(getEntityData().get(DATA_ROTATION)))
			.result().ifPresent(t -> tag.put("rotation", t));
		tag.putString("frame", frame.id);
		if (hasBattery) {
			tag.putFloat("battery", batteryCharge);
		}
		Codec.FLOAT.listOf().encodeStart(NbtOps.INSTANCE, List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]))
			.result().ifPresent(t -> tag.put("props", t));
		if (warhead != null) {
			ModComponents.WARHEAD_CODEC.encodeStart(NbtOps.INSTANCE, warhead).result().ifPresent(t -> tag.put("warhead", t));
		}
		if (dropper != null) {
			ModComponents.WARHEAD_CODEC.listOf().encodeStart(NbtOps.INSTANCE, dropper).result().ifPresent(t -> tag.put("dropper", t));
		}
		if (scout) tag.putBoolean("scout", true);
		if (dummy > 0) tag.putInt("dummy", dummy);
		if (isPiloted()) tag.putBoolean("flown", true); // for maps, which can't see it otherwise; a loaded drone has no pilot
		if (vtx != null) {
			tag.putString("vtx", vtx.id);
			if (vtx == Vtx.FIBER) tag.putFloat("fiber", fiber);
			if (fiberCut) tag.putBoolean("fiber_cut", true);
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		if (tag.contains("rotation")) {
			ExtraCodecs.QUATERNIONF.parse(NbtOps.INSTANCE, tag.get("rotation")).result().ifPresent(q -> getEntityData().set(DATA_ROTATION, q));
		}
		String frameId = tag.getString("frame");
		setFrame(Frame.byId(frameId));
		batteryCharge = clamp01(tag.contains("battery") ? tag.getFloat("battery") : 1F, 1F);
		setHasBattery(frameId.isEmpty() || tag.contains("battery"));
		List<Float> props = tag.contains("props")
			? Codec.FLOAT.listOf().parse(NbtOps.INSTANCE, tag.get("props")).result().orElse(List.of()) : List.of();
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
		syncProps();
		setVtx(Vtx.byId(tag.getString("vtx"), null));
		fiberCut = tag.getBoolean("fiber_cut");
		setFiber(tag.contains("fiber") ? tag.getFloat("fiber") : 1F);
		warhead = tag.contains("warhead") ? ModComponents.WARHEAD_CODEC.parse(NbtOps.INSTANCE, tag.get("warhead")).result().orElse(null) : null;
		List<Warhead> load = tag.contains("dropper")
			? ModComponents.WARHEAD_CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("dropper")).result().orElse(null) : null;
		dropper = warhead == null && load != null ? new ArrayList<>(load) : null;
		carryToo(tag.getBoolean("scout"), tag.getInt("dummy"));
		syncPayload();
	}
	*///?}

	/** All drones in a level owned by the player. */
	public static List<DroneEntity> ownedBy(ServerLevel level, UUID player) {
		List<DroneEntity> out = new ArrayList<>();
		level.getEntities(EntityTypeTest.forClass(DroneEntity.class), d -> player.equals(d.owner), out);
		return out;
	}
}
