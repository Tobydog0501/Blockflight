package net.blockflight.client.screen;

import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ControllerStore;
import net.blockflight.client.input.JoystickManager;
import net.blockflight.client.render.Gfx;
import net.blockflight.rc.Channel;
import net.blockflight.rc.ControllerProfile;
import net.blockflight.rc.ReplaySpeed;
import net.blockflight.rc.SwitchBinding;
import net.blockflight.rc.SwitchMode;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Binds actions to radio switches / buttons by flipping them ("capture"), like Betaflight's Modes tab, and sets
 * whether the radio and the key work as Hold or Toggle for each on/off action.
 * Keyboard keys for the same actions live in the vanilla Controls screen. The last row binds a pot (S1 on a Pocket)
 * that sets the speed of a Replay Mod replay.
 */
public class BindingsScreen extends FpvBaseScreen {
	private static final int ROW = 22;
	private static final int TOP = 56;
	private static final int WIDTH = 400;
	// Column offsets from the left edge.
	private static final int COL_BINDING = 122;
	private static final int COL_LED = 198;
	private static final int COL_RADIO_MODE = 212;
	private static final int COL_BIND = 262;
	private static final int COL_CLEAR = 306;
	private static final int COL_KEY_MODE = 352;
	private static final int MODE_W = 46;
	private static final String MODE_TIP = "Hold: on while the switch is in position (or the button / key is held). "
		+ "Toggle: each press or flip turns it on, the next one turns it off.";

	private @Nullable Action capturing;
	/** Capturing the replay speed pot instead of a switch. */
	private boolean capturingPot;
	private float[] baseAxes = new float[0];
	private byte[] baseButtons = new byte[0];
	private int candidateAxis = -1;
	private int candidateButton = -1;
	private long candidateSince;
	private int scroll;

	public BindingsScreen(@Nullable Screen parent) {
		super(Component.literal("Switch Bindings"), parent);
	}

	private @Nullable ControllerProfile profile() {
		return JoystickManager.get().profile();
	}

	private int visibleRows() {
		return Math.max(1, (height - TOP - 36) / ROW);
	}

	/** Every action, then the replay speed pot. */
	private static int rows() {
		return Action.values().length + 1;
	}

	@Override
	protected void init() {
		int x = width / 2 - WIDTH / 2;
		int y = TOP;
		Action[] all = Action.values();
		scroll = (int) clamp(scroll, 0, Math.max(0, rows() - visibleRows()));
		for (int i = scroll; i < rows() && i < scroll + visibleRows(); i++) {
			if (i == all.length) {
				addPotRow(x, y);
				y += ROW;
				continue;
			}
			Action a = all[i];
			if (a.kind == Action.Kind.ON_OFF) {
				addModeButton(x + COL_RADIO_MODE, y, Bindings.radioMode(a), m -> Bindings.setRadioMode(a, m));
				addModeButton(x + COL_KEY_MODE, y, Bindings.keyMode(a), m -> Bindings.setKeyMode(a, m));
			}
			addRenderableWidget(Button.builder(Component.literal(capturing == a ? "..." : "Bind"), b -> startCapture(a))
				.bounds(x + COL_BIND, y, 40, 18).build());
			addRenderableWidget(Button.builder(Component.literal("Clear"), b -> {
				ControllerProfile p = profile();
				if (p != null) {
					p.bindings.remove(a.name());
					ControllerStore.save(p);
				}
			}).bounds(x + COL_CLEAR, y, 40, 18).build());
			y += ROW;
		}
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	private void addPotRow(int x, int y) {
		ControllerProfile p = profile();
		boolean reversed = p != null && p.replaySpeedReversed;
		Button reverse = Button.builder(Component.literal(reversed ? "Reverse" : "Normal"), b -> {
			ControllerProfile prof = profile();
			if (prof != null) {
				prof.replaySpeedReversed = !prof.replaySpeedReversed;
				ControllerStore.save(prof);
			}
			rebuildWidgets();
		}).bounds(x + COL_RADIO_MODE, y, MODE_W, 18).build();
		reverse.setTooltip(Tooltip.create(Component.literal(
			"Normal: turning the pot up speeds the replay up. Reverse: the other way round.")));
		addRenderableWidget(reverse);
		addRenderableWidget(Button.builder(Component.literal(capturingPot ? "..." : "Bind"), b -> startPotCapture())
			.bounds(x + COL_BIND, y, 40, 18).build());
		addRenderableWidget(Button.builder(Component.literal("Clear"), b -> {
			ControllerProfile prof = profile();
			if (prof != null) {
				prof.replaySpeedAxis = -1;
				ControllerStore.save(prof);
			}
		}).bounds(x + COL_CLEAR, y, 40, 18).build());
	}

	private void addModeButton(int x, int y, SwitchMode mode, java.util.function.Consumer<SwitchMode> set) {
		Button btn = Button.builder(Component.literal(mode.displayName), b -> {
			set.accept(mode.next());
			rebuildWidgets();
		}).bounds(x, y, MODE_W, 18).build();
		btn.setTooltip(Tooltip.create(Component.literal(MODE_TIP)));
		addRenderableWidget(btn);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll -= (int) Math.signum(scrollY);
		rebuildWidgets();
		return true;
	}

	private void startCapture(Action a) {
		JoystickManager js = JoystickManager.get();
		if (!js.isConnected() || profile() == null) return;
		capturing = a;
		capturingPot = false;
		baseAxes = js.axes().clone();
		baseButtons = js.buttons().clone();
		candidateAxis = -1;
		candidateButton = -1;
		rebuildWidgets();
	}

	private void startPotCapture() {
		JoystickManager js = JoystickManager.get();
		if (!js.isConnected() || profile() == null) return;
		capturing = null;
		capturingPot = true;
		baseAxes = js.axes().clone();
		baseButtons = js.buttons().clone();
		candidateAxis = -1;
		candidateButton = -1;
		rebuildWidgets();
	}

	@Override
	public void tick() {
		if (capturing == null && !capturingPot) return;
		JoystickManager js = JoystickManager.get();
		ControllerProfile prof = profile();
		float[] axes = js.axes();
		byte[] buttons = js.buttons();
		int axis = -1;
		// A pot must travel further than a switch flips, and is never one of the sticks.
		double best = capturingPot ? 0.5 : 0.4;
		for (int i = 0; i < Math.min(axes.length, baseAxes.length); i++) {
			if (capturingPot && prof != null && isStickAxis(prof, i)) continue;
			double d = Math.abs(axes[i] - baseAxes[i]);
			if (d > best) {
				best = d;
				axis = i;
			}
		}
		int button = -1;
		for (int i = 0; !capturingPot && i < Math.min(buttons.length, baseButtons.length); i++) {
			if (buttons[i] != 0 && baseButtons[i] == 0) {
				button = i;
				break;
			}
		}
		if (axis != candidateAxis || button != candidateButton) {
			candidateAxis = axis;
			candidateButton = button;
			candidateSince = System.currentTimeMillis();
			return;
		}
		// Wait for the switch to settle in its new position.
		if ((axis >= 0 || button >= 0) && System.currentTimeMillis() - candidateSince > 350) {
			ControllerProfile p = profile();
			if (p != null && capturingPot) {
				p.replaySpeedAxis = axis;
				ControllerStore.save(p);
			} else if (p != null && capturing != null) {
				p.bindings.put(capturing.name(), button >= 0 ? SwitchBinding.button(button) : SwitchBinding.axisAt(axis, axes[axis]));
				ControllerStore.save(p);
			}
			capturing = null;
			capturingPot = false;
			rebuildWidgets();
		}
	}

	private static boolean isStickAxis(ControllerProfile p, int axis) {
		for (Channel c : Channel.values()) {
			if (p.axisFor(c) == axis) return true;
		}
		return false;
	}

	//? if >=1.21.11 {
	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		return cancelCapture(event.key()) || super.keyPressed(event);
	}
	//?} else {
	/*@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		return cancelCapture(key) || super.keyPressed(key, scanCode, modifiers);
	}
	*///?}

	/** Escape stops waiting for a stick or pot to move. */
	private boolean cancelCapture(int key) {
		if ((capturing != null || capturingPot) && key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
			capturing = null;
			capturingPot = false;
			rebuildWidgets();
			return true;
		}
		return false;
	}

	@Override
	//? if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
	//?} else {
	/*public void render(GuiGraphics g, int mouseX, int mouseY, float a) {
		super.render(g, mouseX, mouseY, a);
	*///?}
		JoystickManager js = JoystickManager.get();
		ControllerProfile p = profile();
		int x = width / 2 - WIDTH / 2;
		if (p == null || !js.isConnected()) {
			Gfx.centered(g, font, "No controller connected - plug in your radio first.", width / 2, 26, 0xFFFF7070);
		} else if (capturingPot) {
			Gfx.centered(g, font, "Turn the replay speed pot (e.g. S1) from one end to the other (Esc to cancel)", width / 2, 26, 0xFFFFD060);
		} else if (capturing != null) {
			Gfx.centered(g, font, "Flip the switch for \"" + Component.translatable(capturing.translationKey()).getString()
				+ "\" to its ON position (Esc to cancel)", width / 2, 26, 0xFFFFD060);
		} else {
			Gfx.centered(g, font, "Click Bind, then flip a switch. Keyboard keys: Options > Controls > Key Binds.", width / 2, 26, 0xFF909090);
		}
		int header = TOP - 12;
		Gfx.text(g, font, "Action", x, header, 0xFFFFD060, true);
		Gfx.text(g, font, "Radio", x + COL_BINDING, header, 0xFFFFD060, true);
		Gfx.text(g, font, "Radio mode", x + COL_RADIO_MODE, header, 0xFFFFD060, true);
		Gfx.text(g, font, "Key mode", x + COL_KEY_MODE, header, 0xFFFFD060, true);
		int y = TOP;
		Action[] all = Action.values();
		for (int i = scroll; i < rows() && i < scroll + visibleRows(); i++) {
			if (i == all.length) {
				drawPotRow(g, p, x, y);
				y += ROW;
				continue;
			}
			Action act = all[i];
			String label = font.plainSubstrByWidth(Component.translatable(act.translationKey()).getString(), COL_BINDING - 4);
			SwitchBinding b = p != null ? p.binding(act.name()) : new SwitchBinding();
			String bound = font.plainSubstrByWidth(b.describe(), COL_LED - COL_BINDING - 4);
			Gfx.text(g, font, label, x, y + 5, 0xFFFFFFFF, true);
			Gfx.text(g, font, bound, x + COL_BINDING, y + 5, b.isBound() ? 0xFFB0D0FF : 0xFF707070, true);
			if (act.kind == Action.Kind.TRIGGER) {
				// One-shot actions fire once per press; Hold/Toggle doesn't apply.
				Gfx.centered(g, font, "press", x + COL_RADIO_MODE + MODE_W / 2, y + 5, 0xFF707070);
				Gfx.centered(g, font, "press", x + COL_KEY_MODE + MODE_W / 2, y + 5, 0xFF707070);
			}
			// Lights while the bound switch / button is in its ON position, whatever the mode.
			boolean on = p != null && js.isConnected() && b.isBound() && b.isActive(js.axes(), js.buttons());
			int led = on ? 0xFF40FF40 : 0xFF303030;
			g.fill(x + COL_LED + 1, y + 5, x + COL_LED + 9, y + 13, led);
			Gfx.outline(g, x + COL_LED, y + 4, 10, 10, 0xFF808080);
			y += ROW;
		}
		if (rows() > visibleRows()) {
			Gfx.centered(g, font, "Scroll for more (" + (scroll + 1) + "-" + Math.min(rows(), scroll + visibleRows()) + " of " + rows() + ")",
				width / 2, height - 40, 0xFF909090);
		}
	}

	/** The replay speed pot: its channel and the speed it is set to right now. */
	//? if >=26.1 {
	private void drawPotRow(GuiGraphicsExtractor g, @Nullable ControllerProfile p, int x, int y) {
	//?} else {
	/*private void drawPotRow(GuiGraphics g, @Nullable ControllerProfile p, int x, int y) {
	*///?}
		JoystickManager js = JoystickManager.get();
		String label = font.plainSubstrByWidth("Replay speed (pot)", COL_BINDING - 4);
		boolean bound = p != null && p.replaySpeedAxis >= 0;
		Gfx.text(g, font, label, x, y + 5, 0xFFFFFFFF, true);
		Gfx.text(g, font, bound ? "Ch" + (p.replaySpeedAxis + 1) : "-", x + COL_BINDING, y + 5, bound ? 0xFFB0D0FF : 0xFF707070, true);
		double pot = bound && js.isConnected() ? p.replaySpeedPot(js.axes()) : Double.NaN;
		String speed = Double.isNaN(pot) ? "-" : ReplaySpeed.label(ReplaySpeed.step(pot));
		Gfx.centered(g, font, speed, x + COL_KEY_MODE + MODE_W / 2, y + 5, Double.isNaN(pot) ? 0xFF707070 : 0xFFB0D0FF);
	}
}
