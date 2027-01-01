package net.blockflight.client.input;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.ControllerStore;
import net.blockflight.rc.AxisCalibration;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.InputActivity;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Reads the selected controller (through SDL3 or GLFW, see {@link JoystickBackend}).
 * Must be called on the render (main) thread. An EdgeTX radio in "USB Joystick (HID)" mode shows up as a
 * plain joystick with 8 axes.
 */
public final class JoystickManager {
	private static final Pattern RADIO_NAME = Pattern.compile(
		"edgetx|opentx|radiomaster|frsky|jumper|taranis|tbs|tango|mambo|betafpv|boxer|zorro|pocket|tx1[26]|t-?lite|flysky|radio|rc ?joy",
		Pattern.CASE_INSENSITIVE
	);
	private static final JoystickManager INSTANCE = new JoystickManager();

	private final List<Device> devices = new ArrayList<>();
	private final KeyboardRadio keyboard = new KeyboardRadio();
	private final Device keyboardDevice = new Device(-1, KeyboardRadio.GUID, KeyboardRadio.NAME);
	private final JoystickBackend backend = JoystickBackend.create();
	private long lastScan;
	private @Nullable Device active;
	private static final float[] NO_AXES = new float[0];
	private static final byte[] NO_BUTTONS = new byte[0];
	private float[] axes = NO_AXES;
	private byte[] buttons = NO_BUTTONS;
	private boolean connected;
	/** When set, replaces the keyboard radio's axes (used by automated tests). */
	private float @Nullable [] testAxes;
	/** Radio movement counts as player input, so vanilla's AFK frame-rate cap doesn't kick in mid-flight. */
	private final InputActivity activity = new InputActivity();
	private @Nullable String activityGuid;

	public static JoystickManager get() {
		return INSTANCE;
	}

	/** Reads the active controller and reports stick movement as input. Cheap; call once per frame. */
	public void poll() {
		readDevice();
		Device d = active;
		if (d == null || !connected) {
			activity.reset();
			activityGuid = null;
			return;
		}
		if (!d.guid().equals(activityGuid)) {
			activity.reset();
			activityGuid = d.guid();
		}
		if (activity.update(axes, buttons)) {
			//? if >=1.21.2 {
			Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
			//?}
		}
	}

	private void readDevice() {
		long now = System.currentTimeMillis();
		if (now - lastScan > 1000 || devices.isEmpty()) {
			scan();
			lastScan = now;
		}
		Device d = active;
		if (d == null) {
			connected = false;
			axes = NO_AXES;
			buttons = NO_BUTTONS;
			return;
		}
		if (d.isKeyboard()) {
			axes = testAxes != null ? testAxes.clone() : keyboard.poll();
			buttons = NO_BUTTONS;
			connected = true;
			return;
		}
		if (!backend.read(d)) {
			connected = false;
			return;
		}
		axes = backend.axes();
		buttons = backend.buttons();
		connected = true;
	}

	private void scan() {
		devices.clear();
		backend.scan(devices);
		devices.add(keyboardDevice);
		active = resolveActive();
		if (active == null || active.isKeyboard()) {
			backend.release();
		}
	}

	private @Nullable Device resolveActive() {
		String wanted = ClientConfig.get().controllerGuid;
		if (wanted != null && !wanted.isEmpty()) {
			for (Device d : devices) {
				if (d.guid().equals(wanted)) return d;
			}
			// The selected radio is unplugged: don't silently fall back to something else.
			return null;
		}
		for (Device d : devices) {
			if (!d.isKeyboard() && RADIO_NAME.matcher(d.name().toLowerCase(Locale.ROOT)).find()) return d;
		}
		for (Device d : devices) {
			if (!d.isKeyboard()) return d;
		}
		return null;
	}

	public void select(Device d) {
		ClientConfig.get().controllerGuid = d.guid();
		ClientConfig.save();
		lastScan = 0;
		active = d;
	}

	/** Forget the explicit selection and auto-detect again. */
	public void autoSelect() {
		ClientConfig.get().controllerGuid = "";
		ClientConfig.save();
		lastScan = 0;
		scan();
	}

	/**
	 * Test hook: feeds fixed stick values through the keyboard device (AETR order: roll, pitch, throttle, yaw,
	 * all -1..1). Pass null to go back to real keyboard input.
	 */
	public void setTestAxes(float @Nullable [] axes) {
		testAxes = axes;
	}

	/** Somebody flies with keyboard and mouse instead of a radio. (The fixed sticks of a test stand for a radio.) */
	public boolean onKeyboard() {
		return active != null && active.isKeyboard() && testAxes == null;
	}

	public Device keyboardDevice() {
		return keyboardDevice;
	}

	public List<Device> devices() {
		return devices;
	}

	public @Nullable Device active() {
		return active;
	}

	public boolean isConnected() {
		return active != null && connected;
	}

	public float[] axes() {
		return axes;
	}

	public byte[] buttons() {
		return buttons;
	}

	/** Calibration/bindings for the active device, or null if none. */
	public @Nullable ControllerProfile profile() {
		Device d = active;
		if (d == null) return null;
		ControllerProfile p = ControllerStore.get(d.guid(), d.name());
		if (d.isKeyboard() && !p.calibrated) {
			// The virtual keyboard radio needs no calibration.
			p.channelAxis.put(Channel.ROLL, 0);
			p.channelAxis.put(Channel.PITCH, 1);
			p.channelAxis.put(Channel.THROTTLE, 2);
			p.channelAxis.put(Channel.YAW, 3);
			for (int i = p.axes.size(); i < 4; i++) p.axes.add(new AxisCalibration());
			p.calibrated = true;
		}
		return p;
	}
}
