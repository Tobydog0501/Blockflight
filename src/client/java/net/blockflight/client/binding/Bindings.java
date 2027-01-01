package net.blockflight.client.binding;

import java.util.EnumMap;
import java.util.Map;
//? if fabric && >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} elif fabric {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
*///?}
import java.util.function.UnaryOperator;
import net.blockflight.Blockflight;
import net.blockflight.client.compat.TaczKeys;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.session.FpvSession;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.SwitchBinding;
import net.blockflight.rc.SwitchLatch;
import net.blockflight.rc.SwitchMode;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

/**
 * Combines radio switch bindings (stored per controller) with keyboard keys (vanilla Controls screen)
 * into one state per action. Evaluated once per client tick.
 */
public final class Bindings {
	//? if fabric && >=1.21.11 {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Blockflight.id("fpv"));
	//?} elif >=1.21.11 {
	/*// NeoForge registers it in RegisterKeyMappingsEvent (BlockflightNeoForgeClient).
	public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Blockflight.id("fpv"));
	*///?} else {
	/*// Same translation key as the newer versions' registered category.
	public static final String CATEGORY = "key.category.blockflight.fpv";
	*///?}
	private static final Map<Action, KeyMapping> KEYS = new EnumMap<>(Action.class);
	public static KeyMapping openMenu;

	private static final Map<Action, SwitchLatch> latches = new EnumMap<>(Action.class);
	private static final Map<Action, Boolean> radioPrev = new EnumMap<>(Action.class);
	private static final Map<Action, Boolean> state = new EnumMap<>(Action.class);
	private static final Map<Action, Boolean> triggered = new EnumMap<>(Action.class);
	private static boolean primed;
	/** The goggles key, read directly inside Replay Mod replays: down last frame, and pressed since the last update. */
	private static boolean gogglesKeyWas;
	private static boolean gogglesPressed;

	private Bindings() {
	}

	/** Creates the key mappings and hands each to the mod loader's {@code register} (which returns the mapping to use). */
	public static void registerKeys(UnaryOperator<KeyMapping> register) {
		openMenu = register.apply(new KeyMapping("key.blockflight.menu", InputConstants.KEY_K, CATEGORY));
		for (Action a : Action.values()) {
			KEYS.put(a, register.apply(new KeyMapping(a.translationKey(), a.defaultKey, CATEGORY)));
		}
	}

	/** Re-reads every action. Call once per client tick, after the joystick has been polled. */
	public static void update() {
		JoystickManager js = JoystickManager.get();
		ControllerProfile profile = js.profile();
		float[] axes = js.axes();
		byte[] buttons = js.buttons();
		//? if >=26.1 {
		boolean screenOpen = Minecraft.getInstance().gui.screen() != null;
		//?} else {
		/*boolean screenOpen = Minecraft.getInstance().screen != null;
		*///?}

		for (Action a : Action.values()) {
			KeyMapping key = KEYS.get(a);
			boolean keyClicked = false;
			while (key.consumeClick()) {
				keyClicked = true;
			}
			if (keyClicked && TaczKeys.takes(key)) {
				keyClicked = false;
			}
			if (a == Action.ANGLE_MODE && !FpvSession.get().active()) {
				keyClicked = false; // M also opens the map of other mods: whoever looks at that before a flight doesn't mean the drone
			}
			if (a == Action.TOGGLE_GOGGLES) {
				keyClicked |= gogglesPressed;
				gogglesPressed = false;
			}
			boolean radio = false;
			if (profile != null && js.isConnected()) {
				SwitchBinding b = profile.binding(a.name());
				radio = b.isBound() && b.isActive(axes, buttons);
			}
			boolean prev = radioPrev.getOrDefault(a, radio);
			radioPrev.put(a, radio);

			if (a.kind == Action.Kind.ON_OFF) {
				// Presses (radio or key) are ignored while a screen is open, e.g. while binding a switch.
				boolean rising = primed && radio && !prev;
				boolean on = latch(a).update(radio, rising, radioMode(a), keyClicked, key.isDown(), keyMode(a), !screenOpen);
				state.put(a, on);
				triggered.put(a, false);
			} else {
				boolean fired = (keyClicked && !screenOpen) || (primed && radio && !prev);
				triggered.put(a, fired);
				state.put(a, radio);
			}
		}
		primed = true;
	}

	/**
	 * Called every frame while a Replay Mod replay is open. Replay Mod unbinds every other mod's key that is on one of
	 * its replay keys while a replay is open (H is its path preview). Flying is what we're there for, so the goggles
	 * key is read directly, every frame so that a quick tap isn't missed between two ticks.
	 */
	public static void pollReplayKeys() {
		boolean down = keyboardKeyDown(KEYS.get(Action.TOGGLE_GOGGLES));
		if (down && !gogglesKeyWas) {
			gogglesPressed = true;
		}
		gogglesKeyWas = down;
	}

	/** Whether a keyboard key mapping's key is physically down. False for mouse buttons and unbound keys. */
	private static boolean keyboardKeyDown(KeyMapping mapping) {
		//? if fabric && >=26.1 {
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
		//?} elif fabric {
		/*InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
		*///?} else {
		/*InputConstants.Key key = mapping.getKey(); // NeoForge makes it public
		*///?}
		//? if >=26.1 {
		if (key.getType() != InputConstants.Type.KEYBOARD || key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
		return InputConstants.isKeyDown(key.getValue());
		//?} elif >=1.21.11 {
		/*if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue());
		*///?} else {
		/*if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue());
		*///?}
	}

	/** Whether an ON_OFF action is currently on (held, or toggled on by the radio or the key). */
	public static boolean isOn(Action a) {
		return state.getOrDefault(a, false);
	}

	/** Whether a TRIGGER action fired this tick. */
	public static boolean fired(Action a) {
		return triggered.getOrDefault(a, false);
	}

	/** Turns off a toggled action (e.g. "arm" when leaving the goggles). Held switches stay on. */
	public static void clearToggle(Action a) {
		latch(a).clear();
		state.put(a, radioMode(a) == SwitchMode.HOLD && radioPrev.getOrDefault(a, false));
	}

	/** How the radio binding drives an ON_OFF action. */
	public static SwitchMode radioMode(Action a) {
		SwitchMode m = ClientConfig.get().radioModes.get(a.name());
		return m != null ? m : modeOrHold(a.defaultRadioMode);
	}

	/** How the keyboard key drives an ON_OFF action. */
	public static SwitchMode keyMode(Action a) {
		SwitchMode m = ClientConfig.get().keyModes.get(a.name());
		return m != null ? m : modeOrHold(a.defaultKeyMode);
	}

	public static void setRadioMode(Action a, SwitchMode mode) {
		setMode(ClientConfig.get().radioModes, a, mode, a.defaultRadioMode);
	}

	public static void setKeyMode(Action a, SwitchMode mode) {
		setMode(ClientConfig.get().keyModes, a, mode, a.defaultKeyMode);
	}

	private static void setMode(Map<String, SwitchMode> modes, Action a, SwitchMode mode, @Nullable SwitchMode def) {
		if (mode == def) {
			modes.remove(a.name());
		} else {
			modes.put(a.name(), mode);
		}
		ClientConfig.save();
		// A toggle left on could otherwise never be switched off after changing to Hold.
		clearToggle(a);
	}

	private static SwitchMode modeOrHold(@Nullable SwitchMode m) {
		return m != null ? m : SwitchMode.HOLD;
	}

	private static SwitchLatch latch(Action a) {
		return latches.computeIfAbsent(a, k -> new SwitchLatch());
	}

	public static KeyMapping key(Action a) {
		return KEYS.get(a);
	}
}
