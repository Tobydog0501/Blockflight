package net.blockflight.client.session;

import java.util.UUID;
import net.blockflight.client.net.ClientNet;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.record.ExtraViews;
import net.blockflight.client.sound.DroneSounds;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.FiberEntity;
import net.blockflight.entity.LevelCollider;
import net.blockflight.item.RadioItem;
import net.blockflight.network.ModPayloads;
import net.blockflight.osd.FlightStats;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModEntities;
import net.blockflight.physics.Battery;
import net.blockflight.physics.Collider;
import net.blockflight.physics.DronePhysics;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.FlightInput;
import net.blockflight.physics.FlightMode;
import net.blockflight.physics.GpsRescue;
import net.blockflight.physics.MouseFlight;
import net.blockflight.physics.TiltBox;
import net.blockflight.physics.Vtx;
import net.blockflight.physics.Wind;
import net.blockflight.physics.ImpactFuse;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
//? if >=1.21.11 {
import net.minecraft.world.entity.EntitySpawnReason;
//?}
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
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
		NO_FIBER("NO FIBER"),
		RANGE_LIMIT("RANGE LIMIT"),
		CRASH("CRASH"),
		WATER("WATER"),
		TANGLED("TANGLED"),
		NO_BATTERY("NO BATTERY"),
		THROTTLE("THROTTLE"),
		ARM_SWITCH("ARM SWITCH"),
		BATTERY_EMPTY("BATTERY EMPTY"),
		LAND_NOW("LAND NOW"),
		LOW_BATTERY("LOW BATTERY"),
		PROP_DAMAGE("PROP DAMAGE"),
		CHANNEL("CHANNEL");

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
	/** An unchanged drone state (e.g. parked) is sent again only this often, as a keepalive. */
	private static final int STATE_KEEPALIVE_TICKS = 20;
	/** After a detonation, how long to wait at least for the server to end the session (as long as the static shows). */
	private static final int DETONATION_TICKS = 20;

	private final DronePhysics physics = new DronePhysics();
	private final DroneState state = new DroneState();
	private final DroneState prev = new DroneState();
	/** What the physics flies with: the pilot's sticks, or GPS Rescue's; plus the wind. */
	private final FlightInput input = new FlightInput();
	/** The pilot's sticks. */
	private final FlightInput sticks = new FlightInput();
	/** They were the keyboard's, and not a radio's, when they were last read. */
	private boolean keyboardSticks;
	private final SignalModel signal = new SignalModel();
	private final GpsRescue rescue = new GpsRescue();
	private final MouseFlight mouse = new MouseFlight();

	private boolean active;
	private Kind kind = Kind.ENTITY;
	private int nextLocalId = -1000;
	/** Server rule: null = no rules received (vanilla server / mod missing), which allows freecam. */
	private @Nullable Boolean serverAllowsFreecam;
	/** The number of the server's last question whether our Freecam is off (null: it hasn't asked), and what we answered. */
	private @Nullable Long freecamQuestion;
	private boolean freecamAnswer;
	private int pendingDroneId = -1;
	/** How long the server has to say why the drone we flew is gone. */
	private static final long REASON_NANOS = 1_000_000_000L;
	/** After that long without a word from it, only our game has lost the drone. (A big blast can keep the server busy for a while before it says something.) */
	private static final long SILENCE_NANOS = 2_000_000_000L;
	/** When it was gone from the world while we flew it (System.nanoTime), or 0; and which one it was. */
	private long vanishedNanos;
	private @Nullable DroneEntity vanished;
	private int pendingTicks;
	/** The flight we asked for is a quick deploy: the server puts the drone level in front of us, standing still. */
	private boolean deploying;
	private @Nullable DroneEntity drone;
	private final Vector3d home = new Vector3d();
	private float homeYaw;
	private int serverRange = 160;
	/**
	 * Flying inside a Replay Mod replay: where the pilot stands (the replay camera's eye at launch) and which way it
	 * looked. Replay Mod's camera follows the drone, so the pilot can't be taken from it while flying.
	 */
	private @Nullable Vec3 replayPilotEye;
	private float replayPilotYRot;
	private float replayPilotXRot;
	/** Prop spin of the drone we fly, advanced per frame (the replay may be paused, a freecam rig has no synced motor). */
	private float propAngle;

	private double accumulator;
	private long lastFrameNanos;
	private double alpha;
	/** Collision size the drone was last moved clear of the ground with (see {@link #unstick}). */
	private double unstuckHitbox = -1;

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

	// Payload (a warhead or a dropper). Armed by its own switch, independent of the motors.
	private boolean payloadArmed;
	/** What the server was last told about {@link #payloadArmed} (it starts every flight safe). */
	private boolean payloadArmedSent;
	private boolean payloadNeedsCycle;
	private boolean detonationSent;
	private int detonationTicks;
	/** A Dummy Payload's hit: the best that a contact has come to so far, when it began (System.nanoTime, 0: no contact), and when the last one was told. */
	private ImpactFuse.@Nullable Verdict dummyHit;
	private long dummyHitNanos;
	private long dummyToldNanos;
	/** A crash is one hit after another: they're judged together after this long. And the next one counts only after a while. */
	private static final long DUMMY_HIT_NANOS = 150_000_000L;
	private static final long DUMMY_REST_NANOS = 1_500_000_000L;
	/** Slower than this (m/s) it isn't a hit, but a landing. */
	private static final double DUMMY_TOUCH = 1.2;
	/** Whether the server was told that our scout looks straight down. */
	private boolean downSent;
	/** The flashlight mode the server was last told (every flight starts unlit). */
	private int lightSent = ModPayloads.DroneLightC2S.OFF;
	// GPS Rescue.
	private boolean rescuing;
	/** Started by a failsafe (control comes back when the link does and the pilot moves a stick), not the switch. */
	private boolean rescueByFailsafe;
	private double rescueThrottle;
	private int rescueTicks;
	private boolean jammed;
	/** Video from other drones on our channel bleeding into ours, 0..1. */
	private double interference;
	/** Another pilot who's on it too, or null; and for how many ticks that has been so. */
	private @Nullable DroneEntity disturber;
	private int disturbedTicks;
	/** Two games that notice each other on one channel: the newer drone changes its own at once, the other one waits this long (ticks) for that. */
	private static final int LET_THEM_CHANGE = 40;
	/** The OSD warns this close to the edge of the range (blocks), or as far from it as the drone flies in this time (s). */
	private static final double EDGE_BLOCKS = 16;
	private static final double EDGE_SECONDS = 2.5;
	/** Our link is a fiber, and there's none left, or somebody has cut it. */
	private boolean fiberOut;
	/** Server rules from 0.4.0 servers (null: none received, e.g. vanilla server). */
	private ModPayloads.@Nullable ServerRules2S2C rules2;
	/**
	 * Survival wear (server rule): R doesn't refill the pack or fit new props. Every drone entity keeps its charge and
	 * props between flights either way; in creative R gives a fresh pack and props.
	 */
	private boolean wearPersistent;
	/** The server's wear for the drone we're about to fly, when it arrived before the entity did. */
	private ModPayloads.@Nullable DroneWearS2C pendingWear;
	/** The server has told us this flight's battery charge and props. */
	private boolean wearStarted;
	/** When a shot last cracked a prop (System.nanoTime). */
	private long crackNanos = System.nanoTime() - 1_000_000_000L;
	/** Wear last sent to the server, and ticks since. */
	private float wearChargeSent = -1;
	private final float[] wearPropsSent = new float[4];
	private float wearVoltageSent;
	private int wearTicks;
	private double lastWorstProp = 1;
	/** Average current (A) over the last ~10 s, for the flight-time estimate. */
	private double averageCurrent;
	/** The flight since arming, summed up on the OSD once it's over. */
	private final FlightStats stats = new FlightStats();
	/** Video transmitter settings last sent to the server. */
	private int videoChannelSent = -2;
	private float videoAngleSent;
	private float videoFovSent;
	/** The drone state last sent to the server, and how many ticks it has stayed the same since. */
	private ModPayloads.@Nullable DroneStateC2S stateSent;
	private int stateUnchangedTicks;
	private final Vector3d frameStart = new Vector3d();

	public static FpvSession get() {
		return INSTANCE;
	}

	/**
	 * Looking through goggles: flying, watching someone else's video, or the second of static after a drone was
	 * destroyed. The vanilla HUD, hand and mouse look are off.
	 */
	public static boolean lookingThroughGoggles() {
		return INSTANCE.active() || VideoReceiver.get().watching() || LostVideo.showing();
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
		// A replay replays the recorded server's channel list, but there is no server to talk to.
		return !ReplayModCompat.inReplay() && ClientNet.canSend(ModPayloads.EnterFpvC2S.TYPE);
	}

	public void requestToggle() {
		vanishedNanos = 0; // whatever was the matter with the last flight: the server ends that when another one begins
		if (active || pendingDroneId >= 0) {
			requestExit();
		} else if (useFreecam()) {
			beginFreecam();
		} else {
			deploying = false;
			ClientNet.send(new ModPayloads.EnterFpvC2S(-1));
		}
	}

	public void requestQuickDeploy() {
		if (active || pendingDroneId >= 0) {
			return;
		}
		vanishedNanos = 0;
		if (useFreecam()) {
			beginFreecam();
		} else {
			deploying = true;
			ClientNet.send(new ModPayloads.QuickDeployC2S());
		}
	}

	/**
	 * Freecam if chosen, or as a fallback when the server doesn't have the mod. Never for a drone carrying a payload.
	 * Always in a Replay Mod replay, which has no server.
	 */
	private boolean useFreecam() {
		if (ReplayModCompat.inReplay()) {
			return true;
		}
		if (serverHasMod() && radioLinkedToArmed()) {
			return false; // warheads and droppers only exist on the real entity
		}
		if (ClientConfig.get().droneType == ClientConfig.DroneType.FREECAM) {
			return true;
		}
		if (!serverHasMod()) {
			overlay("message.blockflight.freecam_fallback");
			return true;
		}
		return false;
	}

	/** Whether the radio we'd fly with is linked to a drone that carries a payload and is here. (A radio may remember one that's long gone, or far away.) */
	private static boolean radioLinkedToArmed() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return false;
		ItemStack radio = RadioItem.activeRadio(mc.player);
		UUID linked = radio != null ? ItemData.get(radio, ModComponents.LINKED_DRONE) : null;
		if (linked == null) return false;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof DroneEntity d && linked.equals(d.getUUID())) return d.hasPayload();
		}
		return false;
	}

	public void requestExit() {
		if (active()) {
			sendWear(true);
		}
		if (kind == Kind.ENTITY && ClientNet.canSend(ModPayloads.ExitFpvC2S.TYPE)) {
			ClientNet.send(new ModPayloads.ExitFpvC2S());
		}
		stop();
	}

	/** Server rules arrive on join when the server has the mod, and again when they change. */
	public void onServerRules(ModPayloads.ServerRulesS2C rules) {
		serverAllowsFreecam = rules.allowFreecam();
		if (!rules.allowFreecam() && active && kind == Kind.FREECAM && !ReplayModCompat.inReplay()) {
			stop();
			overlay("message.blockflight.freecam_disabled");
		}
	}

	/** The server asks whether our Freecam is off. */
	public void onFreecamCheck(ModPayloads.FreecamCheckS2C p) {
		freecamQuestion = p.question();
		answerFreecamCheck(p.question());
	}

	private void answerFreecamCheck(long question) {
		freecamAnswer = freecamOff();
		ClientNet.send(new ModPayloads.FreecamAnswerC2S(question, freecamAnswer));
	}

	/** Freecam is off: there's none in the air, and none can be started, because the server doesn't allow it or because "Fly as" is the drone entity. */
	private boolean freecamOff() {
		return !(active && kind == Kind.FREECAM)
			&& (Boolean.FALSE.equals(serverAllowsFreecam) || ClientConfig.get().droneType != ClientConfig.DroneType.FREECAM);
	}

	public void onServerRules2(ModPayloads.ServerRules2S2C rules) {
		rules2 = rules;
	}

	/** The 0.4.0 server rules, or null if the server didn't send any. */
	public ModPayloads.@Nullable ServerRules2S2C rules2() {
		return rules2;
	}

	/**
	 * The server's battery charge and prop health for the drone we just started flying: they carry over. After that, it tells
	 * us when a shot has hit a prop.
	 */
	public void onWear(ModPayloads.DroneWearS2C p) {
		if (!active() && pendingDroneId >= 0 && pendingDroneId == p.droneId()) {
			pendingWear = p; // the entity isn't here yet: applied once we take over
			return;
		}
		if (!active() || kind != Kind.ENTITY || drone.getId() != p.droneId()) {
			return;
		}
		if (wearStarted) {
			shotProps(p.props());
		} else {
			wearStarted = true;
			Battery.setCharge(state, p.charge());
			for (int i = 0; i < 4 && i < p.props().length; i++) {
				state.propHealth[i] = Math.max(0, Math.min(1, p.props()[i]));
			}
			lastWorstProp = state.worstPropHealth();
			prev.copyFrom(state);
			wearChargeSent = p.charge();
			System.arraycopy(p.props(), 0, wearPropsSent, 0, 4);
		}
	}

	/** A shot hit a prop: takes over the ones that are worse than we have them (ours may have hit something since). */
	private void shotProps(float[] props) {
		boolean worse = false;
		for (int i = 0; i < 4 && i < props.length; i++) {
			if (props[i] < state.propHealth[i] - 0.001) {
				state.propHealth[i] = Math.max(0, props[i]);
				worse = true;
			}
		}
		if (worse) {
			long now = System.nanoTime();
			if (now - crackNanos > 50_000_000L) { // once for a shot that hurts twice
				DroneSounds.playLocal(SoundEvents.ITEM_BREAK.value(), state.pos, 0.7F, 1.9F);
				crackNanos = now;
			}
			lastWorstProp = state.worstPropHealth();
		}
	}

	public void onDisconnect() {
		stop();
		serverAllowsFreecam = null;
		freecamQuestion = null;
		rules2 = null;
		SignalBlocks.resetRules();
		Conditions.reset();
	}

	/** Starts flying a client-only camera rig: nothing exists on the server. */
	private void beginFreecam() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		boolean replay = ReplayModCompat.inReplay();
		// The recorded server's rule doesn't apply to watching its recording.
		if (!replay && Boolean.FALSE.equals(serverAllowsFreecam)) {
			overlay("message.blockflight.freecam_disabled");
			return;
		}
		//? if >=1.21.11 {
		DroneEntity rig = ModEntities.DRONE.create(mc.level, EntitySpawnReason.LOAD);
		//?} else {
		/*DroneEntity rig = ModEntities.DRONE.create(mc.level);
		*///?}
		if (rig == null) return;
		rig.setId(nextLocalId--);
		Vec3 look = mc.player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
		Vec3 start = mc.player.getEyePosition().add(flat.scale(0.6));
		rig.setPos(start.x, start.y - DroneEntity.CENTER_OFFSET, start.z);
		rig.setInitialYaw(mc.player.getYRot());
		//? if >=1.20.2 {
		mc.level.addEntity(rig);
		//?} else {
		/*mc.level.putNonPlayerEntity(rig.getId(), rig);
		*///?}
		home.set(start.x, start.y, start.z);
		homeYaw = mc.player.getYRot();
		serverRange = FREECAM_RANGE;
		replayPilotEye = replay ? mc.player.getEyePosition() : null;
		replayPilotYRot = mc.player.getYRot();
		replayPilotXRot = mc.player.getXRot();
		takeControl(rig, Kind.FREECAM);
	}

	/** Server accepted: wait until the drone entity exists on our side, then take over. */
	public void onSessionStart(ModPayloads.SessionStartS2C p) {
		pendingDroneId = p.droneId();
		pendingTicks = 0;
		kind = Kind.ENTITY; // so that giving up while waiting for the entity tells the server
		home.set(p.homeX(), p.homeY(), p.homeZ());
		homeYaw = p.homeYaw();
		serverRange = p.maxRange();
		tryBegin();
	}

	/**
	 * Flying or about to, or it has just ended because the drone was gone from the world. The server removes a destroyed drone first and
	 * says what happened after that, which can take it a moment (a blast to work out) or arrive a frame later.
	 */
	private boolean flyingOrJustLost() {
		return active || pendingDroneId >= 0 || vanishedNanos != 0 && System.nanoTime() - vanishedNanos < REASON_NANOS;
	}

	/** The server destroyed the drone we fly: static for a second (the session ends right after). */
	public void onVideoLost() {
		DroneEntity gone = active() ? drone : vanished;
		if (flyingOrJustLost() && gone != null) {
			ExtraViews.droneLost(gone);
		}
		if (flyingOrJustLost() && !lineOfSight()) {
			LostVideo.start();
		}
	}

	public void onSessionEnd(ModPayloads.SessionEndS2C p) {
		boolean wasFlying = flyingOrJustLost();
		stop();
		if (wasFlying && !p.reason().isEmpty()) {
			overlay(p.reason());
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
		LostVideo.clear();
		ExtraViews.flightStarted();

		// Exactly where the server has it (for Freecam: where we just put the rig). Our copy of the entity is rounded, and
		// after a quick deploy that recalled the drone it's still where it was before.
		state.resetAt(home.x, home.y, home.z, homeYaw);
		if (!deploying) {
			Quaternionfc q = d.syncedRotation();
			state.rot.set(q.x(), q.y(), q.z(), q.w()).normalize();
			Vec3 v = d.getDeltaMovement();
			state.vel.set(v.x * 20, v.y * 20, v.z * 20);
		}
		deploying = false;
		state.armed = false;
		unstick();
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
		Bindings.clearToggle(Action.ARM_PAYLOAD);
		payloadArmed = false;
		payloadArmedSent = false;
		payloadNeedsCycle = Bindings.isOn(Action.ARM_PAYLOAD);
		detonationSent = false;
		dummyHit = null;
		dummyHitNanos = 0;
		downSent = false;
		ScoutFinds.clear();
		lightSent = ModPayloads.DroneLightC2S.OFF;
		stateSent = null;
		stopRescue();
		jammed = false;
		fiberOut = false;
		interference = 0;
		disturber = null;
		disturbedTicks = 0;
		videoChannelSent = -2;
		// A fresh pack and new props until the server's values arrive (onWear): a drone entity keeps its wear.
		wearStarted = false;
		wearPersistent = k == Kind.ENTITY && rules2 != null && rules2.persistentWear() && mc.player != null
			&& !mc.player.isCreative() && !mc.player.isSpectator();
		Battery.refill(state);
		state.repairProps();
		lastWorstProp = 1;
		averageCurrent = 0;
		stats.start(0);
		wearChargeSent = 1;
		java.util.Arrays.fill(wearPropsSent, 1F);
		wearVoltageSent = 0;
		wearTicks = 0;
		prev.copyFrom(state);
		ModPayloads.DroneWearS2C wear = pendingWear;
		pendingWear = null;
		if (wear != null) {
			onWear(wear);
		}
		if (k == Kind.FREECAM && ClientConfig.get().vision == ClientConfig.Vision.DRONE_LIGHT) {
			overlay("message.blockflight.light_needs_server");
		} else if (ClientConfig.get().vision == ClientConfig.Vision.FULL_BRIGHT && !Conditions.fullBright(k)) {
			overlay("message.blockflight.no_full_bright");
		}
		// Read the sticks now so arming checks never see stale values from a previous flight.
		JoystickManager.get().poll();
		if (JoystickManager.get().onKeyboard()) {
			Bindings.clearToggle(Action.ANGLE_MODE); // every flight starts in angle mode, where the mouse flies
		}
		readSticks();
		mc.setCameraEntity(d);
	}

	private void stop() {
		Minecraft mc = Minecraft.getInstance();
		boolean was = active;
		DroneEntity old = drone;
		active = false;
		pendingDroneId = -1;
		vanishedNanos = 0;
		vanished = null;
		deploying = false;
		pendingWear = null;
		drone = null;
		if (kind == Kind.FREECAM && old != null && mc.level != null && old.getId() < 0) {
			mc.level.removeEntity(old.getId(), Entity.RemovalReason.DISCARDED);
		}
		state.armed = false;
		input.set(0, 0, 0, 0);
		input.turtle = false;
		sticks.set(0, 0, 0, 0);
		sticks.turtle = false;
		stopRescue();
		Bindings.clearToggle(Action.ARM);
		payloadArmed = false;
		payloadArmedSent = false;
		payloadNeedsCycle = false;
		detonationSent = false;
		lightSent = ModPayloads.DroneLightC2S.OFF;
		stateSent = null;
		Bindings.clearToggle(Action.ARM_PAYLOAD);
		if (was && mc.player != null) {
			mc.setCameraEntity(mc.player);
			Vec3 eye = replayPilotEye;
			if (eye != null && ReplayModCompat.inReplay()) {
				// Replay Mod's camera followed the drone: back to where the flight started, like returning to your body.
				//? if >=1.21.11 {
				mc.player.snapTo(eye.x, eye.y - mc.player.getEyeHeight(), eye.z, replayPilotYRot, replayPilotXRot);
				//?} else {
				/*mc.player.moveTo(eye.x, eye.y - mc.player.getEyeHeight(), eye.z, replayPilotYRot, replayPilotXRot);
				*///?}
				mc.player.setYHeadRot(replayPilotYRot);
			}
		}
		replayPilotEye = null;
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
			DroneEntity gone = drone;
			stop();
			vanishedNanos = System.nanoTime();
			vanished = gone;
			ExtraViews.droneLost(gone);
			return;
		}
		long now = System.nanoTime();
		if (detonationSent) {
			// Frozen where the payload went off until the server ends the session.
			lastFrameNanos = now;
			syncEntity();
			return;
		}
		if (mc.isPaused() || lastFrameNanos == 0) {
			lastFrameNanos = now;
			syncEntity();
			return;
		}
		double frameDt = Math.min(0.1, (now - lastFrameNanos) / 1e9);
		lastFrameNanos = now;

		readSticks();
		DroneProfile profile = flightProfile();
		if (profile.hitboxSize != unstuckHitbox) {
			unstick(); // the collision size was edited mid-flight: a bigger box must not start inside the ground
		}
		boolean ghost = isGhost();
		Collider collider = ghost ? Collider.NONE : new LevelCollider(mc.level, kind == Kind.ENTITY);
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
		Vec3 pilot = wall ? pilotEye(1) : null;
		double wallRadius = wall ? SignalModel.rangeFor(serverRange) - 1.5 : 0;
		frameStart.set(state.pos);
		boolean byMouse = mouseFlies();
		boolean dummy = hasDummy();
		while (accumulator >= DronePhysics.DT && steps < 50) {
			prev.copyFrom(state);
			if (rescuing) {
				rescue.control(state, profile, input, DronePhysics.DT);
			} else if (byMouse) {
				input.yaw = mouse.yawStick(state, profile);
			}
			DronePhysics.Event ev = physics.step(state, input, profile, collider);
			if (payloadArmed && ImpactFuse.triggers(state.impactVelocity, state.rot, profile.cameraAngle)
				&& detonate(state.pos.x, state.pos.y, state.pos.z)) {
				break;
			}
			if (dummy && state.impactVelocity.length() > DUMMY_TOUCH) {
				dummyHit(ImpactFuse.judge(state.impactVelocity, state.rot, profile.cameraAngle));
			}
			handleEvent(ev);
			if (wall) {
				keepInsideRange(pilot, wallRadius);
			}
			accumulator -= DronePhysics.DT;
			steps++;
		}
		if (detonationSent) {
			syncEntity();
			return;
		}
		if (payloadArmed || dummy) {
			checkEntityHit(mc, profile);
		}
		tellDummyHit();
		if (steps == 50) accumulator = 0;
		alpha = accumulator / DronePhysics.DT;
		if (state.armed) armedSeconds += frameDt;
		propAngle = (float) ((propAngle + state.motor * 2.4 * 20 * frameDt) % (Math.PI * 2));
		afterSteps(profile, frameDt);
		if (state.pos.y < mc.level.getMinY() - 32) {
			reset(); // fell out of the world
		}
		syncEntity();
	}

	/**
	 * Kamikaze: did the drone fly nose-first into an entity this frame? The drone still passes through entities
	 * (only blocks are solid to it), so sweep its box from where the frame started to where it is now.
	 */
	private void checkEntityHit(Minecraft mc, DroneProfile profile) {
		Vector3d half = TiltBox.half(state.rot, profile, new Vector3d());
		Vec3 from = new Vec3(frameStart.x, frameStart.y, frameStart.z);
		Vec3 to = new Vec3(state.pos.x, state.pos.y, state.pos.z);
		AABB area = new AABB(from, from).inflate(half.x, half.y, half.z)
			.expandTowards(to.subtract(from)).inflate(0.05);
		Entity target = null;
		Vec3 hitAt = null;
		double best = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntities(drone, area, e -> e != mc.player && e.isPickable() && !e.isSpectator() && !(e instanceof FiberEntity))) {
			AABB box = e.getBoundingBox().inflate(half.x, half.y, half.z);
			Vec3 hit = box.contains(from) ? from : box.clip(from, to).orElse(null);
			if (hit != null && hit.distanceToSqr(from) < best) {
				best = hit.distanceToSqr(from);
				target = e;
				hitAt = hit;
			}
		}
		if (target == null) {
			return;
		}
		Vec3 ev = target.getDeltaMovement();
		Vector3d closing = new Vector3d(state.vel).sub(ev.x * 20, ev.y * 20, ev.z * 20);
		if (hasDummy()) {
			dummyHit(ImpactFuse.judge(closing, state.rot, profile.cameraAngle));
		} else if (ImpactFuse.triggers(closing, state.rot, profile.cameraAngle)) {
			detonate(hitAt.x, hitAt.y, hitAt.z);
		}
	}

	/** The drone with the dummy has hit something. */
	private void dummyHit(ImpactFuse.Verdict verdict) {
		long now = System.nanoTime();
		if (dummyToldNanos != 0 && now - dummyToldNanos < DUMMY_REST_NANOS) {
			dummyToldNanos = now; // still the same crash, or still in the same target
			return;
		}
		if (dummyHit == null) dummyHitNanos = now;
		if (dummyHit == null || verdict.ordinal() < dummyHit.ordinal()) dummyHit = verdict;
	}

	/** Says what a real warhead would have made of it. */
	private void tellDummyHit() {
		ImpactFuse.Verdict verdict = dummyHit;
		if (verdict == null || System.nanoTime() - dummyHitNanos < DUMMY_HIT_NANOS) return;
		dummyHit = null;
		dummyToldNanos = System.nanoTime();
		boolean good = verdict == ImpactFuse.Verdict.GOES_OFF;
		overlay(good ? "message.blockflight.dummy.hit" : verdict == ImpactFuse.Verdict.TOO_SLOW ? "message.blockflight.dummy.slow" : "message.blockflight.dummy.nose");
		DroneSounds.playLocal(good ? SoundEvents.NOTE_BLOCK_PLING.value() : SoundEvents.NOTE_BLOCK_BASS.value(), state.pos, 1, good ? 1.4F : 0.8F);
	}

	/** Asks the server to set off the payload here; the drone freezes until the session ends. Returns whether it was sent. */
	private boolean detonate(double x, double y, double z) {
		if (detonationSent || kind != Kind.ENTITY || drone == null || !ClientNet.canSend(ModPayloads.DetonateC2S.TYPE)) {
			return false;
		}
		detonationSent = true;
		detonationTicks = 0;
		ExtraViews.droneLost(drone);
		if (!lineOfSight()) {
			LostVideo.start(); // the camera went up with it
		}
		payloadArmed = false;
		state.armed = false;
		state.pos.set(x, y, z);
		state.vel.zero();
		state.omega.zero();
		state.motor = 0;
		prev.copyFrom(state);
		accumulator = 0;
		alpha = 0;
		ClientNet.send(new ModPayloads.DetonateC2S(drone.getId(), x, y, z));
		return true;
	}

	/** Payload switch: arms when switched on (after a cycle if it was already on), safe when off. Frozen while jammed. */
	private void updatePayload() {
		if (jammed) {
			return; // the link is cut: the payload stays as it was until the switch can reach it again
		}
		boolean on = Bindings.isOn(Action.ARM_PAYLOAD);
		if (!on) {
			payloadNeedsCycle = false;
			if (payloadArmed) {
				payloadArmed = false;
				DroneSounds.playLocal(SoundEvents.TRIPWIRE_CLICK_OFF, state.pos, 0.8F, 1.2F);
			}
		} else if (!payloadArmed && !payloadNeedsCycle) {
			payloadArmed = true;
			DroneSounds.playLocal(SoundEvents.TRIPWIRE_CLICK_ON, state.pos, 0.8F, 1.6F);
		}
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
			sticks.set(0, 0, 0, 0);
		} else {
			float[] axes = js.axes();
			sticks.set(cp.read(Channel.ROLL, axes), cp.read(Channel.PITCH, axes), cp.read(Channel.YAW, axes), cp.read(Channel.THROTTLE, axes));
			// With keyboard and mouse the key means the opposite: angle mode, until it switches to acro. So it starts anew when a radio takes over from them, or they from a radio.
			if (js.onKeyboard() != keyboardSticks) {
				keyboardSticks = !keyboardSticks;
				Bindings.clearToggle(Action.ANGLE_MODE);
			}
			boolean angle = Bindings.isOn(Action.ANGLE_MODE) != keyboardSticks;
			sticks.mode = angle ? FlightMode.ANGLE : Bindings.isOn(Action.HORIZON_MODE) ? FlightMode.HORIZON : FlightMode.ACRO;
			sticks.turtle = state.armed && Bindings.isOn(Action.TURTLE);
		}
		if (mouseFlies()) {
			if (Minecraft.getInstance().options.keyPickItem.isDown()) mouse.level(); // the mouse wheel
			mouse.sticks(sticks, state, flightProfile());
		} else {
			mouse.letGo(state);
		}
		if (!rescuing) {
			input.set(sticks.roll, sticks.pitch, sticks.yaw, sticks.throttle);
			input.mode = sticks.mode;
			input.turtle = sticks.turtle;
		}
	}

	/** The pilot has keyboard and mouse instead of a radio, and angle mode is on. */
	public boolean withMouse() {
		return active() && sticks.mode == FlightMode.ANGLE && JoystickManager.get().onKeyboard();
	}

	/** The mouse moves the drone right now: not before it's armed, so that it takes off level, and not while GPS Rescue or turtle mode have the sticks. */
	private boolean mouseFlies() {
		return withMouse() && state.armed && !rescuing && !sticks.turtle;
	}

	/** The mouse was moved with the goggles on, by this many of its steps to the right and towards the pilot. Their head stays still. */
	public void mouseMoved(double right, double back) {
		if (!mouseFlies()) return;
		ClientConfig cfg = ClientConfig.get();
		// By as many degrees as it would turn the player's view (MouseHandler.turnPlayer and Entity.turn).
		double sensitivity = Minecraft.getInstance().options.sensitivity().get() * 0.6 + 0.2;
		double degrees = sensitivity * sensitivity * sensitivity * 8 * 0.15 * cfg.mouseSensitivity;
		mouse.move(state, right * degrees, (cfg.mouseInverted ? back : -back) * degrees, ProfileStore.active().maxAngle);
	}

	/** After the physics steps of a frame: battery cut-off, prop damage, rescue touchdown, flight-time average. */
	private void afterSteps(DroneProfile profile, double frameDt) {
		if (state.armed && profile.batteryEnabled && state.batteryEmpty) {
			disarm(true); // the pack is spent
		}
		double worst = state.worstPropHealth();
		if (worst < lastWorstProp - 0.05) {
			DroneSounds.playLocal(SoundEvents.ITEM_BREAK.value(), state.pos, 0.7F, 1.9F);
		}
		lastWorstProp = worst;
		if (rescuing && rescue.phase() == GpsRescue.Phase.LANDED) {
			disarm(true);
			overlay("message.blockflight.rescue_landed");
		}
		if (state.armed) {
			averageCurrent += (state.batteryCurrent - averageCurrent) * Math.min(1, frameDt / 10.0);
			stats.fly(frameDt, state.vel.length(), state.pos.y - home.y, Math.hypot(state.pos.x - home.x, state.pos.z - home.z));
			if (profile.batteryEnabled) {
				stats.pack(state.batteryCurrent, state.batteryVoltage, state.batteryDrawnMah, profile.batteryCells);
			}
		}
	}

	private void handleEvent(DronePhysics.Event ev) {
		if (ev == DronePhysics.Event.NONE) return;
		if (ev == DronePhysics.Event.CRASH) {
			crashed = true;
			DroneSounds.playLocal(SoundEvents.ITEM_BREAK.value(), state.pos, 0.8F, 1.3F);
		} else if (ev == DronePhysics.Event.BATTERY_EMPTY) {
			DroneSounds.playLocal(SoundEvents.BEACON_DEACTIVATE, state.pos, 0.8F, 1.6F);
		} else if (ev == DronePhysics.Event.TANGLED) {
			DroneSounds.playLocal(SoundEvents.WOOL_BREAK, state.pos, 1.0F, 0.8F);
		} else if (ev == DronePhysics.Event.WATER) {
			wentInWater = true;
			DroneSounds.playLocal(SoundEvents.GENERIC_EXTINGUISH_FIRE, state.pos, 0.6F, 1.6F);
		}
		disarm(true);
	}

	/**
	 * What we fly with. A drone entity: its frame's hardware (weight, motors, size, pack) plus what it carries, with the
	 * pilot's rates, throttle and camera from the active profile. Freecam: the whole active profile.
	 */
	public DroneProfile flightProfile() {
		DroneProfile base = ProfileStore.active();
		if (kind != Kind.ENTITY || drone == null) {
			return base;
		}
		DroneProfile p = base.withHardware(drone.frame().hardware());
		double payload = drone.payloadGrams();
		p = payload > 0 ? p.withPayload(payload) : p;
		p.vtxExtraWatts = drone.effectiveVtx().extraWatts;
		return p;
	}

	/** The video transmitter we fly with: the drone's (the frame's own or a fitted one); a Freecam rig has a 400 mW. */
	public Vtx vtx() {
		return kind == Kind.ENTITY && drone != null ? drone.effectiveVtx() : Vtx.MW400;
	}

	/** The drone we fly has a fiber spool instead of a video transmitter. */
	public boolean onFiber() {
		return kind == Kind.ENTITY && drone != null && drone.onFiber();
	}

	private boolean isGhost() {
		return kind == Kind.FREECAM && ClientConfig.get().freecamGhost;
	}

	/**
	 * Moves the drone out of any block its box starts inside. It can be a little inside the ground (a freshly placed 10", or a
	 * bigger box than the one it last rested with), and vanilla collision ignores blocks a box already overlaps, so the
	 * drone would sink straight through them.
	 */
	private void unstick() {
		DroneProfile p = flightProfile();
		unstuckHitbox = p.hitboxSize;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && !isGhost()) {
			LevelCollider collider = new LevelCollider(mc.level, kind == Kind.ENTITY);
			Vector3d half = TiltBox.half(state.rot, p, new Vector3d());
			collider.depenetrate(state.pos, half);
			state.tangled = collider.holds(state.pos, half); // it may hang in a net from the flight before
		}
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
		Long question = freecamQuestion;
		if (question != null && freecamOff() != freecamAnswer) answerFreecamCheck(question);
		if (Bindings.fired(Action.TOGGLE_GOGGLES)) {
			if (VideoReceiver.get().watching()) {
				VideoReceiver.get().stop(); // goggles off
			} else {
				requestToggle();
			}
		}
		if (Bindings.fired(Action.QUICK_DEPLOY) && !VideoReceiver.get().watching()) requestQuickDeploy();
		if (Bindings.fired(Action.WATCH) && !active() && pendingDroneId < 0) VideoReceiver.get().toggle();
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
				overlay("message.blockflight.drone_lost");
			}
		}
		if (vanishedNanos != 0 && System.nanoTime() - vanishedNanos >= SILENCE_NANOS) {
			// The drone is still there, then: let go of it, or it would hang in the air for good.
			boolean tell = kind == Kind.ENTITY && !active() && pendingDroneId < 0;
			vanishedNanos = 0;
			vanished = null;
			if (tell) {
				requestExit();
				overlay("message.blockflight.drone_lost");
			}
		}
		if (!active()) {
			return;
		}
		if (replayPilotEye != null && mc.getCameraEntity() != drone) {
			// Replay Mod took the camera (camera path, a click on an entity): the flight is over.
			stop();
			return;
		}
		if (detonationSent) {
			// Waiting for the server to end the session; the goggles come off when the static is over anyway.
			if (++detonationTicks > PENDING_TIMEOUT_TICKS || (detonationTicks > DETONATION_TICKS && !LostVideo.showing())) {
				requestExit();
			}
			return;
		}

		JoystickManager js = JoystickManager.get();
		boolean radioOk = js.isConnected();
		rxLoss = !radioOk;

		ClientConfig cfg = ClientConfig.get();
		boolean failsafeAtEdge = cfg.rangeEdge == ClientConfig.RangeEdge.FAILSAFE;
		Vec3 eye = pilotEye(1);
		Vec3 dronePos = new Vec3(state.pos.x, state.pos.y, state.pos.z);
		double jam = kind == Kind.ENTITY ? drone.jam() : 0;
		boolean broken = onFiber() && (drone.fiberLeft() <= 0 || drone.fiberCut());
		if (broken && !fiberOut) overlay(drone.fiberCut() ? "message.blockflight.fiber_cut" : "message.blockflight.fiber_out");
		fiberOut = broken;
		if (kind == Kind.ENTITY && !onFiber()) {
			avoidOthers(mc, eye, dronePos, cfg);
			interference = VideoReceiver.interference(mc, eye, dronePos, drone, cfg.videoChannel);
		} else {
			disturber = null;
			interference = 0;
		}
		Vec3 mast = kind == Kind.ENTITY ? LinkedMast.antenna(mc, eye) : null;
		signal.update(mc.level, eye, mast, dronePos, serverRange, Conditions.blocksWeakenSignal(kind), Conditions.signalLoss(kind), failsafeAtEdge, broken,
			jam, interference, vtx());
		jammed = signal.jammed();
		failsafe = (failsafeAtEdge && signal.lost()) || jammed || broken;
		updateWind(mc);

		updateArming(radioOk);
		updateRescue(radioOk);
		boolean drop = false;
		if (hasPayload()) {
			updatePayload();
			// Jammed: the button's command never reaches the drone; only the impact fuse can set it off.
			if (isKamikaze() && Bindings.fired(Action.DETONATE) && payloadArmed && !jammed) {
				detonate(state.pos.x, state.pos.y, state.pos.z);
				return;
			}
			drop = hasDropper() && Bindings.fired(Action.DROP) && payloadArmed && !jammed && drone.bombCount() > 0
				&& ClientNet.canSend(ModPayloads.DropC2S.TYPE);
		}

		if (Bindings.fired(Action.RESET)) {
			reset();
		}
		if (Bindings.isOn(Action.BEEPER) && --beepCooldown <= 0) {
			if (kind == Kind.ENTITY && ClientNet.canSend(ModPayloads.BeepC2S.TYPE)) {
				ClientNet.send(new ModPayloads.BeepC2S());
			} else {
				DroneSounds.playLocal(SoundEvents.NOTE_BLOCK_BIT.value(), state.pos, 1.0F, 1.9F);
			}
			beepCooldown = 10;
		}
		if (cfg.exitWhenHurt && lastHealth >= 0 && mc.player.getHealth() < lastHealth) {
			requestExit();
			return;
		}
		lastHealth = mc.player.getHealth();

		if (kind != Kind.ENTITY || !ClientNet.canSend(ModPayloads.DroneStateC2S.TYPE)) {
			return; // freecam: nothing to tell the server
		}
		sendWear(false);
		sendVideo(cfg);
		if (hasPayload() && payloadArmed != payloadArmedSent && ClientNet.canSend(ModPayloads.ArmPayloadC2S.TYPE)) {
			// So the server can set the payload off if the drone gets shot down.
			ClientNet.send(new ModPayloads.ArmPayloadC2S(drone.getId(), payloadArmed));
			payloadArmedSent = payloadArmed;
		}
		int light = cfg.vision != ClientConfig.Vision.DRONE_LIGHT ? ModPayloads.DroneLightC2S.OFF
			: cameraDown() ? ModPayloads.DroneLightC2S.DOWN : ModPayloads.DroneLightC2S.AHEAD;
		if (light != lightSent && ClientNet.canSend(ModPayloads.DroneLightC2S.TYPE)) {
			ClientNet.send(new ModPayloads.DroneLightC2S(drone.getId(), light));
			lightSent = light;
		}
		if (isScout() && cameraDown() != downSent && ClientNet.canSend(ModPayloads.CameraDownC2S.TYPE)) {
			downSent = cameraDown();
			ClientNet.send(new ModPayloads.CameraDownC2S(drone.getId(), downSent));
		}
		ModPayloads.DroneStateC2S msg = new ModPayloads.DroneStateC2S(
			drone.getId(), state.pos.x, state.pos.y, state.pos.z,
			(float) state.vel.x, (float) state.vel.y, (float) state.vel.z,
			(float) state.rot.x, (float) state.rot.y, (float) state.rot.z, (float) state.rot.w,
			(float) state.motor, state.armed
		);
		// Parked: nothing new for the server.
		if (!msg.equals(stateSent) || ++stateUnchangedTicks >= STATE_KEEPALIVE_TICKS) {
			ClientNet.send(msg);
			stateSent = msg;
			stateUnchangedTicks = 0;
		}
		if (drop) {
			// After the state, so the warhead falls from where the drone is now, not from where it was a tick ago.
			ClientNet.send(new ModPayloads.DropC2S(drone.getId()));
		}
	}

	/** Two drones on one video channel spoil each other's picture: ours goes to another one. */
	private void avoidOthers(Minecraft mc, Vec3 eye, Vec3 dronePos, ClientConfig cfg) {
		disturber = VideoReceiver.disturber(mc, eye, drone, cfg.videoChannel);
		if (disturber == null) {
			disturbedTicks = 0;
			return;
		}
		disturbedTicks++;
		if (!cfg.freeChannel || disturbedTicks < 2 || drone.getId() < disturber.getId() && disturbedTicks < LET_THEM_CHANGE) {
			return;
		}
		int better = VideoReceiver.betterChannel(mc, eye, dronePos, drone, cfg.videoChannel);
		if (better >= 0) {
			overlay(Component.translatable("message.blockflight.channel_changed", DroneEntity.channelName(cfg.videoChannel), disturber.pilotName(),
				DroneEntity.channelName(better)));
			cfg.videoChannel = better;
			ClientConfig.save();
			disturber = VideoReceiver.disturber(mc, eye, drone, better);
			disturbedTicks = 0;
		}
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
			if (jammed) {
				disarm(true); // a jammer forces a disarm, GPS Rescue or not
				return;
			}
			boolean linkDown = !radioOk || failsafe;
			if (rescuing) {
				// The pilot can still disarm, if the radio is there to do it with.
				if (radioOk && !armSwitch) {
					disarm(false);
				}
			} else if (linkDown) {
				if (rescueAllowed() && ClientConfig.get().failsafe == ClientConfig.FailsafeProcedure.GPS_RESCUE) {
					startRescue(true);
				} else {
					disarm(true);
				}
			} else if (!armSwitch) {
				disarm(false);
			}
			return;
		}
		if (rising) {
			Warning blocker = armingBlocker(radioOk);
			if (blocker == null) {
				state.armed = true;
				armedSeconds = 0;
				stats.start(state.batteryDrawnMah);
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
		if (state.tangled) return Warning.TANGLED;
		if (kind == Kind.ENTITY && !drone.hasBattery()) return Warning.NO_BATTERY;
		if (flightProfile().batteryEnabled && state.batteryEmpty) return Warning.BATTERY_EMPTY;
		if (needSwitchCycle) return Warning.ARM_SWITCH;
		if (sticks.throttle > 0.05) return Warning.THROTTLE;
		return null;
	}

	/** What the pilot should know in flight too: the range, the battery, the props and who else is on the video channel. */
	private @Nullable Warning flightWarning() {
		DroneProfile p = flightProfile();
		if (p.batteryEnabled && state.batteryEmpty) return Warning.BATTERY_EMPTY;
		if (state.armed && nearTheEdge()) return Warning.RANGE_LIMIT;
		if (p.batteryEnabled) {
			if (state.batteryCharge < Battery.CRITICAL_CHARGE) return Warning.LAND_NOW;
			if (state.batteryCharge * 100 < p.lowBatteryPercent) return Warning.LOW_BATTERY;
		}
		if (p.propDamage && state.worstPropHealth() < 0.5) return Warning.PROP_DAMAGE;
		if (disturber != null && interference > 0.05) return Warning.CHANNEL;
		return null;
	}

	/** The link is about to end, without the picture getting any worse before that if it's a fiber's: the range is used up. */
	private boolean nearTheEdge() {
		if (ClientConfig.get().rangeEdge != ClientConfig.RangeEdge.FAILSAFE) return false;
		Vec3 pilot = pilotEye(1);
		double dx = state.pos.x - pilot.x;
		double dz = state.pos.z - pilot.z;
		double d = Math.sqrt(dx * dx + dz * dz);
		double away = d < 1 ? 0 : (state.vel.x * dx + state.vel.z * dz) / d;
		return d + Math.max(EDGE_BLOCKS, away * EDGE_SECONDS) > SignalModel.rangeFor(serverRange);
	}

	private void disarm(boolean requireCycle) {
		state.armed = false;
		if (requireCycle) needSwitchCycle = true;
		stopRescue();
	}

	// ------------------------------------------------------------------ GPS Rescue

	/** The server (if it has the mod) allows GPS Rescue. */
	private boolean rescueAllowed() {
		return rules2 == null || rules2.allowGpsRescue();
	}

	private void startRescue(boolean byFailsafe) {
		ClientConfig cfg = ClientConfig.get();
		rescue.speed = cfg.rescueSpeed;
		rescue.descentSpeed = cfg.rescueDescentSpeed;
		rescue.start(state, home, home.y + cfg.rescueAltitude);
		rescue.raiseAltitude(terrainAltitude());
		rescuing = true;
		rescueByFailsafe = byFailsafe;
		rescueThrottle = sticks.throttle;
		rescueTicks = 0;
	}

	private void stopRescue() {
		if (rescuing) {
			rescuing = false;
			input.set(sticks.roll, sticks.pitch, sticks.yaw, sticks.throttle);
			input.mode = sticks.mode;
			input.turtle = sticks.turtle;
		}
	}

	/** GPS Rescue switch, terrain updates, and handing control back after a failsafe. */
	private void updateRescue(boolean radioOk) {
		boolean rescueSwitch = Bindings.isOn(Action.GPS_RESCUE);
		if (!rescuing) {
			if (state.armed && rescueSwitch && rescueAllowed()) {
				startRescue(false);
			}
			return;
		}
		if (!rescueByFailsafe && !rescueSwitch) {
			stopRescue();
			return;
		}
		if (rescueByFailsafe && radioOk && !failsafe && rescueSwitch) {
			rescueByFailsafe = false; // the pilot now holds it with the switch
		}
		if (rescueByFailsafe && radioOk && !failsafe) {
			boolean moved = Math.abs(sticks.roll) > 0.3 || Math.abs(sticks.pitch) > 0.3 || Math.abs(sticks.yaw) > 0.3
				|| Math.abs(sticks.throttle - rescueThrottle) > 0.3;
			if (moved) {
				stopRescue();
				return;
			}
		}
		if (++rescueTicks % 20 == 0) {
			rescue.raiseAltitude(terrainAltitude());
		}
	}

	/** Highest ground between the drone and home (loaded chunks), plus a margin: the least GPS Rescue flies at. */
	private double terrainAltitude() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return home.y;
		int top = mc.level.getMinY();
		int samples = 16;
		for (int i = 0; i <= samples; i++) {
			double t = i / (double) samples;
			int x = (int) Math.floor(state.pos.x + (home.x - state.pos.x) * t);
			int z = (int) Math.floor(state.pos.z + (home.z - state.pos.z) * t);
			top = Math.max(top, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
		}
		return top + 8;
	}

	// ------------------------------------------------------------------ wind

	private void updateWind(Minecraft mc) {
		ClientConfig.WindSettings w = Conditions.wind(kind);
		if (!w.enabled || w.strength <= 0 || isGhost()) {
			input.wind.zero();
			input.turbulence = 0;
			return;
		}
		BlockPos pos = BlockPos.containing(state.pos.x, state.pos.y, state.pos.z);
		double ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
		boolean open = mc.level.canSeeSky(pos);
		double weather = w.weather ? Wind.weatherFactor(mc.level.getRainLevel(1F), mc.level.getThunderLevel(1F)) : 1;
		Wind.at(mc.level.getGameTime(), state.pos.x, state.pos.z, open ? state.pos.y - ground : 0, weather, w.strength, w.gusts, input.wind);
		input.turbulence = Wind.turbulence(input.wind, w.gusts);
	}

	// ------------------------------------------------------------------ server sync

	/** Tells the server the battery charge, prop health and voltage when they changed (always if force). */
	private void sendWear(boolean force) {
		if (kind != Kind.ENTITY || drone == null || !ClientNet.canSend(ModPayloads.DroneWearC2S.TYPE)) {
			return;
		}
		wearTicks++;
		float charge = (float) state.batteryCharge;
		float voltage = (float) state.batteryVoltage;
		boolean changed = Math.abs(charge - wearChargeSent) > 0.002 || Math.abs(voltage - wearVoltageSent) > 0.05;
		boolean propsChanged = false;
		for (int i = 0; i < 4; i++) {
			if (Math.abs(state.propHealth[i] - wearPropsSent[i]) > 0.001) propsChanged = true;
		}
		if (!force && !(propsChanged && wearTicks >= 2) && !(changed && wearTicks >= 10)) {
			return;
		}
		float[] props = new float[4];
		for (int i = 0; i < 4; i++) {
			props[i] = (float) state.propHealth[i];
		}
		ClientNet.send(new ModPayloads.DroneWearC2S(drone.getId(), charge, props, voltage));
		wearChargeSent = charge;
		wearVoltageSent = voltage;
		System.arraycopy(props, 0, wearPropsSent, 0, 4);
		wearTicks = 0;
	}

	/** Tells the server our video channel and camera, for people watching. */
	private void sendVideo(ClientConfig cfg) {
		DroneProfile p = flightProfile();
		float angle = (float) p.cameraAngle;
		float fov = (float) p.fov;
		if (cfg.videoChannel == videoChannelSent && angle == videoAngleSent && fov == videoFovSent) {
			return;
		}
		if (ClientNet.canSend(ModPayloads.VideoC2S.TYPE)) {
			ClientNet.send(new ModPayloads.VideoC2S(drone.getId(), cfg.videoChannel, angle, fov));
		}
		videoChannelSent = cfg.videoChannel;
		videoAngleSent = angle;
		videoFovSent = fov;
	}

	private static void overlay(String key) {
		overlay(Component.translatable(key));
	}

	private static void overlay(Component message) {
		//? if >=26.1 {
		Minecraft.getInstance().gui.hud.setOverlayMessage(message, false);
		//?} else {
		/*Minecraft.getInstance().gui.setOverlayMessage(message, false);
		*///?}
	}

	/** Back to the launch point, disarmed. In survival a net or a cobweb doesn't let go of the drone. */
	public void reset() {
		if (state.tangled && wearPersistent) {
			overlay("message.blockflight.tangled");
			return;
		}
		state.resetAt(home.x, home.y, home.z, homeYaw);
		unstick();
		prev.copyFrom(state);
		crashed = false;
		wentInWater = false;
		disarm(Bindings.isOn(Action.ARM));
		armedSeconds = 0;
		signal.reset();
		Bindings.clearToggle(Action.ARM_PAYLOAD);
		payloadArmed = false;
		payloadNeedsCycle = Bindings.isOn(Action.ARM_PAYLOAD);
		if (!wearPersistent) {
			// Creative, Freecam, or wear off on this server: a fresh pack and new props, like a sim's reset.
			Battery.refill(state);
			state.repairProps();
			lastWorstProp = 1;
			prev.copyFrom(state);
			if (onFiber() && ClientNet.canSend(ModPayloads.RefillC2S.TYPE)) {
				ClientNet.send(new ModPayloads.RefillC2S(drone.getId()));
			}
		}
	}

	// ------------------------------------------------------------------ queries for camera / OSD / renderer

	public Vector3d interpolatedPos(Vector3d dest) {
		return prev.pos.lerp(state.pos, alpha, dest);
	}

	/** Prop spin angle of the drone we fly (radians), for the renderer. */
	public float propAngle() {
		return propAngle;
	}

	/**
	 * Where the pilot's eyes are: the player's, or in a Replay Mod replay the spot the flight started from (Replay
	 * Mod's camera follows the drone). Signal, line of sight and range are measured from here.
	 */
	public Vec3 pilotEye(float partialTicks) {
		Vec3 eye = replayPilotEye;
		if (eye != null) {
			return eye;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? mc.player.getEyePosition(partialTicks) : Vec3.ZERO;
	}

	/** Where the pilot's head faces (unit vector): the player's look, or in a replay the way they faced at launch. */
	public Vec3 pilotLook() {
		if (replayPilotEye != null) {
			return Vec3.directionFromRotation(replayPilotXRot, replayPilotYRot);
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot()) : new Vec3(0, 0, 1);
	}

	/** The top of the pilot's head (unit vector, square to {@link #pilotLook()}). */
	public Vec3 pilotUp() {
		if (replayPilotEye != null) {
			return Vec3.directionFromRotation(replayPilotXRot - 90, replayPilotYRot);
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? Vec3.directionFromRotation(mc.player.getXRot() - 90, mc.player.getYRot()) : new Vec3(0, 1, 0);
	}

	/**
	 * The view is "Line of sight": the pilot watches the drone with their own eyes, so losing the video doesn't put static
	 * on the screen.
	 */
	public static boolean lineOfSight() {
		return ClientConfig.get().cameraView == ClientConfig.CameraView.LINE_OF_SIGHT;
	}

	/** "Hear from: Pilot" applies now: looking through the goggles, the ears stay with the pilot's body. */
	public static boolean hearFromPilot() {
		return ClientConfig.get().hearing == ClientConfig.Hearing.PILOT && Minecraft.getInstance().player != null && lookingThroughGoggles();
	}

	/**
	 * Where the ears are when they aren't at the player's body: the camera, looking through the goggles with "Hear from:
	 * Drone". Null otherwise. For mods that work out a sound's volume from the player's distance (TaCZ).
	 */
	public static @Nullable Vec3 droneEars() {
		return lookingThroughGoggles() && !hearFromPilot() ? cameraPosition() : null;
	}

	/** Where the sound engine's ears are: at the pilot's head with "Hear from: Pilot" (SoundEngineMixin), else the camera. */
	public static Vec3 listener() {
		return hearFromPilot() ? INSTANCE.pilotEye(1F) : cameraPosition();
	}

	/** Which way their face points (unit vector). */
	public static Vec3 listenerAhead() {
		if (hearFromPilot()) return INSTANCE.pilotLook();
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		var ahead = mc.gameRenderer.mainCamera().forwardVector();
		//?} elif >=1.21.11 {
		/*var ahead = mc.gameRenderer.getMainCamera().forwardVector();
		*///?} else {
		/*var ahead = mc.gameRenderer.getMainCamera().getLookVector();
		*///?}
		return new Vec3(ahead.x(), ahead.y(), ahead.z());
	}

	/** Which way their right ear points (unit vector). */
	public static Vec3 listenerRight() {
		if (hearFromPilot()) return INSTANCE.pilotLook().cross(INSTANCE.pilotUp());
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		var left = mc.gameRenderer.mainCamera().leftVector();
		//?} elif >=1.21.11 {
		/*var left = mc.gameRenderer.getMainCamera().leftVector();
		*///?} else {
		/*var left = mc.gameRenderer.getMainCamera().getLeftVector();
		*///?}
		return new Vec3(-left.x(), -left.y(), -left.z());
	}

	private static Vec3 cameraPosition() {
		Minecraft mc = Minecraft.getInstance();
		//? if >=26.1 {
		return mc.gameRenderer.mainCamera().position();
		//?} elif >=1.21.11 {
		/*return mc.gameRenderer.getMainCamera().position();
		*///?} else {
		/*return mc.gameRenderer.getMainCamera().getPosition();
		*///?}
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

	/** Where the pilot has the sticks, also while GPS Rescue flies. */
	public FlightInput sticks() {
		return sticks;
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

	/** The last flight's summary, from disarming until the next arming (or null: none yet, or too short to matter). */
	public @Nullable FlightStats lastFlight() {
		return active() && !state.armed && stats.worthShowing() ? stats : null;
	}

	public @Nullable Warning warning() {
		if (!active()) return null;
		if (rxLoss) return Warning.RX_LOSS;
		if (fiberOut) return Warning.NO_FIBER;
		if (failsafe) return Warning.FAILSAFE;
		if (state.armed) return flightWarning();
		if (refused != null && needSwitchCycle) return refused;
		Warning w = armingBlocker(JoystickManager.get().isConnected());
		// Only nag about throttle once the pilot is actually trying to arm.
		if (w == Warning.THROTTLE && !Bindings.isOn(Action.ARM)) return null;
		return w != null ? w : flightWarning();
	}

	/** The flight mode as the OSD shows it ("RESCUE" while GPS Rescue flies). */
	public String modeName() {
		return rescuing ? "RESCUE" : input.mode.osdName;
	}

	public boolean rescuing() {
		return rescuing;
	}

	public boolean wearPersistent() {
		return wearPersistent;
	}

	/** Minutes left on the pack at the recent average current, or NaN before there's an average. */
	public double minutesLeft() {
		DroneProfile p = flightProfile();
		if (!p.batteryEnabled || averageCurrent < 0.5) return Double.NaN;
		return state.batteryCharge * p.batteryCapacityMah / 1000.0 / averageCurrent * 60.0;
	}

	/** Flying a kamikaze drone (a drone entity with a warhead). */
	public boolean isKamikaze() {
		return active() && kind == Kind.ENTITY && drone.isKamikaze();
	}

	/** Flying a drone entity fitted with a payload dropper (loaded or not). */
	public boolean hasDropper() {
		return active() && kind == Kind.ENTITY && drone.hasDropper();
	}

	/** Flying a drone entity with a warhead or a dropper: the payload switch matters. */
	public boolean hasPayload() {
		return active() && kind == Kind.ENTITY && drone.canBeArmed();
	}

	/** Flying a drone entity with a Scout Component: the enemies in the picture get marked ({@link ScoutFinds}). */
	public boolean isScout() {
		return active() && kind == Kind.ENTITY && drone.isScout();
	}

	/** Flying a drone entity with a Dummy Payload. */
	public boolean hasDummy() {
		return active() && kind == Kind.ENTITY && drone.hasDummy();
	}

	/** The down camera is on: the FPV view looks straight down (to aim the dropper). */
	public boolean cameraDown() {
		return active() && Bindings.isOn(Action.CAMERA_DOWN);
	}

	/**
	 * The link is gone completely (radio lost, failsafe, jammed, or the signal faded to nothing): the goggles show only
	 * static, whatever the static settings, until it comes back or the pilot takes them off.
	 */
	public boolean linkLost() {
		boolean radioConfigured = JoystickManager.get().profile() != null;
		return active() && ((rxLoss && radioConfigured) || failsafe || signal.signal() < 0.02);
	}

	/** Why there's only static, for the goggles to say; null while there is a picture, or if they have no idea. */
	public @Nullable String lostReason(boolean metric) {
		if (!linkLost()) return null;
		if (rxLoss) return "RADIO DISCONNECTED";
		if (fiberOut) return drone.fiberCut() ? "FIBER CUT" : "FIBER USED UP";
		if (jammed) return "JAMMED";
		if (!signal.lost()) {
			if (signal.cause() == SignalModel.Cause.JAMMER) return "JAMMED";
			if (signal.cause() == SignalModel.Cause.BLOCKS) return "TOO MUCH IN THE WAY";
		}
		return "OUT OF RANGE: " + (metric ? signal.range() + " M" : Math.round(signal.range() * 3.281) + " FT");
	}

	/** "R3 IS USED BY ALEX TOO": who else is on our video channel, or null if nobody is. */
	public @Nullable String sharedChannel() {
		return disturber == null ? null : DroneEntity.channelName(ClientConfig.get().videoChannel) + " IS USED BY " + disturber.pilotName().toUpperCase(java.util.Locale.ROOT) + " TOO";
	}

	/** How much of the snow is from them, 0..1. */
	public double interference() {
		return interference;
	}

	public boolean payloadArmed() {
		return payloadArmed;
	}

	/** The payload switch was on when the session started (or after a reset) and must be flipped off first. */
	public boolean payloadNeedsCycle() {
		return payloadNeedsCycle;
	}

	public boolean detonationSent() {
		return detonationSent;
	}

	/** Vision "Full bright": gamma 100 in the picture that's being drawn, if it's one of the drone's (FPV or chase, not line of sight). */
	public boolean fullBright() {
		return (active() || ExtraViews.drawing()) && Conditions.fullBright(kind) && ExtraViews.view() != ClientConfig.CameraView.LINE_OF_SIGHT;
	}
}
