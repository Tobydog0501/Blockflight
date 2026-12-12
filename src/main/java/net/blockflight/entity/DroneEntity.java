package net.blockflight.entity;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import net.blockflight.Blockflight;
import net.blockflight.config.ServerConfig;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.item.RadioItem;
import net.blockflight.physics.FlightInput;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.blockflight.server.PilotSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
//? if <1.21.2 {
/*import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
//? if >=1.21.2 {
import net.minecraft.world.entity.InterpolationHandler;
//?}
//? if >=26.1 {
import net.minecraft.world.entity.LinearInterpolationHandler;
//?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
//? if >=1.21.2 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * A quadcopter in the world.
 *
 * <p>While someone pilots it, the pilot's client runs the physics and is authoritative over the motion; the server
 * relays it to everyone else. While nobody pilots it, the server simulates it as an unpowered body (it falls,
 * tumbles and settles, and falls again if what it settled on goes away).
 */
public class DroneEntity extends Entity {
	/**
	 * Hitbox for being hit, picked and shot at (blocks don't use it: they collide with the profile's physics box).
	 * A bit larger than the quad itself so arrows and bullets can bring it down; it reaches above the frame, where the
	 * props and camera are.
	 */
	public static final float WIDTH = 0.5F;
	public static final float HEIGHT = 0.25F;
	/** The entity position is the bottom of the frame; the physics position is its center, this far above. */
	public static final double CENTER_OFFSET = 0.06;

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
	/** Video channels R1..R8 (Raceband). */
	public static final int VIDEO_CHANNELS = 8;
	public static final int[] CHANNEL_MHZ = {5658, 5695, 5732, 5769, 5806, 5843, 5880, 5917};

	/**
	 * How the drone light changes blocks: tell clients, but no neighbor or shape updates, so it never sets off
	 * observers, redstone, falling blocks or flowing water.
	 */
	private static final int LIGHT_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** Sticks centered, disarmed: the unpiloted fall. The physics only reads it. */
	private static final FlightInput IDLE = new FlightInput();
	/** How deep (blocks) under a resting drone to look for what holds it up. */
	private static final double SUPPORT_PROBE = 0.01;

	/** Set by the client entrypoint: true for the drone the local player is flying. */
	public static Predicate<DroneEntity> localPilotCheck = d -> false;

	private @Nullable UUID owner;
	private @Nullable UUID pilot;

	// Wear, kept with the drone (and its item): the pack's charge and the props' health. Server side.
	private float batteryCharge = 1F;
	private final float[] propHealth = {1F, 1F, 1F, 1F};

	// Server-side unpowered simulation.
	private final DroneState sim = new DroneState();
	private final DronePhysics physics = new DronePhysics();
	private @Nullable DroneProfile fallProfile;
	private boolean simInitialized;
	private boolean resting;

	// Server-side drone light (the pilot's vision "Drone light"). Not saved: every flight starts unlit.
	private boolean lightWanted;
	/** Where this drone's light block is, if it has one. */
	private @Nullable BlockPos lightPos;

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
	/*// The pilot's client moves its own drone and ignores the positions the server sends back.
	@Override
	public boolean isControlledByLocalInstance() {
		return level().isClientSide() ? localPilotCheck.test(this) : pilot == null;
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
	}

	private void clientTick() {
		//? if <1.21.2 {
		/*tickLerp();
		*///?}
		rotO.set(rot);
		rot.set(getEntityData().get(DATA_ROTATION));
		propAngleO = propAngle;
		propAngle += getMotor() * 2.4F;
	}

	private void serverTick(ServerLevel level) {
		updateLight(level);
		if (pilot != null) {
			simInitialized = false;
			return;
		}
		if (fallProfile == null) {
			fallProfile = new DroneProfile().withPayload(payloadGrams());
		}
		if (simInitialized && resting) {
			if (supported(level, fallProfile)) {
				return;
			}
			// What it sat on is gone: start again from the entity (which may also have been moved, e.g. by a piston).
			simInitialized = false;
		}
		LevelCollider collider = new LevelCollider(level);
		if (!simInitialized) {
			sim.pos.set(getX(), getY() + CENTER_OFFSET, getZ());
			// The pilot's profile may have had a smaller hitbox than ours: don't start inside the ground.
			collider.depenetrate(sim.pos, fallProfile.hitboxSize / 2.0, fallProfile.hitboxHeight() / 2.0);
			Vec3 v = getDeltaMovement();
			sim.vel.set(v.x * 20, v.y * 20, v.z * 20);
			Quaternionfc q = getEntityData().get(DATA_ROTATION);
			sim.rot.set(q.x(), q.y(), q.z(), q.w());
			sim.armed = false;
			sim.motor = getMotor();
			simInitialized = true;
			resting = false;
		}
		for (int i = 0; i < 25; i++) {
			physics.step(sim, IDLE, fallProfile, collider);
			if (sim.impactVelocity.lengthSquared() > 0 && onUnpilotedContact(level, sim.pos)) {
				return; // it went off
			}
		}
		if (sim.pos.y < level.getMinY() - 64) {
			discard();
			return;
		}
		applyState(sim.pos.x, sim.pos.y, sim.pos.z, sim.vel.x, sim.vel.y, sim.vel.z, sim.rot, (float) sim.motor, false);
		if (sim.onGround && sim.vel.lengthSquared() < 1e-4 && sim.omega.lengthSquared() < 1e-3 && sim.motor < 0.01) {
			resting = true;
		}
	}

	/**
	 * Whether something still holds a resting drone up: any block shape in a thin slab under its physics box. Same
	 * shapes as {@link LevelCollider}, so it agrees with the physics about what can be stood on.
	 */
	private boolean supported(ServerLevel level, DroneProfile p) {
		double hw = p.hitboxSize / 2.0;
		double bottom = getY() + CENTER_OFFSET - p.hitboxHeight() / 2.0;
		AABB below = new AABB(getX() - hw, bottom - SUPPORT_PROBE, getZ() - hw, getX() + hw, bottom, getZ() + hw);
		return level.getBlockCollisions(null, below).iterator().hasNext();
	}

	/**
	 * Called while nobody flies the drone, after each physics step in which it touched a block. Returns true if the
	 * drone is gone because of it (a kamikaze's armed payload went off).
	 */
	protected boolean onUnpilotedContact(ServerLevel level, Vector3dc center) {
		return false;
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
		lightWanted = false;
		clearLight();
		getEntityData().set(DATA_PILOTED, pilot != null);
		getEntityData().set(DATA_VTX, -1);
		getEntityData().set(DATA_JAM, 0F);
		getEntityData().set(DATA_VOLTAGE, 0F);
		if (pilot == null) {
			getEntityData().set(DATA_ARMED, false);
			getEntityData().set(DATA_PILOT_NAME, "");
			simInitialized = false;
		}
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
		getEntityData().set(DATA_VTX, channel >= 0 && channel < VIDEO_CHANNELS ? channel : -1);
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

	// ------------------------------------------------------------------ wear

	/** Battery charge, 0..1. */
	public float batteryCharge() {
		return batteryCharge;
	}

	/** Health of the four props (0..1), front left, front right, rear left, rear right. A copy. */
	public float[] propHealth() {
		return propHealth.clone();
	}

	/** Sets the wear (server side): charge 0..1, prop health 0..1 each, and the voltage people watching see. */
	public void setWear(float charge, float[] props, float voltage) {
		batteryCharge = clamp01(charge, batteryCharge);
		for (int i = 0; i < 4 && i < props.length; i++) {
			propHealth[i] = clamp01(props[i], propHealth[i]);
		}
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

	// ------------------------------------------------------------------ drone light

	/** The pilot wants a light that moves with the drone (vision "Drone light"). Only while someone flies it. */
	public void setLightWanted(boolean wanted) {
		lightWanted = wanted && pilot != null;
		if (!lightWanted) {
			clearLight();
		}
	}

	/** Where this drone's light block is (server side), or null. */
	public @Nullable BlockPos lightPos() {
		return lightPos;
	}

	/**
	 * Keeps an invisible light block in the drone's block (or the one above, if that one is taken by grass, a slab...)
	 * while the pilot wants it. It only goes into air or a water source (waterlogged), never replaces anything else.
	 */
	private void updateLight(ServerLevel level) {
		int brightness = ServerConfig.get().droneLightLevel;
		if (!lightWanted || pilot == null || brightness <= 0) {
			clearLight();
			return;
		}
		BlockPos center = BlockPos.containing(getX(), getY() + CENTER_OFFSET, getZ());
		BlockPos target = null;
		for (BlockPos pos : new BlockPos[] {center, center.above()}) {
			BlockState state = level.getBlockState(pos);
			if ((pos.equals(lightPos) && state.is(Blocks.LIGHT)) || canHoldLight(state)) {
				target = pos;
				break;
			}
		}
		if (Objects.equals(target, lightPos)) {
			return;
		}
		clearLight();
		if (target == null) {
			return;
		}
		boolean water = level.getBlockState(target).is(Blocks.WATER);
		BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, brightness).setValue(LightBlock.WATERLOGGED, water);
		if (level.setBlock(target, light, LIGHT_FLAGS)) {
			lightPos = target.immutable();
		}
	}

	private static boolean canHoldLight(BlockState state) {
		return state.isAir() || (state.is(Blocks.WATER) && state.getFluidState().isSource());
	}

	/** Takes the light block away again (back to air, or water if it was waterlogged), if it is still there. */
	private void clearLight() {
		BlockPos pos = lightPos;
		if (pos == null) {
			return;
		}
		lightPos = null;
		if (!(level() instanceof ServerLevel level) || !level.isLoaded(pos)) {
			return;
		}
		BlockState state = level.getBlockState(pos);
		if (state.is(Blocks.LIGHT)) {
			level.setBlock(pos, state.getValue(LightBlock.WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), LIGHT_FLAGS);
		}
	}

	/**
	 * Removes the light with the drone. A kamikaze is removed right before its blast, and must be: a light block is as
	 * blast-proof as bedrock and would smother an explosion that starts inside it.
	 */
	@Override
	public void remove(Entity.RemovalReason reason) {
		clearLight();
		super.remove(reason);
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
		if (held.is(ModItems.LIPO_BATTERY) || held.is(ModItems.SPARE_PROPS)) {
			if (!level().isClientSide()) {
				serviceWith(player, held);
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
		if (held.isEmpty() && player.isShiftKeyDown() && !isPiloted()) {
			if (!level().isClientSide()) {
				if (!canBeFlownBy(player)) {
					Blockflight.overlay(player, Component.translatable("message.blockflight.not_your_drone"));
					return InteractionResult.FAIL;
				}
				pickUp(player);
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	/** Swaps the pack for a LiPo Battery, or fits Spare Props. Not while someone flies it. */
	private void serviceWith(Player player, ItemStack held) {
		if (isPiloted()) {
			Blockflight.overlay(player, Component.translatable("message.blockflight.drone_busy"));
			return;
		}
		if (held.is(ModItems.SPARE_PROPS)) {
			if (!propsDamaged()) {
				Blockflight.overlay(player, Component.translatable("message.blockflight.props_fine"));
				return;
			}
			java.util.Arrays.fill(propHealth, 1F);
			//? if >=1.20.5 {
			held.consume(1, player);
			//?} else {
			/*if (!player.getAbilities().instabuild) held.shrink(1);
			*///?}
			Blockflight.overlay(player, Component.translatable("message.blockflight.props_replaced"));
			level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.7F, 1.6F);
			return;
		}
		// Battery swap: the drone gets the held pack, the player gets the drone's pack back.
		float incoming = ItemData.getOrDefault(held, ModComponents.BATTERY_CHARGE, 1F);
		float outgoing = batteryCharge;
		batteryCharge = incoming;
		if (outgoing >= 1F) {
			ItemData.remove(held, ModComponents.BATTERY_CHARGE);
		} else {
			ItemData.set(held, ModComponents.BATTERY_CHARGE, outgoing);
		}
		Blockflight.overlay(player, Component.translatable("message.blockflight.battery_swapped",
			Math.round(incoming * 100), Math.round(outgoing * 100)));
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.6F, 1.5F);
	}

	/** Extra mass (grams) this drone carries on top of the profile it is flown with. */
	public double payloadGrams() {
		return 0;
	}

	/** Call when {@link #payloadGrams()} changes, so the unpiloted fall uses the new mass. */
	protected void payloadChanged() {
		fallProfile = null;
	}

	/** The item this drone is placed from, picked up as and dropped as. */
	protected Item droneItem() {
		return ModItems.DRONE;
	}

	/** This drone as an item stack, carrying whatever the item stores (e.g. a kamikaze's payload). */
	protected ItemStack droneStack() {
		ItemStack stack = new ItemStack(droneItem());
		if (batteryCharge < 1F) {
			ItemData.set(stack, ModComponents.BATTERY_CHARGE, batteryCharge);
		}
		if (propsDamaged()) {
			ItemData.set(stack, ModComponents.PROP_HEALTH, List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]));
		}
		return stack;
	}

	/** Takes on what the item it was placed from stores (its battery and props; a kamikaze's payload). */
	public void copyFromStack(ItemStack stack) {
		batteryCharge = clamp01(ItemData.getOrDefault(stack, ModComponents.BATTERY_CHARGE, 1F), 1F);
		List<Float> props = ItemData.getOrDefault(stack, ModComponents.PROP_HEALTH, List.of());
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
	}

	private void pickUp(Player player) {
		if (!player.getAbilities().instabuild || !player.getInventory().contains(droneStack())) {
			ItemStack stack = droneStack();
			if (!player.getInventory().add(stack) && level() instanceof ServerLevel serverLevel) {
				//? if >=1.21.2 {
				spawnAtLocation(serverLevel, stack);
				//?} else {
				/*spawnAtLocation(stack);
				*///?}
			}
		}
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
		discard();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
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
	 * Destroyed (see {@link #destroy}) by a player's hit, an explosion, or anything shot or thrown at it: arrows,
	 * tridents, snowballs, and other mods' bullets (e.g. TaCZ), whatever damage type they use, as long as they are
	 * projectiles. A piloted drone is shot down mid-air the same way; the pilot is told and returns to their body. The
	 * pilot can't hit their own drone.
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
		UUID pilotId = pilot;
		String reason = destroy(level, source, shot);
		if (pilotId != null) {
			PilotSessions.droneDestroyed(level, this, pilotId, reason);
		}
		return true;
	}

	/**
	 * Breaks the drone: drops it as an item (unless a creative player broke it) and removes it.
	 *
	 * @param shot whether a projectile did it
	 * @return the message for the pilot, if someone was flying it
	 */
	protected String destroy(ServerLevel level, DamageSource source, boolean shot) {
		if (!(source.getEntity() instanceof Player p && p.getAbilities().instabuild)) {
			//? if >=1.21.2 {
			spawnAtLocation(level, droneStack());
			//?} else {
			/*spawnAtLocation(droneStack());
			*///?}
		}
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.NEUTRAL, 0.8F, 1.4F);
		discard();
		return shot ? "message.blockflight.shot_down" : "message.blockflight.drone_destroyed";
	}

	@Override
	public @Nullable ItemStack getPickResult() {
		return droneStack();
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 160 * 160;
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
		output.putFloat("battery", batteryCharge);
		output.store("props", Codec.FLOAT.listOf(), List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		input.read("rotation", ExtraCodecs.QUATERNIONF).ifPresent(q -> getEntityData().set(DATA_ROTATION, q));
		// Drones saved before 0.4.0 have a full pack and new props.
		batteryCharge = clamp01(input.getFloatOr("battery", 1F), 1F);
		List<Float> props = input.read("props", Codec.FLOAT.listOf()).orElse(List.of());
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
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
		tag.putFloat("battery", batteryCharge);
		Codec.FLOAT.listOf().encodeStart(NbtOps.INSTANCE, List.of(propHealth[0], propHealth[1], propHealth[2], propHealth[3]))
			.result().ifPresent(t -> tag.put("props", t));
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
		if (tag.contains("rotation")) {
			ExtraCodecs.QUATERNIONF.parse(NbtOps.INSTANCE, tag.get("rotation")).result().ifPresent(q -> getEntityData().set(DATA_ROTATION, q));
		}
		batteryCharge = clamp01(tag.contains("battery") ? tag.getFloat("battery") : 1F, 1F);
		List<Float> props = tag.contains("props")
			? Codec.FLOAT.listOf().parse(NbtOps.INSTANCE, tag.get("props")).result().orElse(List.of()) : List.of();
		for (int i = 0; i < 4; i++) {
			propHealth[i] = i < props.size() ? clamp01(props.get(i), 1F) : 1F;
		}
	}
	*///?}

	/** All drones (of every kind) in a level owned by the player. */
	public static List<DroneEntity> ownedBy(ServerLevel level, UUID player) {
		List<DroneEntity> out = new ArrayList<>();
		level.getEntities(EntityTypeTest.forClass(DroneEntity.class), d -> player.equals(d.owner), out);
		return out;
	}
}
