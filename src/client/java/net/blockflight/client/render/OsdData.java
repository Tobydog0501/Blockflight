package net.blockflight.client.render;

import net.blockflight.client.config.ProfileStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.session.FpvCamera;
import net.blockflight.client.session.FpvSession;
import net.blockflight.physics.DroneState;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.StickMode;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Everything the OSD shows, as a snapshot: from the live session, or sample values for the layout editor. */
public final class OsdData {
	public String mode = "ACRO";
	public boolean freecam;
	/** Flying a kamikaze drone: show the payload state. */
	public boolean kamikaze;
	public boolean payloadArmed;
	public boolean payloadNeedsCycle;
	public String profile = "";
	public boolean armed;
	public String warning;
	public boolean turtle;
	public int linkQuality = 100;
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
	public double cameraAngle;
	public float verticalFov = 90;
	public boolean hasSticks;
	public double leftX;
	public double leftY;
	public double rightX;
	public double rightY;

	public static OsdData fromSession(FpvSession session, float partialTick) {
		OsdData d = new OsdData();
		DroneState s = session.state();
		d.mode = session.flightMode().osdName;
		d.freecam = session.kind() == FpvSession.Kind.FREECAM;
		d.kamikaze = session.isKamikaze();
		d.payloadArmed = session.payloadArmed();
		d.payloadNeedsCycle = session.payloadNeedsCycle();
		d.profile = ProfileStore.active().name;
		d.armed = s.armed;
		FpvSession.Warning w = session.warning();
		d.warning = w != null ? w.text : null;
		d.turtle = session.input().turtle;
		d.signal = session.signal().signal();
		d.linkQuality = (int) Math.round(d.signal * 100);
		d.distance = (int) session.signal().distance();
		d.range = session.signal().range();
		d.throttle = session.input().throttle;
		d.speed = s.vel.length();
		d.verticalSpeed = s.vel.y;
		Vector3d home = session.home();
		d.altitude = s.pos.y - home.y;
		d.armedSeconds = session.armedSeconds();
		d.homeDx = home.x - s.pos.x;
		d.homeDz = home.z - s.pos.z;

		Quaterniond q = session.interpolatedRot(new Quaterniond());
		Vector3d fwd = q.transform(new Vector3d(0, 0, -1));
		Vector3d right = q.transform(new Vector3d(1, 0, 0));
		d.heading = (Math.toDegrees(Math.atan2(fwd.x, -fwd.z)) + 360) % 360;
		d.roll = Math.atan2(-right.y, Math.sqrt(right.x * right.x + right.z * right.z));
		d.pitch = Math.asin(Math.max(-1, Math.min(1, fwd.y)));
		d.cameraAngle = ProfileStore.active().cameraAngle;
		d.verticalFov = FpvCamera.fpvVerticalFov();

		JoystickManager js = JoystickManager.get();
		ControllerProfile cp = js.profile();
		if (cp != null && cp.isComplete() && js.isConnected()) {
			float[] axes = js.axes();
			StickMode m = cp.mode();
			d.hasSticks = true;
			d.leftX = stick(cp, m.leftHorizontal, axes);
			d.leftY = stick(cp, m.leftVertical, axes);
			d.rightX = stick(cp, m.rightHorizontal, axes);
			d.rightY = stick(cp, m.rightVertical, axes);
		}
		return d;
	}

	private static double stick(ControllerProfile cp, Channel ch, float[] axes) {
		double v = cp.read(ch, axes);
		return ch == Channel.THROTTLE ? v * 2 - 1 : v;
	}

	/** Plausible mid-flight numbers for previewing the layout. */
	public static OsdData sample() {
		OsdData d = new OsdData();
		d.profile = "5\" Freestyle";
		d.kamikaze = true;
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
		d.pitch = Math.toRadians(-25);
		d.cameraAngle = 30;
		d.verticalFov = 88;
		d.hasSticks = true;
		d.leftX = -0.2;
		d.leftY = -0.2;
		d.rightX = 0.35;
		d.rightY = 0.5;
		return d;
	}
}
