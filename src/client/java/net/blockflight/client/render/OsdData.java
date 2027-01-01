package net.blockflight.client.render;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.ScoutFinds;
import net.blockflight.client.session.VideoReceiver;
import net.blockflight.entity.DroneEntity;
import net.blockflight.entity.DroppedWarheadEntity;
import net.blockflight.osd.FlightStats;
import net.blockflight.payload.DropPredictor;
import net.blockflight.physics.DroneProfile;
import net.blockflight.physics.DroneState;
import net.blockflight.physics.FlightInput;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.StickMode;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Everything the OSD shows, as a snapshot: from the live session, or sample values for the layout editor. */
public final class OsdData {
	public String mode = "ACRO";
	public boolean freecam;
	/** Flying a drone with a warhead or a dropper: show the payload state. */
	public boolean kamikaze;
	/** Or with something that can't be armed: only its name. */
	public boolean carries;
	/** What the payload is: "HE 900G", "DROP 3", "DUMMY 900G", "SCOUT 2" (so many are marked). */
	public String payloadName = "HE 900G";
	public boolean payloadArmed;
	public boolean payloadNeedsCycle;
	/** The down camera is on (no horizon: it means nothing looking down). */
	public boolean cameraDown;
	/** Where a warhead dropped now would land {x, y, z, ticks}, or null (no loaded dropper, or nothing below). */
	public double @org.jspecify.annotations.Nullable [] dropPoint;
	public String profile = "";
	public boolean armed;
	public String warning;
	public boolean turtle;
	public int linkQuality = 100;
	/** The picture comes in over the pilot's Antenna Mast. */
	public boolean overMast;
	public double signal = 1;
	public int distance;
	public int range;
	public double throttle;
	/** m/s */
	public double speed;
	/** m/s, positive = climbing */
	public double verticalSpeed;
	/** m above launch point */
	public double altitude;
	public double armedSeconds;
	public double homeDx;
	public double homeDz;
	/** 0 = north, clockwise, degrees */
	public double heading;
	/** Radians; positive = right wing down. */
	public double roll;
	/** Radians; positive = nose up. */
	public double pitch;
	public float verticalFov = 90;
	/** Watching someone else's video (only what the video shows is known). */
	public boolean watching;
	public boolean batteryEnabled;
	/** Pack voltage under load, V (0 = unknown). */
	public double voltage;
	public int cells = 6;
	public double mahDrawn;
	public double current;
	/** The pack is below the pilot's "Low battery warning" setting. */
	public boolean batteryLow;
	/** Wind speed (m/s) and where it blows to, relative to the camera's heading (degrees, 0 = away from you). */
	public double windSpeed;
	public double windRelative;
	public int videoChannel = -1;
	/** Metres of fiber left, or -1 on a radio link. */
	public double fiber = -1;
	/** Static on the picture, 0..1. */
	public double staticLevel;
	public double leftX;
	public double leftY;
	public double rightX;
	public double rightY;
	/** Health of the four props (0..1), front left, front right, rear left, rear right. */
	public final double[] props = {1, 1, 1, 1};
	/** The props can be damaged in this flight (the Props element hides otherwise). */
	public boolean propDamage;
	/** The last flight, while there's a summary to show. */
	public @org.jspecify.annotations.Nullable FlightStats lastFlight;

	public static OsdData fromSession(FpvSession session) {
		return fromSession(session, true);
	}

	/** @param dropMarker also work out where a warhead dropped now would land (it traces the whole fall) */
	public static OsdData fromSession(FpvSession session, boolean dropMarker) {
		OsdData d = new OsdData();
		DroneState s = session.state();
		d.mode = session.modeName();
		d.freecam = session.kind() == FpvSession.Kind.FREECAM;
		d.kamikaze = session.hasPayload();
		DroneEntity drone = session.drone();
		if (d.kamikaze && drone != null) {
			d.payloadName = drone.isKamikaze()
				? drone.warheadType().osdName + " " + Math.round(drone.warheadGrams()) + "G"
				: "DROP " + drone.bombCount();
		}
		if (drone != null && (session.isScout() || session.hasDummy())) {
			d.carries = true;
			d.payloadName = session.isScout() ? "SCOUT " + ScoutFinds.marked().size() : "DUMMY " + Math.round(drone.warheadGrams()) + "G";
		}
		d.payloadArmed = session.payloadArmed();
		d.payloadNeedsCycle = session.payloadNeedsCycle();
		d.cameraDown = session.cameraDown();
		DroneProfile profile = session.flightProfile();
		// A drone entity flies its frame's hardware: show which.
		d.profile = session.kind() == FpvSession.Kind.ENTITY && drone != null ? drone.frame().hardware().name : profile.name;
		d.armed = s.armed;
		FpvSession.Warning w = session.warning();
		d.warning = w == null ? null : w == FpvSession.Warning.CHANNEL ? session.sharedChannel() : w.text;
		d.turtle = session.input().turtle;
		d.signal = session.signal().signal();
		d.staticLevel = session.signal().staticLevel();
		d.batteryEnabled = profile.batteryEnabled;
		d.voltage = s.batteryVoltage;
		d.cells = profile.batteryCells;
		d.mahDrawn = s.batteryDrawnMah;
		d.current = s.batteryCurrent;
		d.batteryLow = s.batteryCharge * 100 < profile.lowBatteryPercent;
		d.propDamage = profile.propDamage;
		System.arraycopy(s.propHealth, 0, d.props, 0, 4);
		d.videoChannel = session.kind() == FpvSession.Kind.ENTITY && !session.onFiber() ? ClientConfig.get().videoChannel : -1;
		d.fiber = session.onFiber() && drone != null ? drone.fiberLeft() : -1;
		d.linkQuality = (int) Math.round(d.signal * 100);
		d.overMast = session.signal().overMast();
		d.distance = (int) session.signal().distance();
		d.range = session.signal().range();
		d.throttle = session.input().throttle;
		d.speed = s.vel.length();
		d.verticalSpeed = s.vel.y;
		Vector3d home = session.home();
		d.altitude = s.pos.y - home.y;
		d.armedSeconds = session.armedSeconds();
		d.lastFlight = session.lastFlight();
		d.homeDx = home.x - s.pos.x;
		d.homeDz = home.z - s.pos.z;

		Quaterniond q = session.interpolatedRot(new Quaterniond());
		Vector3d fwd = q.transform(new Vector3d(0, 0, -1));
		Vector3d right = q.transform(new Vector3d(1, 0, 0));
		d.heading = (Math.toDegrees(Math.atan2(fwd.x, -fwd.z)) + 360) % 360;
		d.roll = Math.atan2(-right.y, Math.sqrt(right.x * right.x + right.z * right.z));
		d.pitch = Math.asin(Math.max(-1, Math.min(1, fwd.y)));
		d.verticalFov = FpvCamera.fpvVerticalFov();
		if (dropMarker && session.hasDropper() && drone != null && drone.bombCount() > 0) {
			d.dropPoint = predictDrop(s, drone);
		}
		Vector3d wind = session.input().wind;
		d.windSpeed = Math.sqrt(wind.x * wind.x + wind.z * wind.z);
		d.windRelative = (Math.toDegrees(Math.atan2(wind.x, -wind.z)) - d.heading + 720) % 360;

		JoystickManager js = JoystickManager.get();
		ControllerProfile cp = js.profile();
		if (cp != null && cp.isComplete() && js.isConnected()) {
			FlightInput sticks = session.sticks();
			StickMode m = cp.mode();
			d.leftX = stick(sticks, m.leftHorizontal);
			d.leftY = stick(sticks, m.leftVertical);
			d.rightX = stick(sticks, m.rightHorizontal);
			d.rightY = stick(sticks, m.rightVertical);
		}
		return d;
	}

	/** Where a warhead released now would hit the ground: it starts under the drone with the drone's velocity. */
	private static double @org.jspecify.annotations.Nullable [] predictDrop(DroneState s, DroneEntity drone) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.level == null) {
			return null;
		}
		var level = mc.level;
		return DropPredictor.predict(s.pos.x, s.pos.y - DroppedWarheadEntity.DROP_OFFSET, s.pos.z, s.vel.x / 20, s.vel.y / 20, s.vel.z / 20, level.getMinY(),
			(x0, y0, z0, x1, y1, z1) -> {
				net.minecraft.world.phys.Vec3 a = new net.minecraft.world.phys.Vec3(x0, y0, z0);
				net.minecraft.world.phys.Vec3 b = new net.minecraft.world.phys.Vec3(x1, y1, z1);
				var hit = level.clip(new net.minecraft.world.level.ClipContext(a, b, net.minecraft.world.level.ClipContext.Block.COLLIDER,
					net.minecraft.world.level.ClipContext.Fluid.NONE, drone)); // (as a drone, or a warhead of its, sees blocks: a net stops it)
				if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
					return null;
				}
				net.minecraft.world.phys.Vec3 at = hit.getLocation();
				return new double[] {at.x, at.y, at.z};
			});
	}

	private static double stick(FlightInput sticks, Channel ch) {
		return switch (ch) {
			case ROLL -> sticks.roll;
			case PITCH -> sticks.pitch;
			case YAW -> sticks.yaw;
			case THROTTLE -> sticks.throttle * 2 - 1;
		};
	}

	/** What someone watching another pilot's video sees: the picture, and what the drone's video can tell. */
	public static OsdData fromWatched(VideoReceiver receiver) {
		OsdData d = new OsdData();
		DroneEntity drone = receiver.drone();
		if (drone == null) {
			return d;
		}
		d.watching = true;
		d.mode = "RX " + DroneEntity.channelName(drone.videoChannel());
		d.profile = drone.pilotName();
		d.armed = drone.isArmed();
		d.signal = receiver.signal().signal();
		d.linkQuality = (int) Math.round(d.signal * 100);
		d.overMast = receiver.signal().overMast();
		d.staticLevel = receiver.signal().staticLevel();
		d.voltage = drone.voltage();
		d.batteryEnabled = d.voltage > 0;
		d.cells = 0;
		net.minecraft.world.phys.Vec3 v = drone.getDeltaMovement();
		d.speed = v.length() * 20;
		d.verticalSpeed = v.y * 20;
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.level != null) {
			int ground = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, drone.getBlockX(), drone.getBlockZ());
			d.altitude = drone.getY() - ground;
		}
		Quaterniond q = new Quaterniond(drone.rot.x, drone.rot.y, drone.rot.z, drone.rot.w);
		Vector3d fwd = q.transform(new Vector3d(0, 0, -1));
		Vector3d right = q.transform(new Vector3d(1, 0, 0));
		d.heading = (Math.toDegrees(Math.atan2(fwd.x, -fwd.z)) + 360) % 360;
		d.roll = Math.atan2(-right.y, Math.sqrt(right.x * right.x + right.z * right.z));
		d.pitch = Math.asin(Math.max(-1, Math.min(1, fwd.y)));
		d.verticalFov = FpvCamera.verticalFov(drone.cameraFov());
		d.videoChannel = drone.videoChannel();
		d.propDamage = drone.frame().hardware().propDamage;
		for (int i = 0; i < 4; i++) {
			d.props[i] = drone.syncedPropHealth(i);
		}
		return d;
	}

	/** Plausible mid-flight numbers for previewing the layout. */
	public static OsdData sample() {
		OsdData d = new OsdData();
		d.profile = "5\" Freestyle";
		d.kamikaze = true;
		d.payloadName = "HE 900G";
		d.armed = false;
		d.warning = "THROTTLE";
		d.linkQuality = 87;
		d.signal = 1;
		d.distance = 42;
		d.range = 160;
		d.throttle = 0.42;
		d.speed = 18.5;
		d.verticalSpeed = 2.4;
		d.altitude = 12;
		d.armedSeconds = 83;
		d.homeDx = 20;
		d.homeDz = 35;
		d.heading = 37;
		d.roll = Math.toRadians(12);
		d.pitch = Math.toRadians(-6);
		d.verticalFov = 88;
		d.leftX = -0.2;
		d.leftY = -0.2;
		d.rightX = 0.35;
		d.rightY = 0.5;
		d.batteryEnabled = true;
		d.voltage = 22.8;
		d.cells = 6;
		d.mahDrawn = 412;
		d.current = 18.4;
		d.windSpeed = 3.4;
		d.windRelative = 60;
		d.videoChannel = 2;
		d.propDamage = true;
		d.props[1] = 0.6;
		d.props[3] = 0.2;
		d.lastFlight = new FlightStats();
		d.lastFlight.start(0);
		d.lastFlight.fly(151, 24.2, 42, 118);
		d.lastFlight.pack(96, 20.4, 812, 6);
		return d;
	}
}
