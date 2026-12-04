package net.blockflight.client.session;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.LevelCollider;
import net.blockflight.network.ModPayloads;
import net.blockflight.registry.ModEntities;
import net.blockflight.physics.Collider;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.FlightInput;
import net.blockflight.physics.FlightMode;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionfc;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * The local pilot's flight: owns the physics loop, arming logic, video link and camera state.
 * One instance; {@link #active()} is true while the player is "in the goggles".
 */
public final class FpvSession {
	public enum Warning {
		NO_RADIO("NO RADIO"),
		NOT_CALIBRATED("CALIBRATE RADIO"),
		RX_LOSS("RX LOSS"),
		FAILSAFE("FAILSAFE"),
		CRASH("CRASH"),
		WATER("WATER"),
		THROTTLE("THROTTLE"),
		ARM_SWITCH("ARM SWITCH");

		public final String text;

		Warning(String text) {
			this.text = text;
		}
	}

	/** What is being flown in the current session. */
	public enum Kind { ENTITY, FREECAM }

	private static final FpvSession INSTANCE = new FpvSession();
	/** Range used for freecam: only the client's loaded chunks limit it. */
	private static final int FREECAM_RANGE = 100_000;
	private static final int PENDING_TIMEOUT_TICKS = 60;

	private final DronePhysics physics = new DronePhysics();
	private final DroneState state = new DroneState();
	private final DroneState prev = new DroneState();
	private final FlightInput input = new FlightInput();
	private final SignalModel signal = new SignalModel();

	private boolean active;
	private Kind kind = Kind.ENTITY;
	private int nextLocalId = -1000;
	/** Server rule: null = no rules received (vanilla server / mod missing), which allows freecam. */
	private @Nullable Boolean serverAllowsFreecam;
	private int pendingDroneId = -1;
	private int pendingTicks;
	private @Nullable DroneEntity drone;
	private final Vector3d home = new Vector3d();
	private float homeYaw;
	private int serverRange = 160;

	private double accumulator;
	private long lastFrameNanos;
	private double alpha;

	private boolean armSwitchPrev;
	private boolean needSwitchCycle;
	private boolean crashed;
	private boolean wentInWater;
	private boolean failsafe;
	private boolean rxLoss;
	private double armedSeconds;
	private int beepCooldown;
	private float lastHealth = -1;
	private @Nullable Warning refused;

	public static FpvSession get() {
		return INSTANCE;
	}

	private FpvSession() {
		DroneEntity.localPilotCheck = d -> active && d == drone;
	}

	// ------------------------------------------------------------------ lifecycle

	public boolean active() {
		return active && drone != null;
	}

	public @Nullable DroneEntity drone() {
		return drone;
	}

	public Kind kind() {
		return kind;
	}

	/** True if the server runs this mod (so entity drones are possible). */
	public static boolean serverHasMod() {
		return ClientPlayNetworking.canSend(ModPayloads.EnterFpvC2S.TYPE);
	}

	public void requestToggle() {
		if (active || pendingDroneId >= 0) {
			requestExit();
		} else if (useFreecam()) {
			beginFreecam();
		} else {
			ClientPlayNetworking.send(new ModPayloads.EnterFpvC2S(-1));
		}
	}

	public void requestQuickDeploy() {
		if (active || pendingDroneId >= 0) {
			return;
		}
		if (useFreecam()) {
			beginFreecam();
		} else {
			ClientPlayNetworking.send(new ModPayloads.QuickDeployC2S());
		}
	}

	/** Freecam if chosen, or as a fallback when the server doesn't have the mod. */
	private boolean useFreecam() {
		if (ClientConfig.get().droneType == ClientConfig.DroneType.FREECAM) {
			return true;
		}
		if (!serverHasMod()) {
			//? if >=26.1 {
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable("message.blockflight.freecam_fallback"), false);
			//?} else {
			/*Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("message.blockflight.freecam_fallback"), false);
			*///?}
			return true;
		}
		return false;
	}

	public void requestExit() {
		if (kind == Kind.ENTITY && ClientPlayNetworking.canSend(ModPayloads.ExitFpvC2S.TYPE)) {
			ClientPlayNetworking.send(new ModPayloads.ExitFpvC2S());
		}
		stop();
	}

	/** Server rules arrive on join when the server has the mod. */
	public void onServerRules(ModPayloads.ServerRulesS2C rules) {
		serverAllowsFreecam = rules.allowFreecam();
	}

	public void onDisconnect() {
		stop();
		serverAllowsFreecam = null;
	}

	/** Starts flying a client-only camera rig: nothing exists on the server. */
	private void beginFreecam() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		if (Boolean.FALSE.equals(serverAllowsFreecam)) {
			//? if >=26.1 {
			mc.gui.hud.setOverlayMessage(Component.translatable("message.blockflight.freecam_disabled"), false);
			//?} else {
			/*mc.gui.setOverlayMessage(Component.translatable("message.blockflight.freecam_disabled"), false);
			*///?}
			return;
		}
		DroneEntity rig = ModEntities.DRONE.create(mc.level, EntitySpawnReason.LOAD);
		if (rig == null) return;
		rig.setId(nextLocalId--);
		Vec3 look = mc.player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
		Vec3 start = mc.player.getEyePosition().add(flat.scale(0.6));
		rig.setPos(start.x, start.y - DroneEntity.CENTER_OFFSET, start.z);
		rig.setInitialYaw(mc.player.getYRot());
		mc.level.addEntity(rig);
		home.set(start.x, start.y, start.z);
		homeYaw = mc.player.getYRot();
		serverRange = FREECAM_RANGE;
		takeControl(rig, Kind.FREECAM);
	}

	/** Server accepted: wait until the drone entity exists on our side, then take over. */
	public void onSessionStart(ModPayloads.SessionStartS2C p) {
		pendingDroneId = p.droneId();
		pendingTicks = 0;
		home.set(p.homeX(), p.homeY(), p.homeZ());
		homeYaw = p.homeYaw();
		serverRange = p.maxRange();
		tryBegin();
	}

	public void onSessionEnd(ModPayloads.SessionEndS2C p) {
		boolean wasFlying = active || pendingDroneId >= 0;
		stop();
		if (wasFlying && !p.reason().isEmpty()) {
			//? if >=26.1 {
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable(p.reason()), false);
			//?} else {
			/*Minecraft.getInstance().gui.setOverlayMessage(Component.translatable(p.reason()), false);
			*///?}
		}
	}

	private void tryBegin() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || pendingDroneId < 0) return;
		if (!(mc.level.getEntity(pendingDroneId) instanceof DroneEntity d)) return;
		pendingDroneId = -1;
		takeControl(d, Kind.ENTITY);
	}

	private void takeControl(DroneEntity d, Kind k) {
		Minecraft mc = Minecraft.getInstance();
		drone = d;
		kind = k;
		active = true;

		Quaternionfc q = d.syncedRotation();
		state.resetAt(d.getX(), d.getY() + DroneEntity.CENTER_OFFSET, d.getZ(), 0);
		state.rot.set(q.x(), q.y(), q.z(), q.w()).normalize();
		Vec3 v = d.getDeltaMovement();
		state.vel.set(v.x * 20, v.y * 20, v.z * 20);
		state.armed = false;
		prev.copyFrom(state);
		accumulator = 0;
		lastFrameNanos = 0;
		armedSeconds = 0;
		crashed = false;
		wentInWater = false;
		failsafe = false;
		rxLoss = false;
		signal.reset();
		Bindings.clearToggle(Action.ARM);
		armSwitchPrev = Bindings.isOn(Action.ARM);
		needSwitchCycle = armSwitchPrev;
		refused = null;
		lastHealth = mc.player != null ? mc.player.getHealth() : -1;
		// Read the sticks now so arming checks never see stale values from a previous flight.
		JoystickManager.get().poll();
		readSticks();
		mc.setCameraEntity(d);
	}

	private void stop() {
		Minecraft mc = Minecraft.getInstance();
		boolean was = active;
		DroneEntity old = drone;
		active = false;
		pendingDroneId = -1;
		drone = null;
		if (kind == Kind.FREECAM && old != null && mc.level != null && old.getId() < 0) {
			mc.level.removeEntity(old.getId(), Entity.RemovalReason.DISCARDED);
		}
		state.armed = false;
		input.set(0, 0, 0, 0);
		input.turtle = false;
		Bindings.clearToggle(Action.ARM);
		if (was && mc.player != null) {
			mc.setCameraEntity(mc.player);
		}
	}

	// ------------------------------------------------------------------ per frame

	/** Called every frame before the camera is set up: polls the radio and advances the physics. */
	public void onFrame() {
		JoystickManager.get().poll();
		Minecraft mc = Minecraft.getInstance();
		if (!active()) {
			lastFrameNanos = 0;
			return;
		}
		if (drone.isRemoved() || mc.level == null || drone.level() != mc.level) {
			stop();
			return;
		}
		long now = System.nanoTime();
		if (mc.isPaused() || lastFrameNanos == 0) {
			lastFrameNanos = now;
			syncEntity();
			return;
		}
		double frameDt = Math.min(0.1, (now - lastFrameNanos) / 1e9);
		lastFrameNanos = now;

		readSticks();
		DroneProfile profile = ProfileStore.active();
		boolean ghost = kind == Kind.FREECAM && ClientConfig.get().freecamGhost;
		Collider collider = ghost ? Collider.NONE : new LevelCollider(mc.level);
		accumulator += frameDt;
		int steps = 0;
		if (ghost && !state.armed) {
			// A disarmed ghost camera parks in place instead of falling through the world.
			state.vel.zero();
			state.omega.zero();
			state.motor = 0;
			prev.copyFrom(state);
			accumulator = 0;
		}
		boolean wall = ClientConfig.get().rangeEdge == ClientConfig.RangeEdge.WALL && mc.player != null;
		Vec3 pilot = wall ? mc.player.getEyePosition() : null;
		double wallRadius = wall ? SignalModel.rangeFor(serverRange) - 1.5 : 0;
		while (accumulator >= DronePhysics.DT && steps < 50) {
			prev.copyFrom(state);
			DronePhysics.Event ev = physics.step(state, input, profile, collider);
			handleEvent(ev);
			if (wall) {
				keepInsideRange(pilot, wallRadius);
			}
			accumulator -= DronePhysics.DT;
			steps++;
		}
		if (steps == 50) accumulator = 0;
		alpha = accumulator / DronePhysics.DT;
		if (state.armed) armedSeconds += frameDt;
		if (state.pos.y < mc.level.getMinY() - 32) {
			reset(); // fell out of the world
		}
		syncEntity();
	}

	/** "Stop at edge": an invisible cylinder around the pilot that the drone slides along instead of leaving. */
	private void keepInsideRange(Vec3 pilot, double radius) {
		double dx = state.pos.x - pilot.x;
		double dz = state.pos.z - pilot.z;
		double d = Math.sqrt(dx * dx + dz * dz);
		if (d <= radius || d < 1e-6) {
			return;
		}
		double nx = dx / d;
		double nz = dz / d;
		state.pos.x = pilot.x + nx * radius;
		state.pos.z = pilot.z + nz * radius;
		double outward = state.vel.x * nx + state.vel.z * nz;
		if (outward > 0) {
			state.vel.x -= outward * nx;
			state.vel.z -= outward * nz;
		}
	}

	private void readSticks() {
		JoystickManager js = JoystickManager.get();
		ControllerProfile cp = js.profile();
		if (cp == null || !js.isConnected() || !cp.isComplete()) {
			input.set(0, 0, 0, 0);
			return;
		}
		float[] axes = js.axes();
		input.set(cp.read(Channel.ROLL, axes), cp.read(Channel.PITCH, axes), cp.read(Channel.YAW, axes), cp.read(Channel.THROTTLE, axes));
		input.mode = Bindings.isOn(Action.ANGLE_MODE) ? FlightMode.ANGLE
			: Bindings.isOn(Action.HORIZON_MODE) ? FlightMode.HORIZON : FlightMode.ACRO;
		input.turtle = state.armed && Bindings.isOn(Action.TURTLE);
	}

	private void handleEvent(DronePhysics.Event ev) {
		if (ev == DronePhysics.Event.NONE) return;
		if (ev == DronePhysics.Event.CRASH) {
			crashed = true;
			DroneSounds.playLocal(SoundEvents.ITEM_BREAK.value(), state.pos, 0.8F, 1.3F);
		} else if (ev == DronePhysics.Event.WATER) {
			wentInWater = true;
			DroneSounds.playLocal(SoundEvents.GENERIC_EXTINGUISH_FIRE, state.pos, 0.6F, 1.6F);
		}
		disarm(true);
	}

	/** Keeps the client-side entity exactly where the local simulation is, every frame. */
	private void syncEntity() {
		Vector3d p = interpolatedPos(new Vector3d());
		drone.setPos(p.x, p.y - DroneEntity.CENTER_OFFSET, p.z);
		drone.xo = drone.getX();
		drone.yo = drone.getY();
		drone.zo = drone.getZ();
		drone.xOld = drone.getX();
		drone.yOld = drone.getY();
		drone.zOld = drone.getZ();
		drone.setYRot(state.yawDegrees());
		drone.yRotO = drone.getYRot();
	}

	// ------------------------------------------------------------------ per tick

	/** Called at the end of every client tick. */
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		Bindings.update();
		if (mc.player == null || mc.level == null) {
			if (active || pendingDroneId >= 0) stop();
			return;
		}
		if (Bindings.fired(Action.TOGGLE_GOGGLES)) requestToggle();
		if (Bindings.fired(Action.QUICK_DEPLOY)) requestQuickDeploy();
		if (Bindings.fired(Action.TOGGLE_OSD)) {
			OsdStore.get().enabled = !OsdStore.get().enabled;
			OsdStore.save();
		}
		if (Bindings.fired(Action.CAMERA_VIEW) && active()) {
			ClientConfig.CameraView[] views = ClientConfig.CameraView.values();
			ClientConfig.get().cameraView = views[(ClientConfig.get().cameraView.ordinal() + 1) % views.length];
			ClientConfig.save();
		}

		if (pendingDroneId >= 0) {
			tryBegin();
			if (pendingDroneId >= 0 && ++pendingTicks > PENDING_TIMEOUT_TICKS) {
				requestExit();
			}
		}
		if (!active()) {
			return;
		}

		JoystickManager js = JoystickManager.get();
		boolean radioOk = js.isConnected();
		rxLoss = !radioOk;

		ClientConfig cfg = ClientConfig.get();
		boolean failsafeAtEdge = cfg.rangeEdge == ClientConfig.RangeEdge.FAILSAFE;
		signal.update(mc.level, mc.player.getEyePosition(), new Vec3(state.pos.x, state.pos.y, state.pos.z), serverRange,
			cfg.signalObstruction, cfg.signalLoss, failsafeAtEdge);
		failsafe = failsafeAtEdge && signal.lost();

		updateArming(radioOk);

		if (Bindings.fired(Action.RESET)) {
			reset();
		}
		if (Bindings.isOn(Action.BEEPER) && --beepCooldown <= 0) {
			if (kind == Kind.ENTITY && ClientPlayNetworking.canSend(ModPayloads.BeepC2S.TYPE)) {
				ClientPlayNetworking.send(new ModPayloads.BeepC2S());
			} else {
				DroneSounds.playLocal(SoundEvents.NOTE_BLOCK_BIT.value(), state.pos, 1.0F, 1.9F);
			}
			beepCooldown = 10;
		}
		if (ClientConfig.get().exitWhenHurt && lastHealth >= 0 && mc.player.getHealth() < lastHealth) {
			requestExit();
			return;
		}
		lastHealth = mc.player.getHealth();

		if (kind != Kind.ENTITY || !ClientPlayNetworking.canSend(ModPayloads.DroneStateC2S.TYPE)) {
			return; // freecam: nothing to tell the server
		}
		ClientPlayNetworking.send(new ModPayloads.DroneStateC2S(
			drone.getId(), state.pos.x, state.pos.y, state.pos.z,
			(float) state.vel.x, (float) state.vel.y, (float) state.vel.z,
			(float) state.rot.x, (float) state.rot.y, (float) state.rot.z, (float) state.rot.w,
			(float) state.motor, state.armed
		));
	}

	private void updateArming(boolean radioOk) {
		boolean armSwitch = Bindings.isOn(Action.ARM);
		boolean rising = armSwitch && !armSwitchPrev;
		armSwitchPrev = armSwitch;

		if (!armSwitch) {
			needSwitchCycle = false;
			crashed = false;
			wentInWater = false;
			refused = null;
		}
		if (state.armed) {
			if (!armSwitch) {
				disarm(false);
			} else if (!radioOk || failsafe) {
				disarm(true);
			}
			return;
		}
		if (rising) {
			Warning blocker = armingBlocker(radioOk);
			if (blocker == null) {
				state.armed = true;
				armedSeconds = 0;
			} else {
				// Like Betaflight: a refused arm needs the switch flipped off and on again.
				refused = blocker;
				needSwitchCycle = true;
			}
		}
	}

	/** Why the quad refuses to arm right now, or null if it can. */
	private @Nullable Warning armingBlocker(boolean radioOk) {
		ControllerProfile cp = JoystickManager.get().profile();
		if (cp == null) return Warning.NO_RADIO;
		if (!cp.isComplete()) return Warning.NOT_CALIBRATED;
		if (!radioOk) return Warning.RX_LOSS;
		if (failsafe) return Warning.FAILSAFE;
		if (crashed) return Warning.CRASH;
		if (wentInWater) return Warning.WATER;
		if (needSwitchCycle) return Warning.ARM_SWITCH;
		if (input.throttle > 0.05) return Warning.THROTTLE;
		return null;
	}

	private void disarm(boolean requireCycle) {
		state.armed = false;
		if (requireCycle) needSwitchCycle = true;
	}

	/** Back to the launch point, disarmed. */
	public void reset() {
		state.resetAt(home.x, home.y, home.z, homeYaw);
		prev.copyFrom(state);
		crashed = false;
		wentInWater = false;
		disarm(Bindings.isOn(Action.ARM));
		armedSeconds = 0;
		signal.reset();
	}

	// ------------------------------------------------------------------ queries for camera / OSD / renderer

	public Vector3d interpolatedPos(Vector3d dest) {
		return prev.pos.lerp(state.pos, alpha, dest);
	}

	public Quaterniond interpolatedRot(Quaterniond dest) {
		return prev.rot.slerp(state.rot, alpha, dest);
	}

	public DroneState state() {
		return state;
	}

	public FlightInput input() {
		return input;
	}

	public SignalModel signal() {
		return signal;
	}

	public Vector3d home() {
		return home;
	}

	public double armedSeconds() {
		return armedSeconds;
	}

	public @Nullable Warning warning() {
		if (!active()) return null;
		if (rxLoss) return Warning.RX_LOSS;
		if (failsafe) return Warning.FAILSAFE;
		if (state.armed) return null;
		if (refused != null && needSwitchCycle) return refused;
		Warning w = armingBlocker(JoystickManager.get().isConnected());
		// Only nag about throttle once the pilot is actually trying to arm.
		if (w == Warning.THROTTLE && !Bindings.isOn(Action.ARM)) return null;
		return w;
	}

	public FlightMode flightMode() {
		return input.mode;
	}
}
